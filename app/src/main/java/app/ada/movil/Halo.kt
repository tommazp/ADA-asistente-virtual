package app.ada.movil

import android.content.Context
import android.graphics.*
import android.hardware.input.InputManager
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView
import app.ada.movil.core.Fade
import app.ada.movil.core.Glow
import app.ada.movil.core.Loudness
import app.ada.movil.core.Signs
import app.ada.movil.core.Tint
import kotlin.math.max

/** La luz que sube desde abajo hasta la mitad y, si hace falta, el anillo de puntitos con lo que se dice. Arriba no se toca nada. Se dibuja solo mientras se ve. */
class HaloView(c: Context, private val onGone: () -> Unit = {}) : View(c), Choreographer.FrameCallback {
    private val fade = Fade()
    private val loud = Loudness()
    private var corner = 0f
    // Se preparan recién cuando hay algo para mostrar, y siempre en el hilo de dibujo.
    private val ring = DotRing(); private var level = 0f; private var shade: Shader? = null; private val veil = Paint()
    private val pen = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Face.plain; color = 0xFFFAF4FC.toInt() }; private var written = ""; private var lines: android.text.StaticLayout? = null
    private val glow by lazy { if (corner > 0) Glow(120, 260, corner) else Glow(120, 260) }
    private class Picture(g: Glow) { val glow = Bitmap.createBitmap(g.w, g.h, Bitmap.Config.ARGB_8888) }
    private val pictures by lazy { List(3) { Picture(glow) } }
    private var turn = 0
    private var front: Picture? = null
    private var painting = false
    private var pending = 0f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var last = 0L
    private var time = 0f
    private var ticking = false
    val presence get() = fade.value
    /** Solo la luz, sin velo ni anillo: el anillo está en la burbuja o en la charla. */
    @Volatile var bare = false
    /** La llamada por encima de otra app: el anillo en el medio o, si se baja, chiquito sobre el micrófono y arriba el globo con lo que se dice. */
    @Volatile var call = false
    /** Dónde quedó el centro del micrófono, en píxeles de esta ventana; 0 si todavía no se sabe. */
    @Volatile var dock = 0f
    /** Dónde está el anillo: 0, en el medio de la pantalla; 1, abajo. Lo mueve el dedo, o va solo a donde diga [State.low]. */
    var pos = 0f; private set
    /** Lo tiene agarrado. */ private var held = false
    fun hold(p: Float) { held = true; pos = p.coerceIn(0f, 1f); invalidate() }
    fun free() { held = false; start() }
    private fun mid() = if (dock > height / 2f) dock else height - 92 * resources.displayMetrics.density
    /** Cuánto recorre de punta a punta. */ val way get() = lowY() - height * MIDDLE
    private fun lowY() = mid() - 104 * resources.displayMetrics.density
    val ringY get() = height * MIDDLE + way * pos
    val ringR: Float get() { val d = resources.displayMetrics.density; val big = minOf(width * 0.34f, height * 0.17f); return big + (30 * d - big) * pos }
    private var gray = 0f; private val dark = Paint(Paint.ANTI_ALIAS_FLAG)
    /** La foto que está mostrando, arriba de lo que dice. */
    private var pic: Bitmap? = null; private var picName = ""
    private fun photo(name: String) { if (name == picName) return; picName = name; pic = null; if (name.isEmpty()) return; val app = context.applicationContext
        painter.execute { val b = runCatching { Mind.get(app).photos.file(name)?.let { f -> val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = (maxOf(o.outWidth, o.outHeight) / 700).coerceAtLeast(1) }) } }.getOrNull(); main.post { if (picName == name) { pic = b; invalidate() } } } }
    private var tall = 0f; private val tagPen = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Face.bold }; private val plate = Paint(Paint.ANTI_ALIAS_FLAG)

    /** El globo: oscuro y medio transparente, con las letras blancas. Primero lo que la persona dice; cuando ella contesta, lo que va diciendo. */
    private fun globe(c: Canvas, seen: Float, d: Float) {
        val w = width.toFloat(); val mid = mid(); val s = State.now; val beat = if (s.muted) 0f else level
        // El aro del micrófono late y crece con la voz: se ve que está oyendo.
        if (s.phase != Phase.THINKING && !s.muted) pulse(c, w / 2, mid, 30 * d, d, time, level, seen, plate)
        gray += ((if (s.muted) 1f else 0f) - gray) * 0.2f
        // Una sombra suave detrás: si no, sobre una pantalla clara no se ve.
        run { val sr = ringR * 1.55f; dark.shader = RadialGradient(w / 2, ringY, sr, intArrayOf(0x8C0C0A11.toInt(), 0x990C0A11.toInt(), 0x0C0A11), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP); dark.alpha = (255 * seen).toInt(); c.drawCircle(w / 2, ringY, sr, dark) }
        ring.draw(c, w / 2, ringY, ringR * (0.8f + 0.2f * seen), if (s.muted) time * 0.25f else time, beat, seen * (1 - 0.35f * gray), gray)
        val see = seen * ((pos - 0.45f) / 0.55f).coerceIn(0f, 1f)
        // Arriba va solo el anillo; si algo cambia lo que ella oye o ve, lo dice abajito.
        if (see < 1f) (if (s.sharing) "Viendo tu pantalla" else "").let { if (it.isNotEmpty()) { tagPen.textSize = 15 * resources.displayMetrics.scaledDensity; tagPen.color = -1; tagPen.alpha = (230 * seen * (1 - see)).toInt(); tagPen.setShadowLayer(4 * d, 0f, d, 0xB0000000.toInt()); c.drawText(it, (w - tagPen.measureText(it)) / 2, ringY + ringR + 34 * d, tagPen); tagPen.clearShadowLayer() } }
        if (see <= 0f) return
        val hers = s.phase == Phase.SPEAKING; val mine = s.hearing.text.trim()
        photo(s.reply?.images?.firstOrNull { !app.ada.movil.core.Attach.isRef(it) && !app.ada.movil.core.Song.isRef(it) }.orEmpty())
        val raw = when (s.phase) { Phase.LISTENING -> mine.ifEmpty { if (s.sharing) "Viendo tu pantalla" else "" }; Phase.THINKING -> s.said.ifBlank { mine }; Phase.SPEAKING -> s.saying; else -> written }.trim()
        val t = Signs.show(raw).let { if (it.length > 170) "…" + it.takeLast(170).substringAfter(' ') else it }; if (t.isEmpty()) return
        val wide = minOf(w - 32 * d, 420 * d); val pad = 18 * d; val room = (wide - pad * 2).toInt().coerceAtLeast(1)
        if (t != written || lines == null || lines!!.width != room) { written = t; pen.textSize = 18 * resources.displayMetrics.scaledDensity; lines = android.text.StaticLayout.Builder.obtain(t, 0, t.length, pen, room).setLineSpacing(0f, 1.12f).setMaxLines(6).setEllipsize(android.text.TextUtils.TruncateAt.END).build() }
        val l = lines!!; val head = if (hers) 20 * resources.displayMetrics.scaledDensity else 0f; val p = pic; val shot = if (p == null) 0f else minOf(room * p.height / p.width.toFloat(), height * 0.24f); val want = l.height + head + 28 * d + if (p == null) 0f else shot + 12 * d
        tall = if (tall == 0f || !android.animation.ValueAnimator.areAnimatorsEnabled()) want else tall + (want - tall) * 0.3f
        // Un renglón corto no necesita todo el ancho.
        val long = (0 until l.lineCount).maxOf { l.getLineWidth(it) }.coerceAtLeast(if (hers) 40 * d else 0f); val half = if (l.lineCount == 1 && p == null) long / 2 + pad else wide / 2
        val low = ringY - ringR - 14 * d + 14 * d * (1 - see); rect.set(w / 2 - half, low - tall, w / 2 + half, low)
        plate.color = 0xD1100D16.toInt(); plate.alpha = (0xD1 * see).toInt(); c.drawRoundRect(rect, 24 * d, 24 * d, plate)
        val left = rect.left + pad; c.save(); c.clipRect(rect); c.translate(left, rect.top + 14 * d)
        if (p != null) { val z = maxOf(room / p.width.toFloat(), shot / p.height); val cw = room / z; val ch = shot / z; c.save(); clip.rewind(); clip.addRoundRect(0f, 0f, room.toFloat(), shot, 14 * d, 14 * d, Path.Direction.CW); c.clipPath(clip); paint.alpha = (255 * see).toInt()
            from.set(((p.width - cw) / 2).toInt(), ((p.height - ch) / 2).toInt(), ((p.width + cw) / 2).toInt(), ((p.height + ch) / 2).toInt()); into.set(0f, 0f, room.toFloat(), shot); c.drawBitmap(p, from, into, paint); paint.alpha = 255; c.restore(); c.translate(0f, shot + 12 * d) }
        if (hers) { tagPen.textSize = 13 * resources.displayMetrics.scaledDensity; tagPen.color = Tint.now.glow; tagPen.alpha = (255 * see).toInt(); c.drawText("ADA", 0f, 13 * resources.displayMetrics.scaledDensity, tagPen); c.translate(0f, head) }
        pen.color = -1; pen.alpha = (255 * see * (if (s.phase == Phase.THINKING || s.phase == Phase.LISTENING && mine.isEmpty()) 0.72f else 1f)).toInt(); l.draw(c); c.restore()
    }
    private val clip = Path(); private val from = Rect(); private val into = RectF()

    fun show(on: Boolean) { fade.shown = on; start() }

    private fun start() {
        if (ticking || !isAttachedToWindow || (fade.gone)) return
        ticking = true; last = 0; Choreographer.getInstance().postFrameCallback(this)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // La luz sigue la curva real de las esquinas de la pantalla.
        if (Build.VERSION.SDK_INT >= 31) {
            val r = rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
            val side = resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
            corner = (r.toFloat() / side).coerceAtMost(0.2f)
        }
        start()
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); ticking = false; Choreographer.getInstance().removeFrameCallback(this) }

    override fun doFrame(now: Long) {
        if (!ticking) return
        val real = if (last == 0L) 0.016f else (now - last) / 1e9f
        val dt = real.coerceIn(0.001f, 0.05f)
        last = now; pending += dt
        fade.step(real.coerceIn(0.001f, 0.2f))
        if (!held) { val to = if (State.now.low) 1f else 0f; pos = if (!android.animation.ValueAnimator.areAnimatorsEnabled() || kotlin.math.abs(to - pos) < 0.002f) to else pos + (to - pos) * (1 - kotlin.math.exp(-real.coerceIn(0.001f, 0.2f) * 9)) }
        if (!painting) { painting = true; val step = pending; pending = 0f; val p = fade.value; painter.execute { render(step, p) } }
        if (fade.value < 1f || call) invalidate()
        if (fade.gone) { ticking = false; onGone() } else Choreographer.getInstance().postFrameCallback(this)
    }

    /** Corre aparte para no frenar la pantalla en teléfonos lentos. */
    private fun render(dt: Float, presence: Float) {
        val began = SystemClock.uptimeMillis()
        time += dt
        val level = loud.of(max(State.level, State.voiceLevel)); this.level = level
        glow.render(time, level * 0.8f, presence)
        val p = pictures[turn++ % pictures.size]
        p.glow.setPixels(glow.pixels, 0, glow.w, 0, 0, glow.w, glow.h)
        main.post { front = p; invalidate() }
        // Si el teléfono es lento, descansa tanto como trabajó.
        val cost = SystemClock.uptimeMillis() - began
        main.postDelayed({ painting = false }, if (cost > 14) cost else 0)
    }

    override fun onDraw(c: Canvas) {
        val seen = fade.value; if (seen <= 0f) return; val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        // El velo también va de abajo hacia arriba y se termina antes de la mitad.
        if (!bare) { if (shade == null || lastTall != height) { lastTall = height; shade = LinearGradient(0f, h, 0f, h * 0.46f, intArrayOf(0xF20A0810.toInt(), 0xC80A0810.toInt(), 0x000A0810), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP) }; veil.shader = shade; veil.alpha = (255 * seen).toInt(); c.drawRect(0f, h * 0.46f, w, h, veil) }
        rect.set(0f, 0f, w, h); front?.let { c.drawBitmap(it.glow, null, rect, paint) }
        if (call) { globe(c, seen, d); return }
    }
    private var lastTall = 0

    private companion object {
        const val MIDDLE = 0.42f
        val main = Handler(Looper.getMainLooper())
        val painter: java.util.concurrent.Executor = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ada-luz").apply { isDaemon = true } }
    }
}

