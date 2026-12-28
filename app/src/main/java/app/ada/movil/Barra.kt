package app.ada.movil

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.LinearLayout
import app.ada.movil.core.*
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

/** La luz de lo elegido: clara en las puntas y con el color de la app en el medio. */
internal fun shine(l: Float, r: Float, t: Tint = Tint.now, tile: Shader.TileMode = Shader.TileMode.CLAMP): Shader { return LinearGradient(l, 0f, r, 0f, intArrayOf(Tint.mix(t.main, -1, 0.68f), Tint.mix(t.main, t.deep, 0.3f), Tint.mix(t.main, 0xFFBFE3FF.toInt(), 0.7f)), floatArrayOf(0f, 0.55f, 1f), tile) }

/** Una foto que llena su lugar, con las esquinas redondeadas. */
class Tapa(private val b: Bitmap, private val round: Float) : android.graphics.drawable.Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val f = RectF(); private val s = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { p.shader = it }
    override fun onBoundsChange(r: Rect) { f.set(r); val k = max(f.width() / b.width, f.height() / b.height); s.setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(f.left + (f.width() - b.width * k) / 2, f.top + (f.height() - b.height * k) / 2) }) }
    override fun draw(k: Canvas) = k.drawRoundRect(f, round, round, p)
    override fun setAlpha(v: Int) { p.alpha = v }
    override fun setColorFilter(c: ColorFilter?) { p.colorFilter = c }
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Un botón de color: la misma luz de la sección elegida abajo. Al tocarlo, la luz lo recorre de punta a punta. */
class Lit(private val round: Float, /** Claro de un solo lado. */ private val side: Boolean = false, private val tint: () -> Tint = { Tint.now }) : android.graphics.drawable.Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val f = RectF(); private val m = Matrix(); private var x = 0f; private var down = false; private var run: ValueAnimator? = null
    private var made: Shader? = null; private var key: Any? = null; private var clear = 255
    override fun isStateful() = true
    override fun onStateChange(s: IntArray): Boolean { val on = android.R.attr.state_pressed in s; if (on && !down) go(); down = on; return false }
    private fun go() { if (!ValueAnimator.areAnimatorsEnabled()) return; run?.cancel(); run = ValueAnimator.ofFloat(0f, 1f).apply { duration = 620; interpolator = PathInterpolator(0.25f, 0.85f, 0.2f, 1f); addUpdateListener { x = it.animatedValue as Float; invalidateSelf() }; start() } }
    override fun draw(k: Canvas) { f.set(bounds); val t = tint(); val now = Triple(f.left, f.right, t.id); if (now != key) { key = now; made = if (side) LinearGradient(f.left, 0f, f.right, 0f, intArrayOf(t.glow, t.main, Tint.mix(t.main, Color.BLACK, 0.14f)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.MIRROR) else shine(f.left, f.right, t, Shader.TileMode.MIRROR) }
        // Una vuelta entera del dibujo espejado termina justo donde empezó.
        m.setTranslate(f.width() * 2 * x, 0f); made!!.setLocalMatrix(m); p.shader = made; p.alpha = clear; val r = min(round, min(f.width(), f.height()) / 2); k.drawRoundRect(f, r, r, p) }
    override fun getOutline(o: Outline) { o.setRoundRect(bounds, min(round, min(bounds.width(), bounds.height()) / 2f)) }
    override fun setAlpha(v: Int) { clear = v; invalidateSelf() }
    override fun setColorFilter(c: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
    /** Con el brillo del toque encima. */
    fun touch() = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), this, GradientDrawable().apply { cornerRadius = round; setColor(-1) })
}
/** Las secciones de abajo. La elegida se estira, se ilumina y dice su nombre; de las demás se ve solo el ícono. La última va aparte, en su propia burbuja. Al cambiar, la luz pasa de una a otra. */
@SuppressLint("ViewConstructor")
class NavBar(c: Context, private val items: List<Item>, private val from: Int, private val to: Int, pick: (String) -> Unit) : ViewGroup(c) {
    class Item(val id: String, val icon: Int, val word: String, val about: String)
    private val d = resources.displayMetrics.density; private val pad = 5 * d; private val small = 54 * d; private val gap = 10 * d
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Face.bold; textSize = 16 * d * resources.configuration.fontScale.coerceIn(0.9f, 1.15f) }
    private var t = 1f; private val f = RectF(); private var run: ValueAnimator? = null
    init { setWillNotDraw(false)
        items.forEachIndexed { i, x -> addView(Button(c).apply { contentDescription = x.about; isSelected = i == to; stateListAnimator = null; minimumWidth = 0; minWidth = 0; minimumHeight = 0; minHeight = 0; val m = GradientDrawable().apply { cornerRadius = 26 * d; setColor(-1) }; background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, m); setOnClickListener { pick(x.id) } }) }
        if (from in items.indices && to in items.indices && from != to && ValueAnimator.areAnimatorsEnabled()) { t = 0f; run = ValueAnimator.ofFloat(0f, 1f).apply { duration = 380; interpolator = PathInterpolator(0.25f, 0.85f, 0.2f, 1f); addUpdateListener { t = it.animatedValue as Float; invalidate() }; start() } } }
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h)); for (i in items.indices) { val s = slot(i, to); getChildAt(i).measure(MeasureSpec.makeMeasureSpec((s.second - s.first).toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((measuredHeight - 2 * pad).toInt(), MeasureSpec.EXACTLY)) } }
    override fun onLayout(x: Boolean, l: Int, a: Int, r: Int, b: Int) { for (i in items.indices) getChildAt(i).run { val s = slot(i, to).first.toInt(); layout(s, pad.toInt(), s + measuredWidth, pad.toInt() + measuredHeight) } }
    /** De dónde a dónde va la opción [i] cuando la elegida es [on]. */
    private fun slot(i: Int, on: Int): Pair<Float, Float> { val n = items.size; val last = n - 1; val all = measuredWidth - 4 * pad - gap; val s = min(small, all / (n + 1)); val tail = min(s, measuredHeight - 2 * pad)
        // Sin nada elegido, los de la barra se reparten el lugar.
        val each = if (on in items.indices) s else (all - tail) / last; val big = if (on == last) all - s * last else all - s * (last - 1) - tail
        val l = pad + each * i + (if (on in 0 until i) big - s else 0f) + if (i == last) 2 * pad + gap else 0f; return l to l + if (i == on) big else if (i == last) tail else each }
    /** Dónde termina la barra, sin contar la que va aparte. */
    private fun edge(on: Int) = slot(items.size - 2, on).second + pad
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); run?.cancel(); t = 1f }
    override fun onDraw(k: Canvas) { val h = height.toFloat(); val y = h / 2; val r = y - pad; p.shader = null
        val half = d / 2; fun base(l: Float, e: Float) { p.style = Paint.Style.FILL; p.color = 0xFF121015.toInt(); k.drawRoundRect(l, 0f, e, h, y, y, p); p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = 0x1FFFFFFF; k.drawRoundRect(l + half, half, e - half, h - half, y, y, p); p.style = Paint.Style.FILL }
        val end = if (t < 1f && from in items.indices) edge(from) + (edge(to) - edge(from)) * t else edge(to); base(0f, end); base(end + gap, width.toFloat())
        fun at(i: Int): Pair<Float, Float> { val b = slot(i, to); if (t >= 1f || from !in items.indices) return b; val a = slot(i, from); return a.first + (b.first - a.first) * t to a.second + (b.second - a.second) * t }
        val lit = to in items.indices; if (lit) { val a = if (from in items.indices) slot(from, from) else slot(to, to); val b = slot(to, to); f.set(a.first + (b.first - a.first) * t, pad, a.second + (b.second - a.second) * t, h - pad); p.shader = shine(f.left, f.right); p.color = -1; k.drawRoundRect(f, r, r, p); p.shader = null }
        val side = 23 * d
        items.forEachIndexed { i, x -> val (l, e) = at(i); val on = if (!lit) 0f else if (i == to) t else if (i == from) 1 - t else 0f; val word = ink.measureText(x.word); val by = 8 * d; val whole = side + (by + word) * on; val s = (l + e - whole) / 2
            // Se oscurece recién cuando la luz lo tapa.
            val under = if (lit) ((min(f.right, s + side) - maxOf(f.left, s)) / side).coerceIn(0f, 1f) else 0f; Charts.icon(k, context, x.icon, s, y - side / 2, side, Tint.mix(GREY, DARK, under))
            if (on > 0.35f) { k.save(); k.clipRect(f.left, 0f, f.right - 6 * d, h); ink.color = Tint.alpha(DARK, (255 * ((on - 0.35f) / 0.65f)).toInt()); k.drawText(x.word, s + side + by, y - (ink.ascent() + ink.descent()) / 2, ink); k.restore() } } }
    companion object { const val GREY = 0xFFA39CAB.toInt(); const val DARK = 0xFF16101D.toInt() }
}

