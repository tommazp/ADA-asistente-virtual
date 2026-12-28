package app.ada.movil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import app.ada.movil.core.Tint
import kotlin.math.*

/** La letra de ADA, Outfit. Si no se pudo cargar queda la del teléfono. */
object Face {
    @Volatile var plain: Typeface = Typeface.DEFAULT; private set
    @Volatile var bold: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); private set
    @Volatile var black: Typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); private set
    @Volatile private var ready = false
    fun load(c: Context) { if (ready) return; ready = true
        runCatching { plain = c.resources.getFont(R.font.outfit_regular); bold = c.resources.getFont(R.font.outfit_semibold); black = c.resources.getFont(R.font.outfit_extrabold) } }
}

/** Los carteles de confirmar y escribir, con la letra de ADA y los botones sin gritar. */
class Popup(c: Context) : android.app.AlertDialog.Builder(c) {
    override fun create(): android.app.AlertDialog = super.create().also { d -> d.setOnShowListener { fun all(v: View) { if (v is android.widget.Button) { v.isAllCaps = false; v.typeface = Face.bold } else if (v is android.widget.TextView && v !is android.widget.EditText) v.typeface = if (v.id == android.R.id.message || v.id == android.R.id.text1) Face.plain else Face.bold; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i)) }
        d.window?.decorView?.let(::all) } }
}

/** El logo y los colores que lo acompañan. */
object Brand {
    /** Los del degradé: oscuro, violeta, rosa, lila, crema y uva. Con otro color elegido se arman con ese. */
    fun palette(t: Tint = Tint.now): IntArray { if (t.id == "ada") return intArrayOf(0xFF0B0413.toInt(), 0xFF6410CC.toInt(), 0xFFE07ABE.toInt(), 0xFF9A7CEC.toInt(), 0xFFE3C2AE.toInt(), 0xFF7A2FA8.toInt())
        val dark = 0xFF0B0413.toInt(); return intArrayOf(dark, Tint.mix(t.deep, dark, 0.35f), t.main, t.deep, t.glow, Tint.mix(t.main, dark, 0.5f)) }

    private val grain by lazy { val n = 96; val r = java.util.Random(7); Bitmap.createBitmap(IntArray(n * n) { (if (r.nextBoolean()) 0xFFFFFF else 0) or (r.nextInt(16) shl 24) }, n, n, Bitmap.Config.ARGB_8888) }

    /** Manchas de luz con grano, que respiran con [t] (una vuelta es 1). */
    fun aurora(k: Canvas, f: RectF, t: Float = 0f, radius: Float = 0f, lift: Float = 0.35f) {
        val c = palette(); val p = Paint(Paint.ANTI_ALIAS_FLAG); val w = f.width(); val h = f.height(); val m = max(w, h); val a = t * 2 * PI.toFloat()
        p.color = Tint.mix(c[0], c[1], lift); k.drawRoundRect(f, radius, radius, p); p.color = -1
        fun spot(x: Float, y: Float, r: Float, i: Int, q: Float) { p.shader = RadialGradient(f.left + (x + 0.06f * sin(a + q)) * w, f.top + (y + 0.05f * cos(a * 1f + q * 1.7f)) * h, r * m, intArrayOf(c[i], Tint.alpha(c[i], 0x90), Tint.alpha(c[i], 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP); k.drawRoundRect(f, radius, radius, p) }
        spot(0.95f, 0.25f, 0.75f, 1, 0f); spot(0.25f, 0.95f, 0.5f, 5, 1f); spot(0f, 0.6f, 0.45f, 2, 2f); spot(0.78f, 0.72f, 0.42f, 3, 3f); spot(0.95f, 1.02f, 0.36f, 4, 4f)
        p.shader = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); k.drawRoundRect(f, radius, radius, p)
    }
    /** El logo, de un color. */
    fun mark(k: Canvas, c: Context, x: Float, y: Float, side: Float, color: Int = -1) { val out = side * 0.1f; c.getDrawable(R.drawable.ic_ada)!!.mutate().run { setTint(color); setBounds((x - out).roundToInt(), (y - out).roundToInt(), (x + side + out).roundToInt(), (y + side + out).roundToInt()); draw(k) } }
    /** El logo relleno con el degradé. */
    fun color(k: Canvas, c: Context, x: Float, y: Float, side: Float, t: Float = 0f) { val f = RectF(x, y, x + side, y + side); val one = k.saveLayer(f, null); aurora(k, f, t, lift = 1f)
        k.saveLayer(f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }); mark(k, c, x, y, side); k.restoreToCount(one) }