/** Botón redondo para volver. */
fun backButton(c: Context, action: () -> Unit) = roundButton(c, R.drawable.ic_back, "Volver", false, action)
/** El aro alrededor del micrófono. */
internal fun pulse(c: Canvas, x: Float, y: Float, r: Float, d: Float, t: Float, level: Float, seen: Float, p: Paint) {
    val v = level.coerceIn(0f, 1f); p.color = Tint.now.solid
    p.alpha = (56 * seen).toInt(); c.drawCircle(x, y, r + (6 + 2 * kotlin.math.sin(t * 2.6f) + 12 * v) * d, p); p.alpha = (92 * seen).toInt(); c.drawCircle(x, y, r + (3 + kotlin.math.sin(t * 2.6f + 0.8f) + 5 * v) * d, p)
}
private fun roundButton(c: Context, img: Int, about: String, main: Boolean, action: () -> Unit) = ImageView(c).apply {
    setImageResource(img); contentDescription = about; val t = Tint.now
    background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; if (main) { setColor(t.solid) } else setColor(0xE036343B.toInt()) }
    imageTintList = android.content.res.ColorStateList.valueOf(-1); scaleType = ImageView.ScaleType.CENTER
    setOnClickListener { action() }
}

/** Cómo se ve afuera: solo la luz, o la llamada, con el anillo, el globo y sus botones. */
enum class Shine { LIGHT, CALL }