/** Lo que se sabe de este momento, para la frase del saludo. Lee el calendario: va fuera del hilo de la pantalla. */
internal fun moment(a: Context, store: Store, mind: Mind): Moment { val b = Book.get(a).habits; val now = LocalDateTime.now(); val day = LocalDate.now().toEpochDay(); val ms = System.currentTimeMillis(); val due = b.due(day); val left = b.left(day)
    val sky = runCatching { Charts.forecast(a)?.days?.firstOrNull() }.getOrNull(); val soon = runCatching { Agenda.day(a, 0).firstOrNull { !it.whole && it.from > ms } }.getOrNull(); val then = runCatching { Agenda.day(a, 1).firstOrNull() }.getOrNull()
    val best = due.map { it.name to b.stats(it) }.filter { !it.second.weeks }.maxByOrNull { it.second.streak }
    return Moment(now, left.map { it.name }, due.size - left.size, best?.let { it.first to it.second.streak }, soon?.let { it.title to Agenda.hour(it.from) }, then?.title.orEmpty(), mind.db.chats().filter { it.id != mind.db.chat }.sortedByDescending { it.at }.map { it.title to ((ms - it.at) / 86_400_000L).toInt() },
        store.memories, if (store.talkedAt > 0) ((ms - store.talkedAt) / 86_400_000L).toInt() else 0, sky?.max, (sky?.rain ?: 0) >= 60, b.feelings.lastOrNull { it.day == day }?.level ?: 0, b.away) }