    /** El logo con sus colores, que se mueven despacio. */
    class Alive(private val c: Context, private val side: Int) : android.graphics.drawable.Drawable() { private val at = android.os.SystemClock.uptimeMillis(); private val alive = ValueAnimator.areAnimatorsEnabled()
        override fun draw(k: Canvas) = color(k, c, bounds.left.toFloat(), bounds.top.toFloat(), bounds.width().toFloat(), if (alive) (android.os.SystemClock.uptimeMillis() - at) % 12000 / 12000f else 0f)
        override fun getIntrinsicWidth() = side; override fun getIntrinsicHeight() = side; override fun setAlpha(a: Int) {}; override fun setColorFilter(f: ColorFilter?) {}; @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT }
    /** Lo redibuja mientras está a la vista. */
    fun breathe(v: View) { if (!ValueAnimator.areAnimatorsEnabled()) return; val step = object : Runnable { override fun run() { if (!v.isAttachedToWindow) return; if (MainActivity.visible && v.isShown) v.invalidate(); v.postDelayed(this, 66) } }
        v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener { override fun onViewAttachedToWindow(x: View) { v.removeCallbacks(step); v.postDelayed(step, 66) }; override fun onViewDetachedFromWindow(x: View) { v.removeCallbacks(step) } }) }

    /** Logo y «ada» al lado, en letra fina y casi del mismo alto. [side]: el alto del logo. */
    fun lockup(c: Context, side: Float): View { val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Face.plain; color = -1; textSize = 200f; letterSpacing = -0.02f }; val d = Rect(); val a = Rect(); p.getTextBounds("d", 0, 1, d); p.getTextBounds("a", 0, 1, a)
        // El cuerpo de las «a» queda centrado con el logo y la punta de la «d» llega justo a su borde de arriba.
        val k0 = side * 0.5f / (d.height() - a.height() / 2f); p.textSize = 200f * k0; val gap = side * 0.24f; val base = side / 2 + a.height() * k0 / 2; val wide = side + gap + p.measureText("ada") + side * 0.06f
        return Drawn(c, ceil(wide).toInt(), ceil(side * 1.08f).toInt()) { k, _, h -> val y = (h - side) / 2; mark(k, c, 0f, y, side); k.drawText("ada", side + gap, y + base, p) }.apply { contentDescription = "ada" } }
}

/** El degradé como fondo. [fade]: hacia qué color se pierde abajo, o 0 si no se pierde. [move]: si respira. */
class Aurora(private val radius: Float = 0f, private val fade: Int = 0, private val dark: Int = 0, move: Boolean = false) : Moving(move, 14000) {
    private val f = RectF(); private val p = Paint()
    override fun draw(k: Canvas) { f.set(bounds); if (f.isEmpty) return; Brand.aurora(k, f, at, radius); if (dark != 0) { p.shader = null; p.color = dark; k.drawRoundRect(f, radius, radius, p) }
        if (fade != 0) { p.color = -1; p.shader = LinearGradient(0f, f.top, 0f, f.bottom, intArrayOf(Tint.alpha(fade, 0x30), Tint.alpha(fade, 0x99), fade), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP); k.drawRect(f, p) } }
}