/**
 * Lo muestra encima de cualquier app. Los toques pasan de largo, menos en los
 * botones de abajo y en el anillo, que van cada uno en su propia ventanita.
 */
class Halo(private val c: Context, private val onEnd: () -> Unit, private val onWrite: () -> Unit, private val onMic: () -> Unit, private val onRing: (Boolean) -> Unit = {}, private val onCut: () -> Unit = {}) {
    private val main = Handler(Looper.getMainLooper())
    private val wm = c.getSystemService(WindowManager::class.java)
    private var view: HaloView? = null; private var grip: View? = null
    private var buttons: List<ImageView> = emptyList(); private var style = Shine.LIGHT

    fun show(on: Boolean, look: Shine = Shine.LIGHT) = main.post {
        if (on) {
            if (!Settings.canDrawOverlays(c)) return@post
            if (view == null) try { add() } catch (e: Exception) { android.util.Log.w("ADA", "halo", e); remove(); return@post }
        }
        if (on) view?.run { bare = look == Shine.LIGHT; call = look == Shine.CALL }
        view?.show(on)
        val full = look == Shine.CALL
        if (look != style) { drop(); style = look }
        if (on && full && buttons.isEmpty()) runCatching { controls() }.onFailure { android.util.Log.w("ADA", "botones", it) }
        if (!full) { drop() } else buttons.forEachIndexed { i, b -> val z = if (on) 1f else 0.4f
            // Primero el micrófono; los de los costados se abren después.
            b.animate().alpha(if (on) 1f else 0f).scaleX(z).scaleY(z).setStartDelay(if (on && i != MIC && b.alpha == 0f) 110 else 0).setDuration(if (on) 340 else 220).setInterpolator(android.view.animation.PathInterpolator(0.3f, 0f, 0.1f, 1f)).start(); b.isClickable = on }
        if (!on) ungrip() else if (full) place()
        val s = State.now; if (buttons.size == 3) dress(s, buttons[MIC])
    }
    private fun ungrip() { grip?.let { runCatching { wm.removeViewImmediate(it) } }; grip = null }
    private fun drop() { ungrip(); buttons.forEach { runCatching { wm.removeViewImmediate(it) } }; buttons = emptyList() }