/** La frase de abajo del saludo. Cambia cada vez que se abre la charla vacía, o al tocarla. */
internal fun MainActivity.hello(): View { val v = label(hello, 18f, soft).apply { gravity = android.view.Gravity.CENTER_VERTICAL; minHeight = dp(48); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE }
    fun roll() { val app = applicationContext; kotlin.concurrent.thread(isDaemon = true, name = "ada-saludo") { val seen = store.hellos.split('\n'); val t = runCatching { Hellos.pick(moment(app, store, mind), seen) }.getOrElse { Hellos.ALWAYS.random() }
        runOnUiThread { val raw = t; hello = Signs.show(raw); store.hellos = (seen + raw).filter { it.isNotEmpty() }.takeLast(30).joinToString("\n"); if (!v.isAttachedToWindow) { v.text = hello; return@runOnUiThread }
            if (!ValueAnimator.areAnimatorsEnabled()) { v.text = hello; return@runOnUiThread }
            v.animate().alpha(0f).setDuration(if (v.text.isEmpty()) 0 else 120).withEndAction { v.text = hello; v.translationY = dp(12).toFloat(); v.animate().alpha(1f).translationY(0f).setDuration(280).setInterpolator(PathInterpolator(0.1f, 0.8f, 0.2f, 1f)).start() }.start() } } }
    v.setOnClickListener { roll() }; if (hello.isEmpty()) roll(); return v }