/** Fondo de las hojas: oscuro, con una luz abajo que va cambiando de color. */
class Glow(private val radius: Float, private val base: Int, private val line: Int, private val edge: Float, /** Qué tan grande es la luz. */ private val reach: Float = 0.85f) : Moving(true, 16000) {
    private val f = RectF(); private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(k: Canvas) { f.set(bounds); if (f.isEmpty) return; val c = Brand.palette(); val l = intArrayOf(c[2], c[3], c[1], c[4]); val q = at * l.size; val i = q.toInt() % l.size; val col = Tint.mix(l[i], l[(i + 1) % l.size], q - q.toInt())
        p.style = Paint.Style.FILL; p.shader = null; p.color = base; k.drawRoundRect(f, radius, radius, p); val r = f.width() * reach; p.color = -1
        p.shader = RadialGradient(f.centerX() + f.width() * 0.22f * sin(at * 2 * PI).toFloat(), f.bottom + r * 0.38f, r, intArrayOf(Tint.alpha(col, 0x8C), Tint.alpha(col, 0x34), Tint.alpha(col, 0)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP); k.drawRoundRect(f, radius, radius, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = edge; p.color = line; f.inset(edge / 2, edge / 2); k.drawRoundRect(f, radius, radius, p) }
    override fun getOutline(o: Outline) = o.setRoundRect(bounds, radius)
}

/** Un dibujo que se mueve despacio mientras se ve. Respeta «quitar animaciones». */
abstract class Moving(private val move: Boolean, private val loop: Long, /** Cada cuántos milisegundos se redibuja: 66 alcanza para una luz lenta. */ private val step: Long = 66) : Drawable() {
    /** Por dónde va la vuelta, de 0 a 1. */
    protected val at get() = if (!move || !ValueAnimator.areAnimatorsEnabled()) 0f else android.os.SystemClock.uptimeMillis() % loop / loop.toFloat()
    /** El mismo reloj para todos: si la pantalla se vuelve a armar, el movimiento sigue donde estaba. */
    protected val seconds get() = if (!move || !ValueAnimator.areAnimatorsEnabled()) 3f else android.os.SystemClock.uptimeMillis() % 3_600_000 / 1000f
    private val tick = object : Runnable { override fun run() { val v = callback as? View ?: return; if (!v.isShown || !v.isAttachedToWindow || v.windowVisibility != View.VISIBLE) return; invalidateSelf(); scheduleSelf(this, android.os.SystemClock.uptimeMillis() + step) } }
    override fun setVisible(on: Boolean, restart: Boolean): Boolean { val r = super.setVisible(on, restart); unscheduleSelf(tick); if (on && move && ValueAnimator.areAnimatorsEnabled() && callback != null) { scheduleSelf(tick, android.os.SystemClock.uptimeMillis() + step) }; return r }
    override fun setAlpha(v: Int) {}
    override fun setColorFilter(c: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** El fondo de un selector: la marca se desliza de la opción de antes a la elegida. */
class Slide(private val n: Int, from: Int, private val to: Int, private val radius: Float, private val pad: Float, private val back: Int, private val line: Int, private val edge: Float, private val fill: (Canvas, RectF, Float) -> Unit) : Drawable() {
    private var x = to.toFloat(); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val f = RectF()
    init { if (from in 0 until n && to in 0 until n && from != to && ValueAnimator.areAnimatorsEnabled()) { x = from.toFloat(); ValueAnimator.ofFloat(from.toFloat(), to.toFloat()).apply { duration = 320; interpolator = PathInterpolator(0.2f, 0.9f, 0.2f, 1f); addUpdateListener { x = it.animatedValue as Float; invalidateSelf() }; start() } } }
    override fun draw(k: Canvas) { f.set(bounds); p.style = Paint.Style.FILL; p.color = back; k.drawRoundRect(f, radius, radius, p); if (line != 0) { p.style = Paint.Style.STROKE; p.strokeWidth = edge; p.color = line; val h = edge / 2; k.drawRoundRect(f.left + h, f.top + h, f.right - h, f.bottom - h, radius, radius, p) }
        if (to !in 0 until n) return; val one = (f.width() - pad * 2) / n; val l = f.left + pad + one * x; fill(k, RectF(l, f.top + pad, l + one, f.bottom - pad), radius - pad) }
    override fun setAlpha(v: Int) {}
    override fun setColorFilter(c: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Dónde estaba cada selector, para que la marca salga de ahí. */
internal object Was { var nav = -1; var tab = -1; var span = -1 }

/** Un selector de dos o tres opciones. */
internal fun MainActivity.segment(names: List<String>, at: Int, from: Int, pick: (Int) -> Unit) = row().apply {
    val d = resources.displayMetrics.density; val p = Paint(Paint.ANTI_ALIAS_FLAG)
    background = Slide(names.size, from, at, 26 * d, 4 * d, 0xFF15121B.toInt(), edge, d) { k, f, r -> p.shader = shine(f.left, f.right); k.drawRoundRect(f, r, r, p) }
    setPadding(dp(4), dp(4), dp(4), dp(4))
    names.forEachIndexed { i, t -> val on = i == at; addView(label(t, 16f, if (on) 0xFF1D0A22.toInt() else cream, bold = true).apply { gravity = Gravity.CENTER; minHeight = dp(48); maxLines = 1; isSelected = on; background = ripple(round(0, 22)); contentDescription = t + if (on) ". Elegido" else ""; setOnClickListener { if (!on) pick(i) } }, LinearLayout.LayoutParams(0, -2, 1f)) }
}

/** Un número que llega girando, como un contador. */
class Roll(c: Context, private val value: String, size: Float, color: Int, private val center: Boolean = false, face: Typeface = Face.black) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = face }; private val m = p.fontMetrics; private val ink = color
    private var t = if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f; private var run: ValueAnimator? = null
    init { contentDescription = value }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(if (center) MeasureSpec.getSize(w) else resolveSize(ceil(p.measureText(value)).toInt() + 2, w), resolveSize(ceil((m.descent - m.ascent) * 0.98f).toInt(), h))
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (t < 1f && run == null) run = ValueAnimator.ofFloat(0f, 1f).apply { duration = 900; startDelay = if (Turn.partial) 0 else Turn.rest; interpolator = android.view.animation.LinearInterpolator(); addUpdateListener { t = it.animatedValue as Float; invalidate() }; start() } }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); run?.cancel(); t = 1f }
    override fun onDraw(k: Canvas) { val full = p.measureText(value); val fit = min(1f, width / full); k.save(); if (fit < 1f) k.scale(fit, fit, 0f, height / 2f); var x = if (center) max(0f, (width - full) / 2) else 0f; val base = (height - m.descent - m.ascent) / 2; val step = p.textSize * 1.05f; val n = value.length
        k.clipRect(0f, 0f, width / fit, height.toFloat())
        value.forEachIndexed { i, ch -> val w = p.measureText(ch.toString()); val q = ((t * 1.5f - 0.5f * i / max(1, n)).coerceIn(0f, 1f)); val e = 1 - (1 - q).pow(4)
            if (!ch.isDigit() || q >= 1f) { p.color = if (ch.isDigit()) ink else Tint.alpha(ink, ((ink ushr 24) * e).toInt()); k.drawText(value, i, i + 1, x, base, p) }
            else { val end = (ch - '0') + 10 * (1 + i % 2); val at = end * e; val low = floor(at).toInt(); for (j in low..low + 1) { val dy = (j - at) * step; val s = (j % 10).toString(); p.color = Tint.alpha(ink, ((ink ushr 24) * (1 - abs(j - at)).coerceIn(0f, 1f)).toInt()); k.drawText(s, x + (w - p.measureText(s)) / 2, base + dy, p) } }
            x += w }; p.color = ink; k.restore() }
}

/** Un dibujo que crece al aparecer. [f] recibe además cuánto creció, de 0 a 1. */
internal fun grown(c: Context, tall: Int, f: (Canvas, Float, Float, Float) -> Unit): View { var g = if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f; val v = Drawn(c, 0, tall) { k, w, h -> f(k, w, h, g) }
    if (g < 1f) ValueAnimator.ofFloat(0f, 1f).apply { duration = 700; startDelay = 120 + Turn.rest; interpolator = DecelerateInterpolator(1.8f); addUpdateListener { g = it.animatedValue as Float; v.invalidate() }; start() }
    return v }

/** Íconos que pasan de a uno: el del medio nítido, los de los costados más chicos y fuera de foco. Es un adorno. */
class Carousel(c: Context, /** Los íconos reales de cada app; el de Duet sale de la propia app y ya trae su forma. */ private val icons: List<Int>) : View(c) {
    private val d = resources.displayMetrics.density; private val side = 68 * d; private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private var at = 0f; private var run: ValueAnimator? = null
    private fun make(i: Int, share: Float): Bitmap { val room = side * 1.3f; val n = (room * share).toInt().coerceAtLeast(4); return Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { b -> val k = Canvas(b); k.scale(n / room, n / room); val o = side * 0.15f
        val q = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); q.color = -1; val whole = icons[i] == 0; if (whole) DuetVoice.face(context, 256).let { f -> q.shader = BitmapShader(f, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(side / 256, side / 256); postTranslate(o, o) }) } }
        k.drawRoundRect(o, o, o + side, o + side, side * 0.28f, side * 0.28f, q); if (!whole) context.getDrawable(icons[i])!!.run { val m = side * 0.21f; setBounds((o + m).toInt(), (o + m).toInt(), (o + side - m).toInt(), (o + side - m).toInt()); draw(k) } } }
    private val sharp by lazy { icons.indices.map { make(it, 1f) } }
    /** Achicados y vueltos a agrandar quedan borrosos sin costar nada. */
    private val soft by lazy { icons.indices.map { make(it, 0.3f) } }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (110 * d).toInt())
    private val next = object : Runnable { override fun run() { if (!isShown) return; val from = at; this@Carousel.run = ValueAnimator.ofFloat(from, floor(from + 1.01f)).apply { duration = 700; interpolator = PathInterpolator(0.5f, 0f, 0.1f, 1f); addUpdateListener { at = it.animatedValue as Float; invalidate() }; start() }; postDelayed(this, 2300) } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (ValueAnimator.areAnimatorsEnabled()) postDelayed(next, 1500) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(next); run?.cancel() }
    override fun onDraw(k: Canvas) { val mid = floor(at + 0.5f).toInt(); for (i in (-3..3).map { mid + it }.sortedByDescending { abs(it - at) }) { val o = i - at; val far = abs(o); if (far > 2.9f) continue; val n = Math.floorMod(i, icons.size); val s = side * 1.3f * (1 - 0.2f * min(1f, far) - 0.06f * max(0f, far - 1)); val x = width / 2f + o * side * 1.3f; val y = height / 2f - 6 * d + 12 * d * min(1f, far) + 8 * d * max(0f, far - 1); val f = RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2)
        val out = min(1f, far); val dim = (1 - 0.35f * out - 0.25f * max(0f, far - 1)).coerceIn(0f, 1f); if (out > 0.02f) { p.alpha = (255 * dim).toInt(); k.drawBitmap(soft[n], null, f, p) }; if (out < 1f) { p.alpha = (255 * (1 - out)).toInt(); k.drawBitmap(sharp[n], null, f, p) } } }
}