    private fun layer(w: Int, h: Int, more: Int) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or more, PixelFormat.TRANSLUCENT).apply {
        if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS } else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }

    private fun add() {
        val v = HaloView(c) { main.post { if (view?.presence == 0f) remove() } }
        val full = layer(-1, -1, WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        // Con más opacidad que esta, Android bloquearía los toques a la app de atrás.
        full.alpha = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch else 1f
        wm.addView(v, full); view = v
    }

    /** Teclado, micrófono y terminar, a la misma altura y simétricos. Cada uno en su ventanita, así lo demás se puede tocar. */
    private fun controls() {
        val m = c.resources.displayMetrics; val d = m.density; val off = (minOf(minOf(m.widthPixels, m.heightPixels) * 0.31f, 150 * d)).toInt()
        fun put(b: ImageView, size: Int, x: Int) { val s = (size * d).toInt(); val p = WindowManager.LayoutParams(s, s, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
            p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; p.x = x; p.y = ((68 - size / 2) * d).toInt(); p.title = "ADA, ${b.contentDescription}"; b.alpha = 0f; b.scaleX = 0.4f; b.scaleY = 0.4f; wm.addView(b, p); buttons = buttons + b }
        val mic = roundButton(c, R.drawable.ic_mic, SHUSH, true, onMic)
        put(roundButton(c, R.drawable.ic_keyboard, "Escribir", false, onWrite), 48, -off); put(mic, 60, 0); put(roundButton(c, R.drawable.ic_close, "Terminar la llamada", false, onEnd), 48, off)
        mic.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> val p = IntArray(2); v.getLocationOnScreen(p); view?.dock = p[1] + v.height * v.scaleY / 2f }
    }

    /** Pone la agarradera donde está, o donde va a quedar, el anillo. */
    private fun place() { val v = view ?: return; if (v.width == 0) { v.post { if (view === v && buttons.isNotEmpty()) place() }; return }; val g = grip ?: Grip().also { grip = it }; if (g is Grip && g.held) return
        val d = c.resources.displayMetrics.density; val low = State.now.low; val y = v.ringY - v.way * v.pos + if (low) v.way else 0f; val r = if (low) 34 * d else minOf(v.width * 0.34f, v.height * 0.17f)
        val old = g.layoutParams as? WindowManager.LayoutParams; val p = old ?: layer(1, 1, 0).apply { gravity = Gravity.TOP or Gravity.LEFT; title = "ADA, anillo"; if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false) }
        val s = (2 * r).toInt(); val x = (v.width / 2f - r).toInt(); val t = (y - r).toInt(); if (old != null && p.x == x && p.y == t && p.width == s) return
        p.width = s; p.height = s; p.x = x; p.y = t; g.contentDescription = if (low) "Anillo de ADA. Deslizalo para arriba para agrandarlo" else "Anillo de ADA. Deslizalo para abajo para ver la charla"
        runCatching { if (old == null) wm.addView(g, p) else wm.updateViewLayout(g, p) }.onFailure { android.util.Log.w("ADA", "anillo", it) } }

    /** Invisible, justo encima del anillo: lo sube, lo baja y, tocándolo, la interrumpe. */
    private inner class Grip : View(c) { private val pull = Pull(c, { view?.pos ?: 0f }, { view?.way ?: 1f }, { view?.hold(it) }, { low -> held = false; view?.free(); if (low != State.now.low) onRing(low) else place() }) { performClick() }; var held = false
        init { setOnClickListener { val s = State.now; if (s.phase == Phase.LISTENING) onRing(!s.low) else onCut() } }
        @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) held = true; val r = pull.touch(e); if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { held = false; place() }; return r } }

    /** Se esconde un momento, para no salir en la foto. */
    fun veil(on: Boolean) = main.post { view?.visibility = if (on) View.INVISIBLE else View.VISIBLE; buttons.forEach { it.alpha = if (on) 0f else 1f } }

    private fun remove() {
        view?.let { runCatching { wm.removeViewImmediate(it) } }; drop(); view = null
    }

    fun close() { main.post { remove() } }

    companion object {
        private const val MIC = 1
        const val SHUSH = "Silenciarme"; const val UNSHUSH = "Volver a escucharme"; const val SHELL = 0xE036343B.toInt(); const val OFF = 0xFFB3364A.toInt()
        /** El micrófono: silenciado, en rojo. */
        fun dress(s: State, mic: ImageView) { mic.setImageResource(if (s.muted) R.drawable.ic_mic_off else R.drawable.ic_mic); mic.contentDescription = if (s.muted) UNSHUSH else SHUSH
            ((mic.background as? android.graphics.drawable.RippleDrawable)?.getDrawable(0) ?: mic.background).let { (it as? android.graphics.drawable.GradientDrawable)?.setColor(if (s.muted) OFF else Tint.now.solid) } }
    }
}

