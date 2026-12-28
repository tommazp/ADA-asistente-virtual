package app.ada.movil

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import app.ada.movil.core.*
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * La ventana flotante: burbuja chica, burbuja de charla y panel grande, encima de cualquier app.
 *
 * No escucha, no piensa y no habla: dibuja lo que cuenta [State] y le pasa los toques al servicio por [Acts].
 * Es una sola ventana que cambia de forma. Lo que queda afuera de ella sigue recibiendo los toques.
 *
 * El arrastre, el imán a los costados y la X para cerrar siguen a BubbleView de expo-floating-bubble-overlay
 * (MIT, Copyright (c) 2026 Michael Valdiviezo), adaptados. Ver THIRD_PARTY_NOTICES.md.
 */
class Bubble(service: Context, private val store: Store, private val mind: Mind, private val acts: Acts) {
    /** Todo lo que se puede pedir desde la ventana. No hay otra forma de que un botón haga algo en el servicio. */
    interface Acts {
        fun talk(); fun stop(); fun pause(on: Boolean)
        /** Contesta la pregunta pendiente o sigue la charla. */ fun answer(text: String)
        /** Corrige lo entendido, o repite el pedido. */ fun again(text: String)
        fun later()
        /** Apagarla del todo. */ fun off() {}
    }
    enum class Mode(val key: String) { SMALL("small"), TALK("talk"), FULL("full") }

    private val c = ContextThemeWrapper(service, android.R.style.Theme_Material_NoActionBar)
    private val wm = service.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(c).scaledTouchSlop.toFloat()

    internal var frame: Frame? = null; private set
    internal var mode = Mode.TALK; private set
    internal lateinit var params: WindowManager.LayoutParams; private set
    private var spot = Spot(0, 0)
    private var room = Area(0, 0, 0, 0)
    private var tall = 0
    /** La persona la cerró: no vuelve hasta la próxima charla. */
    private var closed = false
    private var was = false
    /** La charla la está mostrando la isla: la burbuja solo sale si la piden. */
    var cede: () -> Boolean = { false }
    private var summoned = false
    /** La trae la persona desde la isla; con [write], ya para escribir. */
    fun summon(write: String? = null) { summoned = true; closed = false; if (!was) holding = true; mode = Mode.TALK; if (frame != null && built != mode) into(mode); show(State.now); if (write != null && frame != null) edit(write); Island.refresh() }
    /** Terminó la charla, pero queda un rato para leerla. */
    private var holding = false
    private var dragging = false
    private var slide: ValueAnimator? = null
    private val leave = Runnable { holding = false; show(State.now) }
    internal var editing = false; private set

    // ---- Cuándo está ----

    private fun busy(s: State) = s.aloud && (s.phase == Phase.LISTENING || s.phase == Phase.THINKING || s.phase == Phase.SPEAKING)
    private fun rich(s: State) = s.asking != null || s.reply?.let { it.images.isNotEmpty() || it.links.isNotEmpty() || it.error } == true