/** Mientras hay una hoja abierta, lo de atrás queda fuera de foco. */
internal object Fog { private var open = 0; private var now = 0f; private var run: ValueAnimator? = null
    fun reset() { open = 0; now = 0f; run?.cancel() }
    fun change(v: View, on: Boolean) { open = max(0, open + if (on) 1 else -1); if (Build.VERSION.SDK_INT < 31) return; val to = if (open > 0) 14 * v.resources.displayMetrics.density else 0f
        fun set(x: Float) { now = x; v.setRenderEffect(if (x < 0.5f) null else RenderEffect.createBlurEffect(x, x, Shader.TileMode.CLAMP)) }
        run?.cancel(); if (!ValueAnimator.areAnimatorsEnabled()) { set(to); return }; run = ValueAnimator.ofFloat(now, to).apply { duration = 260; addUpdateListener { set(it.animatedValue as Float) }; start() } }
}

/** La manija de una hoja: arrastrarla para abajo la cierra. */
@android.annotation.SuppressLint("ClickableViewAccessibility")
internal fun pull(handle: View, sheet: View, close: () -> Unit) { var y0 = 0f; val far = 90 * sheet.resources.displayMetrics.density
    handle.setOnTouchListener { _, e -> when (e.actionMasked) { MotionEvent.ACTION_DOWN -> y0 = e.rawY; MotionEvent.ACTION_MOVE -> sheet.translationY = max(0f, e.rawY - y0)
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (sheet.translationY > far) close() else sheet.animate().translationY(0f).setDuration(180).start() }; true } }