/** El gesto de subir y bajar el anillo: va con el dedo y al soltarlo se queda del lado que toca, o para donde iba rápido. */
internal class Pull(c: Context, private val at: () -> Float, private val way: () -> Float, private val move: (Float) -> Unit, private val land: (Boolean) -> Unit, private val tap: () -> Unit) {
    private val slop = ViewConfiguration.get(c).scaledTouchSlop; private val fast = 500 * c.resources.displayMetrics.density; private var y0 = 0f; private var x0 = 0f; private var p0 = 0f; private var goes = false; private var speed: VelocityTracker? = null
    fun touch(e: MotionEvent): Boolean { when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { y0 = e.rawY; x0 = e.rawX; p0 = at(); goes = false; speed = VelocityTracker.obtain() }
        MotionEvent.ACTION_MOVE -> { if (!goes && kotlin.math.abs(e.rawY - y0) > slop) { goes = true; y0 = e.rawY }; if (goes) move((p0 + (e.rawY - y0) / way().coerceAtLeast(1f)).coerceIn(0f, 1f)) }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { add(e); val v = speed?.run { computeCurrentVelocity(1000); yVelocity } ?: 0f; speed?.recycle(); speed = null
            if (goes) land(if (v > fast) true else if (v < -fast) false else at() > 0.5f) else if (e.actionMasked == MotionEvent.ACTION_UP && kotlin.math.abs(e.rawX - x0) < slop * 2) tap(); return true } }
        add(e); return true }
    private fun add(e: MotionEvent) { val k = MotionEvent.obtain(e); k.setLocation(e.rawX, e.rawY); speed?.addMovement(k); k.recycle() }
}