    /** Llega con cada cambio. Siempre en el hilo de la pantalla. */
    fun show(s: State) {
        val on = busy(s)
        if (on && !was) { closed = false; main.removeCallbacks(leave); holding = false; if (frame == null || mode == Mode.SMALL) mode = if (store.bubbleSmall) Mode.SMALL else Mode.TALK; if (frame != null && built != mode) into(mode) }
        val over = !on && was; was = on
        if (over) { holding = true; linger(s) }
        if (MainActivity.visible) holding = false
        val want = (store.bubble || summoned) && s.phase != Phase.OFF && !MainActivity.visible && !closed && (if (summoned || !cede()) on || editing || holding || s.muted || store.bubbleStays else store.bubbleStays && !on && !holding)
        if (!want) { if (frame != null) remove(); return }
        if (frame == null) {
            if (!Settings.canDrawOverlays(c) || c.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
            if (!on && !holding) mode = Mode.SMALL
            try { add() } catch (e: Exception) { android.util.Log.w("ADA", "burbuja", e); frame = null; return }
        } else if (!on && !holding && !editing && mode != Mode.SMALL) into(Mode.SMALL)
        fill(s)
    }

    /** Un texto se va solo; si hay algo para tocar o mirar, espera a que la cierren. */
    private fun linger(s: State = State.now) { main.removeCallbacks(leave); if (!was && holding && !rich(s) && mode != Mode.FULL && !editing) main.postDelayed(leave, if (s.reply == null) 1200 else 7000) }

    fun close() { main.post { remove() } }
    private fun remove() {
        main.removeCallbacks(leave); slide?.cancel(); hideTarget(); editing = false; viewing = null; holding = false; if (summoned) { summoned = false; main.post { State.floating?.invoke(State.now) ?: Island.refresh() } }
        frame?.let { runCatching { wm.removeViewImmediate(it) } }; frame = null; built = null
    }
    /** La cierra la persona. La charla y el micrófono siguen como estaban. */
    internal fun dismiss() { closed = true; remove() }

    /** Se corre un instante para que ADA pueda tocar la app de atrás. */
    fun aside() {
        if (frame == null) return
        main.post { frame?.visibility = View.INVISIBLE }; main.postDelayed({ frame?.visibility = View.VISIBLE }, 700)
        if (Looper.myLooper() != Looper.getMainLooper()) Thread.sleep(90)
    }

    /** Se esconde un momento, para no salir en la foto. */
    fun veil(on: Boolean) { main.post { frame?.visibility = if (on) View.INVISIBLE else View.VISIBLE } }

    // ---- La ventana ----

    /** Avisa si cambia la pantalla, y si se toca Atrás mientras se escribe. */
    internal inner class Frame : FrameLayout(c) {
        override fun onConfigurationChanged(n: Configuration?) { super.onConfigurationChanged(n); post { turned() } }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); if (!dragging && ow > 0) post { settle(w, h) } }
        override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_BACK && editing) { if (e.action == KeyEvent.ACTION_UP) endEdit(); return true }; return super.dispatchKeyEvent(e) }
        override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) linger(); return super.dispatchTouchEvent(e) }
    }

    private fun add() {
        val f = Frame(); frame = f
        params = WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, FLAGS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM or Gravity.LEFT; title = "ADA"
            if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
            else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        room = area(); build(); shape(); fill(State.now); home(); wm.addView(f, params)
        f.alpha = 0f; f.animate().alpha(1f).setDuration(180).start()
    }

    /** Lo que se puede usar de la pantalla, sin barras ni recortes. La altura se cuenta desde abajo, como la ventana. */
    private fun area(): Area {
        val m = dp(8); val w: Int; val h: Int; var l = 0; var t: Int; var r = 0; var b: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val x = wm.currentWindowMetrics; w = x.bounds.width(); h = x.bounds.height()
            val i = x.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); l = i.left; t = i.top; r = i.right; b = i.bottom
        } else {
            val p = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(p); w = p.x; h = p.y
            fun bar(n: String) = c.resources.getIdentifier(n, "dimen", "android").let { if (it > 0) c.resources.getDimensionPixelSize(it) else 0 }
            t = bar("status_bar_height"); b = bar("navigation_bar_height"); if (w > h) { l = b; r = b }
        }
        tall = h
        return Area(l + m, b + m, w - r - m, h - t - m)
    }

    /** Medidas y banderas de cada forma. */
    private fun shape() {
        val wide = room.width
        params.width = when (mode) { Mode.SMALL -> dp(SMALL); Mode.TALK -> minOf(wide, dp(400)); Mode.FULL -> minOf(wide, dp(560)) }
        params.height = when (mode) { Mode.SMALL -> dp(SMALL); Mode.TALK -> -2; Mode.FULL -> if (editing) -2 else minOf(room.height, max((room.height * 0.68f).toInt(), dp(340))) }
        params.flags = FLAGS.let { if (editing) it and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() else it } or if (mode == Mode.FULL) WindowManager.LayoutParams.FLAG_DIM_BEHIND else 0
        params.dimAmount = if (mode == Mode.FULL) 0.35f else 0f
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        scroll?.most = (room.height * if (editing) 0.2f else 0.36f).toInt()
    }
    private fun size(): Pair<Int, Int> {
        val f = frame!!; f.measure(View.MeasureSpec.makeMeasureSpec(params.width, View.MeasureSpec.EXACTLY), if (params.height > 0) View.MeasureSpec.makeMeasureSpec(params.height, View.MeasureSpec.EXACTLY) else View.MeasureSpec.makeMeasureSpec(room.height, View.MeasureSpec.AT_MOST))
        return params.width to if (params.height > 0) params.height else f.measuredHeight
    }
    /** Al lugar donde la dejó, o al de siempre. */
    private fun home() {
        val (w, h) = size(); val p = store.bubbleAt(mode.key) ?: when (mode) { Mode.SMALL -> 1f to 0.3f; Mode.TALK -> 0.5f to 0.03f; Mode.FULL -> 0.5f to 0.4f }
        spot = if (editing) Spot(Place.whole(0.5f, w, room.left, room.right), Place.axis(room.bottom - h, h, room.top, room.bottom)) else Place.clamp(Place.whole(p.first, w, room.left, room.right), Place.whole(p.second, h, room.top, room.bottom), w, h, room)
        params.x = spot.x; params.y = spot.y
    }
    private fun put(s: Spot) { spot = s; params.x = s.x; params.y = s.y; apply() }
    private fun apply() { frame?.let { if (it.isAttachedToWindow) runCatching { wm.updateViewLayout(it, params) } } }
    /** Creció o se achicó: el borde de abajo se queda quieto, salvo que se vaya de la pantalla. */
    private fun settle(w: Int, h: Int) { if (editing) { put(Spot(spot.x, Place.axis(room.bottom - h, h, room.top, room.bottom))); return }; val s = Place.clamp(spot.x, spot.y, w, h, room); if (s != spot) put(s) }
    private fun turned() { val f = frame ?: return; val old = room; room = area(); if (old == room) return; slide?.cancel(); val s = spot; val w = params.width; val h = f.height; shape(); val (nw, nh) = size(); put(if (w == nw) Place.move(s, w, minOf(h, nh), old, room) else { home(); spot }) }
    private fun keep() { val f = frame ?: return; if (!editing) store.bubbleAt(mode.key, Place.part(spot.x, f.width, room.left, room.right), Place.part(spot.y, f.height, room.top, room.bottom)) }

    /** Cambia de forma. */
    internal fun into(m: Mode) {
        if (frame == null) return
        editing = false; if (m != Mode.FULL) viewing = null; mode = m; slide?.cancel(); if (m != Mode.FULL && was) store.bubbleSmall = m == Mode.SMALL
        build(); shape(); fill(State.now); home(); apply(); linger()
        frame?.getChildAt(0)?.run { alpha = 0.3f; scaleX = 0.96f; scaleY = 0.96f; animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).setInterpolator(DecelerateInterpolator()).start() }
    }

    // ---- Los gestos ----

    /** Arrastrar mueve la ventana; un toque hace [tap]. En la chica, soltarla sobre la X la cierra. */
    @SuppressLint("ClickableViewAccessibility")
    private fun movable(v: View, tap: (() -> Unit)?) {
        var x = 0f; var y = 0f; var from = spot; val finger = Finger(slop, dp(44).toFloat()); var over = false
        if (tap != null) v.setOnClickListener { tap() }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { slide?.cancel(); x = e.rawX; y = e.rawY; from = spot; finger.down(x, y); over = false }
                MotionEvent.ACTION_MOVE -> if (finger.move(e.rawX, e.rawY)) {
                    if (!dragging) { dragging = true; if (mode == Mode.SMALL) showTarget() }
                    val s = Place.dragged(from, e.rawX - x, y - e.rawY); val f = frame
                    if (f != null) {
                        val near = target != null && kotlin.math.hypot(s.x + f.width / 2f - center.x, s.y + f.height / 2f - center.y) < dp(84)
                        if (near != over) { over = near; target?.animate()?.scaleX(if (near) 1.2f else 1f)?.scaleY(if (near) 1.2f else 1f)?.setDuration(120)?.start(); if (near) f.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
                        put(if (near) Spot((center.x - f.width / 2f).toInt(), (center.y - f.height / 2f).toInt()) else Place.clamp(s.x, s.y, f.width, f.height, room))
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val moved = dragging; dragging = false; hideTarget()
                    if (!moved) { if (e.actionMasked == MotionEvent.ACTION_UP && tap != null) { if (e.eventTime - e.downTime > 600 && mode == Mode.SMALL) { v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); AdaService.instance?.lookNow() } else v.performClick() } }
                    else if (over && e.actionMasked == MotionEvent.ACTION_UP) main.post { dismiss() }
                    else if (mode == Mode.SMALL) glide() else keep()
                }
            }
            true
        }
    }
    /** La chica descansa contra el costado más cercano. */
    private fun glide() {
        val f = frame ?: return; val a = spot; val b = Place.clamp(Place.side(a.x, f.width, room), a.y, f.width, f.height, room)
        slide = ValueAnimator.ofFloat(0f, 1f).apply { duration = 220; interpolator = DecelerateInterpolator(); addUpdateListener { val t = it.animatedValue as Float; put(Spot((a.x + (b.x - a.x) * t).toInt(), (a.y + (b.y - a.y) * t).toInt())) }
            addListener(object : android.animation.AnimatorListenerAdapter() { private var off = false; override fun onAnimationCancel(x: android.animation.Animator) { off = true }; override fun onAnimationEnd(x: android.animation.Animator) { if (!off) { put(b); keep() } } }); start() }
    }
    /** La manija: hacia arriba agranda, hacia abajo achica, un toque alterna. */
    @SuppressLint("ClickableViewAccessibility")
    private fun handle(v: View) {
        val finger = Finger(slop, dp(28).toFloat()); v.setOnClickListener { into(if (mode == Mode.FULL) Mode.TALK else Mode.FULL) }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> finger.down(e.rawX, e.rawY)
                MotionEvent.ACTION_MOVE -> finger.move(e.rawX, e.rawY)
                MotionEvent.ACTION_UP -> when (finger.up(e.rawX, e.rawY)) {
                    Finger.Kind.TAP -> v.performClick()
                    Finger.Kind.UP -> if (mode == Mode.TALK) into(Mode.FULL)
                    Finger.Kind.DOWN -> into(if (mode == Mode.FULL) Mode.TALK else Mode.SMALL)
                    Finger.Kind.DRAG -> {}
                }
            }
            true
        }
    }

    private var target: View? = null
    private var center = PointF()
    private fun showTarget() {
        if (target != null) return
        val s = dp(64); val all = s + dp(24); center = PointF(room.left + room.width / 2f, room.top + dp(40).toFloat() + s / 2f)
        val x = icon(R.drawable.ic_close, "") {}.apply { background = oval(0xF024142F.toInt(), gold); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val f = FrameLayout(c).apply { clipChildren = false; addView(x, FrameLayout.LayoutParams(s, s, Gravity.CENTER)) }
        val p = WindowManager.LayoutParams(all, all, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM or Gravity.LEFT; this.x = (center.x - all / 2f).toInt(); y = (center.y - all / 2f).toInt(); if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0 }
        runCatching { wm.addView(f, p); target = f; f.alpha = 0f; f.animate().alpha(1f).setDuration(140).start() }
    }
    private fun hideTarget() { target?.let { runCatching { wm.removeViewImmediate(it) } }; target = null }

    // ---- Lo que se ve ----

    private var built: Mode? = null
    private var orb: Orb? = null
    private var chip: TextView? = null
    private var column: LinearLayout? = null
    private var you: TextView? = null
    private var her: LinearLayout? = null
    private var tag: TextView? = null
    private var text: TextView? = null
    private var cards: LinearLayout? = null
    private var scroll: Tall? = null
    private var mic: ImageButton? = null
    private var stop: ImageButton? = null
    private var pen: ImageButton? = null
    private var copy: ImageButton? = null
    private var made: List<Any?>? = null
    private var last = ""
    private val follow = Follow()
    private var viewing: Pair<List<String>, Int>? = null

    private fun build() {
        val f = frame ?: return; f.removeAllViews(); built = mode; made = null; last = ""; follow.clear()
        chip = null; column = null; you = null; her = null; tag = null; text = null; cards = null; scroll = null; mic = null; stop = null; pen = null; copy = null
        val o = Orb(c); orb = o
        if (mode == Mode.SMALL) {
            f.addView(o, FrameLayout.LayoutParams(-1, -1)); movable(f) { val s = State.now; if (busy(s) || holding) into(Mode.TALK) else if (s.muted) acts.pause(false) else acts.talk() }; return
        }
        f.setOnTouchListener(null); f.setOnClickListener(null); f.isClickable = false; f.contentDescription = null
        val box = col().apply { background = round(0xF61A1621.toInt(), 28, 0xFF6E4A84.toInt()); setPadding(dp(10), 0, dp(10), dp(6)) }
        f.addView(box, FrameLayout.LayoutParams(-1, if (mode == Mode.FULL && !editing) -1 else -2))
        // Manija
        box.addView(FrameLayout(c).apply { contentDescription = if (mode == Mode.FULL) "Achicar" else "Agrandar"; addView(View(c).apply { background = round(0xFF8D6CA2.toInt(), 3) }, FrameLayout.LayoutParams(dp(44), dp(4), Gravity.CENTER)); handle(this) }, LinearLayout.LayoutParams(-1, dp(28)))
        // Encabezado: de acá se arrastra
        val head = line().apply {
            addView(o, square(44))
            chip = label("", 15f, gold, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) })
            addView(if (mode == Mode.FULL) icon(R.drawable.ic_shrink, "Achicar") { into(Mode.TALK) } else icon(R.drawable.ic_expand, "Agrandar") { into(Mode.FULL) }, square(48))
            addView(icon(R.drawable.ic_small, "Dejar solo el círculo") { into(Mode.SMALL) }, square(48)); addView(icon(R.drawable.ic_close, "Cerrar la ventana. La charla sigue") { dismiss() }, square(48))
        }
        movable(head, null); box.addView(head, LinearLayout.LayoutParams(-1, -2))
        val see = viewing
        if (see != null) { box.addView(viewer(see.first, see.second), LinearLayout.LayoutParams(-1, 0, 1f)); return }
        // El intercambio de ahora
        val list = col().apply { setPadding(dp(4), dp(4), dp(4), dp(6)) }; column = list
        you = label("", 16f, cream).apply { background = round(0xFF3B2C4E.toInt(), 20); setPadding(dp(14), dp(9), dp(14), dp(10)); visibility = View.GONE }
        val hers = col().apply { background = round(0xFF30283C.toInt(), 20); setPadding(dp(14), dp(10), dp(14), dp(11)); visibility = View.GONE }; her = hers
        tag = label("Interrumpida", 13f, soft, true).apply { visibility = View.GONE }; hers.addView(tag)
        text = label("", 16f, cream).apply { setLineSpacing(0f, 1.22f); setLinkTextColor(sky); movementMethod = android.text.method.LinkMovementMethod.getInstance() }; hers.addView(text)
        cards = col()
        list.addView(you, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END; leftMargin = dp(36); topMargin = dp(4) }); list.addView(hers, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.START; rightMargin = dp(20); topMargin = dp(8) }); list.addView(cards, LinearLayout.LayoutParams(-1, -2))
        val s = Tall(c).apply { addView(list); isVerticalScrollBarEnabled = true }; scroll = s
        box.addView(s, if (mode == Mode.FULL && !editing) LinearLayout.LayoutParams(-1, 0, 1f) else LinearLayout.LayoutParams(-1, -2))
        if (editing) { box.addView(writer(), LinearLayout.LayoutParams(-1, -2)); return }
        box.addView(line().apply {
            mic = icon(R.drawable.ic_mic, "") { val n = State.now; if (n.muted) acts.pause(false) else if (busy(n)) acts.pause(true) else acts.talk() }; addView(mic, square(48))
            stop = icon(R.drawable.ic_stop, "Parar") { acts.stop() }; addView(stop, square(48))
            addView(View(c), LinearLayout.LayoutParams(0, 1, 1f))
            if (mode == Mode.FULL) { copy = icon(R.drawable.ic_copy, "Copiar la respuesta") { State.now.reply?.text?.let { t -> c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ADA", t)); if (Build.VERSION.SDK_INT < 33) toast("Copiado") } }; addView(copy, square(48)) }
            pen = icon(R.drawable.ic_edit, "") { edit() }; addView(pen, square(48))
            addView(icon(R.drawable.ic_chat, "Abrir toda la charla") { open(Intent(c, MainActivity::class.java)) }, square(48))
        }, LinearLayout.LayoutParams(-1, -2))
    }

    /** Pone al día lo que cambió, sin volver a armar la ventana. */
    private fun fill(s: State) {
        if (frame == null) return
        val listening = s.phase == Phase.LISTENING; val fresh = !s.hearing.empty
        val stage = Stage.of(s.phase != Phase.LOADING, listening, s.phase == Phase.THINKING, s.phase == Phase.SPEAKING, s.talking || fresh && listening && s.hearing.loose.isNotEmpty(), s.muted, s.reply?.cut == true, s.reply?.error == true, s.reply != null)
        orb?.show(stage)
        if (mode == Mode.SMALL) { frame?.contentDescription = "ADA. ${stage.label}. " + if (busy(s) || holding) "Tocá para ver la charla" else if (s.muted) "Tocá para prender el micrófono" else "Tocá para hablar"; return }
        chip?.set(if (s.asking != null && stage != Stage.PAUSED) "Espero tu respuesta" else if (stage == Stage.PROCESSING && s.line.endsWith("…")) s.line else stage.label); chip?.setTextColor(if (stage == Stage.ERROR) bad else if (stage == Stage.PAUSED || stage == Stage.IDLE) soft else gold)
        val y = you ?: return; val h = her!!; val t = text!!; val list = column!!; val low = scroll!!.low()
        // La persona: lo firme en claro; lo que todavía puede cambiar, apagado.
        val mine: CharSequence = if (fresh) SpannableStringBuilder(s.hearing.text).apply { if (s.hearing.loose.isNotEmpty()) setSpan(ForegroundColorSpan(0xFFA598B3.toInt()), length - s.hearing.loose.length, length, 0) } else Signs.show(s.said)
        y.set(mine); y.visibility = if (mine.isEmpty()) View.GONE else View.VISIBLE; y.contentDescription = if (mine.isEmpty()) null else "Dijiste: $mine"
        // ADA
        val r = s.reply; val cut = r?.cut == true; val said = s.partial.ifBlank { r?.text ?: if (s.phase == Phase.SPEAKING) s.line else "" }
        if (said != last) { if (!said.startsWith(last) || last.isEmpty()) { follow.clear(); scroll?.free = false }; last = said }
        val shown = if (said.isEmpty()) "" else Rich.of(said, dp(24), soft, sky) { u -> Card.address(u)?.let { open(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } }
        if (shown is SpannableStringBuilder && s.phase == Phase.SPEAKING && !cut) follow.reach(shown.toString(), Signs.show(s.saying)).let { if (it in 1 until shown.length) shown.setSpan(ForegroundColorSpan(0xFFA598B3.toInt()), it, shown.length, 0) }
        t.set(shown); t.setTextColor(if (r?.error == true && s.partial.isBlank()) bad else cream); h.visibility = if (said.isEmpty()) View.GONE else View.VISIBLE; h.alpha = if (cut) 0.75f else 1f
        tag!!.set(if (cut) "Interrumpida" else r?.from.orEmpty()); tag!!.visibility = if (tag!!.text.isEmpty()) View.GONE else View.VISIBLE
        // Lo que quedó cortado es anterior a lo que está diciendo ahora.
        val first = if (cut) h else y; if (list.getChildAt(0) !== first) { list.removeView(first); list.addView(first, 0) }
        val key = listOf(r.takeIf { s.partial.isEmpty() && !cut && !fresh }, s.asking, mode); if (key != made) { made = key; draw(s, key[0] as Message?) }
        val on = busy(s)
        mic?.run { setImageResource(if (s.muted) R.drawable.ic_mic_off else R.drawable.ic_mic); imageTintList = ColorStateList.valueOf(if (s.muted) bad else if (listening) gold else cream); hint(if (s.muted) Halo.UNSHUSH else if (on) Halo.SHUSH else "Hablar") }
        stop?.visibility = if (on) View.VISIBLE else View.GONE; stop?.hint(if (s.phase == Phase.SPEAKING) "Interrumpir" else "Terminar")
        pen?.hint(if (s.said.isNotEmpty() || fresh) "Corregir lo que entendí" else "Escribir"); copy?.visibility = if (r != null && r.text.isNotBlank()) View.VISIBLE else View.GONE
        // Mientras habla se ve lo que está diciendo; si llega texto, lo último. Si la persona lo movió, no se toca.
        val voice = s.phase == Phase.SPEAKING && !cut && follow.at > 0; val grows = s.partial.isNotEmpty() || fresh
        scroll?.run { if (!free && (voice || grows && low)) post { val line = t.layout; if (voice) { if (line != null) reveal(h.top + t.top + line.getLineBottom(line.getLineForOffset(follow.at.coerceAtMost(line.text.length)))) } else reveal(Int.MAX_VALUE) } }
    }
    private fun TextView.set(t: CharSequence) { if (t is android.text.Spanned || text.toString() != t.toString()) text = t }
    private fun ImageButton.hint(t: String) { if (contentDescription != t) { contentDescription = t; tooltipText = t } }

    // ---- Tarjetas ----

    private fun draw(s: State, m: Message?) {
        val box = cards ?: return; box.removeAllViews()
        val list = Card.of(m?.images.orEmpty(), m?.links.orEmpty(), s.asking, AdaService.CHAMIGO_ASKS, m?.error == true, s.said, m?.let { Card.replies(it.text, it.from, it.images) }.orEmpty())
        fun put(v: View) = box.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        if (mode == Mode.TALK) {
            // En la burbuja, solo la pregunta y un resumen de lo demás.
            list.filterIsInstance<Card.Ask>().forEach { put(ask(it)) }; list.filterIsInstance<Card.Retry>().forEach { put(retry(it)) }
            val pics = m?.images.orEmpty().filterNot(Attach::isRef); val files = list.count { it is Card.Document }; val links = list.count { it is Card.Link }; val songs = list.filterIsInstance<Card.Tunes>().flatMap { it.list }
            if (songs.isNotEmpty()) put(SongCards(c, songs, acts::answer, brief = true))
            if (pics.isNotEmpty()) put(line().apply { pics.take(4).forEachIndexed { i, n -> addView(photo(n, 72) { viewing = pics to i; into(Mode.FULL) }, square(72).apply { rightMargin = dp(8) }) } })
            val more = listOfNotNull((songs.size - 1).takeIf { it > 0 }?.let { if (it == 1) "otra canción" else "otras $it canciones" }, files.takeIf { it > 0 }?.let { if (it == 1) "1 archivo" else "$it archivos" }, links.takeIf { it > 0 }?.let { if (it == 1) "1 enlace" else "$it enlaces" })
            if (more.isNotEmpty()) put(line().apply { addView(button("Ver " + more.joinToString(" y "), false) { into(Mode.FULL) }) })
            return
        }
        for (k in list) when (k) {
            is Card.Picture -> put(photo(k.name, 320) { look(listOf(k.name), 0) }.apply { layoutParams = null; minimumHeight = dp(180); maxHeight = dp(260); adjustViewBounds = true; scaleType = ImageView.ScaleType.CENTER_CROP })
            is Card.Gallery -> k.names.chunked(2).forEachIndexed { row, two -> put(line().apply { two.forEachIndexed { i, n -> addView(photo(n, 160) { look(k.names, row * 2 + i) }, LinearLayout.LayoutParams(0, dp(130), 1f).apply { if (i == 0 && two.size == 2) rightMargin = dp(8) }) } }) }
            is Card.Document -> put(document(k.ref))
            is Card.Tunes -> put(SongCards(c, k.list, acts::answer))
            is Card.Link -> put(line().apply { background = ripple(round(PANEL, 16, edge)); minimumHeight = dp(56); setPadding(dp(14), dp(8), dp(10), dp(8)); contentDescription = "Abrir ${k.title}, en ${Card.host(k.url)}"
                addView(col().apply { addView(label(k.title, 15f, sky).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }); addView(label(Card.host(k.url), 13f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(image(R.drawable.ic_next, soft), square(24)); setOnClickListener { open(Intent(Intent.ACTION_VIEW, Uri.parse(k.url))) } })
            is Card.Ask -> put(ask(k))
            is Card.Retry -> put(retry(k))
            is Card.Options -> put(Flow(c, dp(8)).apply { k.list.forEach { (t, what) -> addView(button(t, false) { if (what.endsWith(" ")) edit(what) else acts.answer(what) }) } })
        }
    }

    /** Los botones responden por el mismo camino que la voz: el permiso lo sigue decidiendo el servicio. */
    private fun ask(k: Card.Ask) = col().apply {
        background = round(0xFF2E1E36.toInt(), 20, gold); setPadding(dp(16), dp(12), dp(16), dp(12)); addView(label(if (k.duet) "Duet pregunta: ${k.question}" else k.question, 16f, cream))
        val row = Flow(c, dp(8)); fun done(f: () -> Unit) { for (i in 0 until row.childCount) row.getChildAt(i).run { isEnabled = false; alpha = 0.5f }; f() }
        k.answers.forEachIndexed { i, a -> row.addView(button(a, i == 0) { done { acts.answer(a) } }) }
        if (k.duet) { row.addView(button("Escribirle", false) { edit("Duet, ") }); row.addView(button("Ahora no", false) { done { acts.later() } }) }
        addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }
    private fun retry(k: Card.Retry) = line().apply { addView(button("Probar de nuevo", true) { acts.again(k.said) }) }

    private fun document(ref: String) = col().apply {
        val name = Attach.name(ref); val f = mind.files.file(ref); background = round(PANEL, 16, edge); setPadding(dp(14), dp(10), dp(14), dp(10))
        addView(line().apply { addView(image(kind(name), gold), square(28)); addView(col().apply {
            addView(label(name, 15f, cream).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.MIDDLE })
            addView(label(if (f == null) "Ya no está en el teléfono" else mind.files.about(ref), 13f, if (f == null) bad else soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }) })
        if (f == null) return@apply
        val peek = label(mind.files.text(ref).trim().take(1500), 14f, soft).apply { visibility = View.GONE }
        addView(Flow(c, dp(8)).apply {
            addView(button("Abrir", true) { open(Intent(Intent.ACTION_VIEW).setDataAndType(mind.files.uri(ref), Files.mime(name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "No hay ninguna app para abrirlo") })
            if (peek.text.isNotBlank()) addView(button("Vista previa", false) { peek.visibility = if (peek.visibility == View.GONE) View.VISIBLE else View.GONE })
            addView(job("Guardar", "Guardando…", "Guardado en Descargas") { mind.files.save(name, f.readBytes()) }); addView(button("Compartir", false) { share(mind.files.uri(ref), Files.mime(name)) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        addView(peek, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    /** Un botón que tarda: muestra que está en eso, y después si salió o no. */
    private fun job(t: String, doing: String, done: String, work: () -> Unit): Button = button(t, false) {}.apply { setOnClickListener {
        isEnabled = false; text = doing
        work.let { w -> hands.execute { val r = runCatching(w); main.post { isEnabled = r.isFailure; text = if (r.isSuccess) done else "No se pudo. Reintentar"; r.exceptionOrNull()?.let { e -> Report.note(Faults.OTHER, "No pude guardar un archivo", e) } } } }
    } }

    private fun photo(name: String, side: Int, tap: () -> Unit) = ImageView(c).apply {
        background = round(0xFF362D45.toInt(), 16); clipToOutline = true; foreground = ripple(round(0, 16)); scaleType = ImageView.ScaleType.CENTER; setImageDrawable(wait()); setOnClickListener { tap() }
        val about = mind.photos.origin(name).second; contentDescription = "Ver imagen" + if (about.isBlank()) "" else ": $about"
        load(name, dp(side)) { b -> if (b != null) { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(b); alpha = 0.2f; animate().alpha(1f).setDuration(160).start() } else { setImageResource(R.drawable.ic_image); imageTintList = ColorStateList.valueOf(bad); contentDescription = "Esta imagen ya no está"; setOnClickListener(null) } }
    }
    private fun wait() = ProgressBar(c).indeterminateDrawable.mutate().apply { setTint(gold); setBounds(0, 0, dp(28), dp(28)); (this as? android.graphics.drawable.Animatable)?.start() }
    private fun load(name: String, side: Int, then: (Bitmap?) -> Unit) = hands.execute { val b = runCatching { mind.photos.bitmap(name, side) }.getOrNull(); main.post { then(b) } }

    private fun look(names: List<String>, at: Int) { viewing = names to at; into(Mode.FULL) }
    private fun viewer(names: List<String>, at: Int) = col().apply {
        val n = names[at]; val (page, about) = mind.photos.origin(n); val img = Zoom(c); addView(img, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4); bottomMargin = dp(6) })
        img.contentDescription = about.ifBlank { "Imagen ${at + 1} de ${names.size}" }; img.wait(true); load(n, room.width) { b -> img.wait(false); if (b != null) img.set(b) else addView(label("Esta imagen ya no está en el teléfono.", 15f, bad), 0) }
        if (about.isNotBlank()) addView(label(about, 14f, soft).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        addView(HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; addView(line().apply {
            if (names.size > 1) { addView(icon(R.drawable.ic_back, "Anterior") { look(names, (at + names.size - 1) % names.size) }, square(48)); addView(label("${at + 1} de ${names.size}", 14f, soft)); addView(icon(R.drawable.ic_next, "Siguiente") { look(names, (at + 1) % names.size) }, square(48)) }
            fun more(v: View) = addView(v, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            more(button("Volver", true) { viewing = null; into(Mode.FULL) }); more(job("Guardar", "Guardando…", "Guardada en Descargas") { mind.files.save("imagen-${n.take(8)}.jpg", mind.photos.file(n)!!.readBytes(), "image/jpeg") }); more(button("Compartir", false) { share(mind.photos.uri(n), "image/jpeg") })
            Card.address(page)?.let { u -> more(button("De dónde salió", false) { open(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }) }
        }) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    }

    private fun share(u: Uri, type: String) = open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", u) }, null))
    /** Abre algo afuera y se hace chiquita, para no taparlo. */
    private fun open(i: Intent, wrong: String = "No pude abrirlo") {
        val ok = runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) { toast(wrong); return }
        if (i.component?.className != MainActivity::class.java.name) { val small = store.bubbleSmall; into(Mode.SMALL); store.bubbleSmall = small }
    }
    private fun toast(t: String) = Toast.makeText(c, t, Toast.LENGTH_SHORT).show()

    // ---- Escribir ----

    /** Solo cuando la persona lo pide. Mientras escribe, ADA se calla y no escucha. */
    internal fun edit(start: String? = null) {
        val s = State.now; val t = start ?: s.hearing.text.ifEmpty { s.said }; draft = t; fixing = start == null && t.isNotEmpty()
        if (busy(s) && s.asking == null) acts.stop()
        editing = true; viewing = null; if (mode == Mode.SMALL) mode = Mode.TALK
        build(); shape(); fill(State.now); home(); apply()
        field?.run { requestFocus(); setSelection(length()); postDelayed({ c.getSystemService(InputMethodManager::class.java).showSoftInput(this, 0) }, 160) }
    }
    private var draft = ""; private var fixing = false; private var field: EditText? = null
    private fun writer() = line().apply {
        val e = EditText(c).apply { setText(draft); hint = if (fixing) "Corregí lo que entendí" else "Mensaje"; contentDescription = hint; textSize = 16f; setTextColor(cream); setHintTextColor(soft); background = round(0xFF292333.toInt(), 20, gold); setPadding(dp(14), dp(10), dp(14), dp(10)); minHeight = dp(48); maxLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE; imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN }; field = e
        addView(icon(R.drawable.ic_close, "Cancelar") { endEdit() }, square(48)); addView(e, LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_send, "Enviar") { val t = e.text.toString().trim(); if (t.isNotEmpty()) { val asked = State.now.asking != null; endEdit(); if (asked && !fixing) acts.answer(t) else acts.again(t) } }.apply { imageTintList = ColorStateList.valueOf(gold) }, square(48))
    }
    internal fun endEdit() { field?.let { c.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }; field = null; into(mode) }

    // ---- Piezas ----

    private val cream = 0xFFFAF4FC.toInt(); private val soft = 0xFFBAAFC6.toInt(); private val gold get() = Tint.now.main; private val sky = 0xFF86C5F4.toInt(); private val bad = 0xFFFF9B85.toInt(); private val edge = 0xFF3C3549.toInt()
    private fun dp(v: Int) = (v * c.resources.displayMetrics.density).toInt()
    private fun col() = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    private fun line() = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun square(v: Int) = LinearLayout.LayoutParams(dp(v), dp(v))
    private fun round(color: Int, r: Int, line: Int = 0) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat(); if (line != 0) setStroke(dp(1), line) }
    private fun oval(color: Int, line: Int = 0) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color); if (line != 0) setStroke(dp(1), line) }
    private fun ripple(d: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), d, GradientDrawable().apply { shape = d.shape; cornerRadius = d.cornerRadius; setColor(-1) })
    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(c).apply { text = t; textSize = size; setTextColor(color); typeface = if (bold) Face.bold else Face.plain }
    private fun image(img: Int, color: Int) = ImageView(c).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(color) }
    private fun icon(img: Int, about: String, action: () -> Unit) = ImageButton(c).apply { setImageResource(img); contentDescription = about; tooltipText = about; imageTintList = ColorStateList.valueOf(cream); background = ripple(oval(0)); scaleType = ImageView.ScaleType.CENTER; setPadding(0, 0, 0, 0); stateListAnimator = null; setOnClickListener { action() } }
    private fun button(t: String, strong: Boolean, action: () -> Unit) = Button(c).apply { text = t; isAllCaps = false; textSize = 15f; setTextColor(if (strong) 0xFF1D0A22.toInt() else cream); stateListAnimator = null; background = if (strong) Lit(dp(24).toFloat()).touch() else ripple(round(PANEL, 24, 0xFF584A6B.toInt())); minHeight = dp(48); minimumHeight = dp(48); minWidth = dp(48); minimumWidth = dp(48); setPadding(dp(18), 0, dp(18), 0); setOnClickListener { action() } }

    private companion object {
        const val SMALL = 72
        const val PANEL = 0xFF2A2435.toInt()
        /** Sin foco y sin quedarse con lo que se toca afuera. */
        const val FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val hands: java.util.concurrent.ExecutorService = Executors.newFixedThreadPool(2) { r -> Thread(r, "ada-tarjetas").apply { isDaemon = true } }
    }
}

/** Crece con lo que tiene adentro, hasta un tope; de ahí en más se desliza. */
private class Tall(c: Context) : ScrollView(c) {
    var most = 0; set(v) { if (field != v) { field = v; requestLayout() } }
    override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, if (most > 0 && MeasureSpec.getMode(h) != MeasureSpec.EXACTLY) MeasureSpec.makeMeasureSpec(if (MeasureSpec.getMode(h) == MeasureSpec.AT_MOST) minOf(most, MeasureSpec.getSize(h)) else most, MeasureSpec.AT_MOST) else h)
    /** La movió la persona: de ahí en más la maneja ella. */
    var free = false
    override fun onInterceptTouchEvent(e: MotionEvent) = super.onInterceptTouchEvent(e).also { if (it) free = true }
    fun reveal(y: Int) { val end = ((getChildAt(0)?.height ?: 0) - height).coerceAtLeast(0); if (y == Int.MAX_VALUE) smoothScrollTo(0, end) else if (y > scrollY + height || y < scrollY) smoothScrollTo(0, (y - height / 3).coerceIn(0, end)) }
    fun low() = (getChildAt(0)?.height ?: 0) - height - scrollY < 60 * resources.displayMetrics.density
}

/** El aro en chiquito: gira y se enciende con el sonido real, y se queda quieto si no pasa nada. */
internal class Orb(c: Context) : View(c), Choreographer.FrameCallback {
    private var stage = Stage.IDLE; private val loud = Loudness(); private var level = 0f; private var spin = 0f; private var last = 0L; private var ticking = false
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }; private val box = RectF()
    private val moving get() = stage in listOf(Stage.LISTENING, Stage.USER_SPEAKING, Stage.PROCESSING, Stage.SPEAKING, Stage.CONNECTING, Stage.INTERRUPTED)
    fun show(s: Stage) { if (s != stage) { stage = s; invalidate() }; start() }
    private fun start() { if (!ticking && moving && isAttachedToWindow) { ticking = true; last = 0; Choreographer.getInstance().postFrameCallback(this) } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); start() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); ticking = false; Choreographer.getInstance().removeFrameCallback(this) }
    override fun doFrame(now: Long) {
        if (!ticking) return; if (!moving) { ticking = false; level = 0f; invalidate(); return }
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f); last = now
        val real = if (stage == Stage.SPEAKING) State.voiceLevel else if (stage == Stage.PROCESSING || stage == Stage.CONNECTING) 0f else State.level
        level += (loud.of(real) - level) * (1 - kotlin.math.exp(-dt * 14)); spin += dt * (70 + 260 * level + if (stage == Stage.PROCESSING) 120 else 0); invalidate(); Choreographer.getInstance().postFrameCallback(this)
    }
    override fun onDraw(k: Canvas) {
        val s = minOf(width, height).toFloat(); val x = width / 2f; val y = height / 2f; val quiet = !moving
        fill.color = 0xF21A1621.toInt(); k.drawCircle(x, y, s * 0.46f, fill)
        val r = s * (0.31f + 0.05f * level); box.set(x - r, y - r, x + r, y + r)
        stroke.color = if (stage == Stage.PAUSED || stage == Stage.ERROR) 0xFFFF9B85.toInt() else Tint.alpha(Tint.now.main, 0x66); stroke.strokeWidth = s * 0.022f; k.drawOval(box, stroke)
        if (stage == Stage.PAUSED) { k.drawLine(x - r * 0.45f, y - r * 0.45f, x + r * 0.45f, y + r * 0.45f, stroke); return }
        if (quiet) { stroke.color = Tint.now.main; stroke.strokeWidth = s * 0.05f; k.drawArc(box, 130f, 110f, false, stroke); return }
        for ((i, a) in floatArrayOf(spin, 130 - spin * 0.7f, 250 + spin * 0.45f).withIndex()) {
            val long = 70f - 14 * i + 60 * level; val w = s * (0.04f + 0.05f * level) * (1 - 0.18f * i)
            val hue = if (i == 0) Tint.now.glow else if (i % 2 == 0) Tint.now.deep else Tint.now.main; stroke.color = Tint.alpha(hue, 0x3A); stroke.strokeWidth = w * 2.4f; k.drawArc(box, a, long, false, stroke); stroke.color = hue; stroke.strokeWidth = w; k.drawArc(box, a, long, false, stroke)
        }
    }
}

/** Una imagen entera, que se agranda con dos dedos o con dos toques. */
@SuppressLint("ClickableViewAccessibility")
private class Zoom(c: Context) : FrameLayout(c) {
    private val img = ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER }; private val wheel = ProgressBar(c); private var k = 1f
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(d: ScaleGestureDetector): Boolean { to(k * d.scaleFactor); return true } })
    private val taps = GestureDetector(c, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onDoubleTap(e: MotionEvent): Boolean { to(if (k > 1.2f) 1f else 2.5f); return true }
        override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean { img.translationX -= dx; img.translationY -= dy; hold(); return true }
    })
    init { clipToOutline = true; clipChildren = true; addView(img, LayoutParams(-1, -1)); addView(wheel, LayoutParams(-2, -2, Gravity.CENTER)) }
    fun set(b: Bitmap) = img.setImageBitmap(b)
    fun wait(on: Boolean) { wheel.visibility = if (on) VISIBLE else GONE }
    private fun to(v: Float) { k = v.coerceIn(1f, 5f); img.scaleX = k; img.scaleY = k; hold() }
    private fun hold() { val x = width * (k - 1) / 2; val y = height * (k - 1) / 2; img.translationX = img.translationX.coerceIn(-x, x); img.translationY = img.translationY.coerceIn(-y, y) }
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); if (!pinch.isInProgress) taps.onTouchEvent(e); return true }
}
