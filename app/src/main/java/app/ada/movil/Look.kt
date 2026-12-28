package app.ada.movil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import app.ada.movil.core.Tint
import kotlin.math.*

/** Lo que se dibuja a mano: degradés, mapas de días, caritas y festejos. */
object Look {
    fun icon(id: String) = when (id) {
        "agua" -> R.drawable.hb_agua; "libro" -> R.drawable.hb_libro; "pesa" -> R.drawable.hb_pesa; "luna" -> R.drawable.hb_luna; "flor" -> R.drawable.hb_flor; "mano" -> R.drawable.hb_mano
        "casa" -> R.drawable.hb_casa; "lapiz" -> R.drawable.hb_lapiz; "corazon" -> R.drawable.hb_corazon; "comida" -> R.drawable.hb_comida; "correr" -> R.drawable.hb_correr; "musica" -> R.drawable.hb_musica
        "plata" -> R.drawable.hb_plata; "pata" -> R.drawable.hb_pata; "sol" -> R.drawable.hb_sol; "cerebro" -> R.drawable.hb_cerebro; "codigo" -> R.drawable.hb_codigo; else -> R.drawable.hb_estrella
    }
    val MOODS = intArrayOf(0xFF8FA8FF.toInt(), 0xFFB39BFF.toInt(), 0xFF5FD6D0.toInt(), 0xFFFFD166.toInt(), 0xFFF58FC6.toInt())
    /** Los íconos van todos con el color elegido para la app. */
    val accent get() = Tint.now.main
    fun shade(color: Int, level: Int) = when (level) { 0 -> 0x16FFFFFF; 1 -> Tint.alpha(color, 0x4D); 2 -> Tint.alpha(color, 0x8C); 3 -> Tint.alpha(color, 0xC4); else -> color }

    private val paint = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }
    /** Cuadraditos por semana, de lunes a domingo, terminando en la semana de [last]. */
    fun heat(k: Canvas, w: Float, h: Float, weeks: Int, last: Long, color: Int, first: Long, today: Long, shade: (Long) -> Int) {
        val p = paint.get()!!; val cell = min(w / weeks, h / 7); val gap = cell * 0.18f; val r = cell * 0.24f; val monday = last - Math.floorMod(last + 3, 7L)
        // Si sobra ancho se reparte entre las columnas, para que llegue de punta a punta.
        val step = if (weeks > 1) (w - (cell - gap)) / (weeks - 1) else cell
        for (c in 0 until weeks) for (d in 0 until 7) {
            val day = monday - 7L * (weeks - 1 - c) + d; if (day > today) continue
            p.style = Paint.Style.FILL; p.color = if (day < first) 0x0AFFFFFF else shade(color, shade(day)); val x = c * step; val y = d * cell + gap / 2
            k.drawRoundRect(x, y, x + cell - gap, y + cell - gap, r, r, p)
            if (day == today) { p.style = Paint.Style.STROKE; p.strokeWidth = max(1.5f, cell * 0.07f); p.color = 0xB3FFFFFF.toInt(); k.drawRoundRect(x, y, x + cell - gap, y + cell - gap, r, r, p) }
        }
    }

    /** Una carita: cada ánimo tiene su forma y su color, para que no dependa solo del color. */
    fun face(k: Canvas, cx: Float, cy: Float, r: Float, level: Int, color: Int) {
        val p = paint.get()!!; p.style = Paint.Style.FILL; p.color = color; val path = Path()
        val (n, depth) = when (level) { 1 -> 3 to 0.07f; 2 -> 4 to 0.07f; 3 -> 0 to 0f; 4 -> 6 to 0.08f; else -> 9 to 0.09f }
        for (i in 0..72) { val a = i * 2 * PI / 72; val q = r * (1 - depth.toFloat() + depth * cos(n * a + if (level == 1) PI else 0.0)).toFloat(); val x = cx + q * cos(a - PI / 2).toFloat(); val y = cy + q * sin(a - PI / 2).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        path.close(); k.drawPath(path, p)
        p.color = 0xFF1D0A22.toInt(); val e = r * 0.085f; k.drawCircle(cx - r * 0.28f, cy - r * 0.14f, e, p); k.drawCircle(cx + r * 0.28f, cy - r * 0.14f, e, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.1f; p.strokeCap = Paint.Cap.ROUND; val m = floatArrayOf(-0.2f, -0.1f, 0f, 0.14f, 0.26f)[level - 1] * r; val y = cy + r * (if (level < 3) 0.36f else 0.24f)
        val s = Path().apply { moveTo(cx - r * 0.3f, y); quadTo(cx, y + 2 * m, cx + r * 0.3f, y) }; k.drawPath(s, p); p.strokeCap = Paint.Cap.BUTT; p.style = Paint.Style.FILL
    }

    /** El círculo de ADA para la pantalla de inicio, con el color elegido. */
    fun orb(n: Int): Bitmap { val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val k = Canvas(b); val c = n / 2f; val t = Tint.now; val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(c * 0.7f, c * 0.5f, n * 0.85f, Tint.mix(0xFF1A1230.toInt(), t.main, 0.42f), Tint.mix(0xFF120C1C.toInt(), t.deep, 0.3f), Shader.TileMode.CLAMP); k.drawCircle(c, c, c * 0.97f, p)
        p.shader = SweepGradient(c, c, intArrayOf(Tint.alpha(t.deep, 0x55), t.deep, t.main, t.glow, t.main, Tint.alpha(t.deep, 0x55)), null); p.style = Paint.Style.STROKE; p.strokeWidth = n * 0.075f; k.drawCircle(c, c, c * 0.6f, p); return b }
    fun ring(n: Int, share: Float, color: Int): Bitmap { val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); dial(Canvas(b), n.toFloat(), share, color, Tint.now.main); return b }
    fun dial(k: Canvas, n: Float, share: Float, a: Int, b: Int) { val p = Paint(Paint.ANTI_ALIAS_FLAG); val w = n * 0.12f; val o = RectF(w / 2, w / 2, n - w / 2, n - w / 2); p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND
        p.color = 0x2EFFFFFF; k.drawOval(o, p); if (share <= 0) return
        p.color = -1; p.shader = LinearGradient(0f, 0f, n, n, b, a, Shader.TileMode.CLAMP); k.drawArc(o, -90f, 360 * share.coerceAtMost(1f), false, p) }
}

/** Manchas de color fundidas sobre oscuro. [live]: si las luces se pasean. [over]: algo más, que recibe los segundos que pasaron. */
class Mesh(private val radius: Float, private val base: Int = 0xFF1C1428.toInt(), private val strength: Int = 0xB0, private val a: () -> Int = { Tint.now.deep }, private val b: () -> Int = { Tint.now.main }, private val c: () -> Int = { 0xFF5B7BFF.toInt() }, live: Boolean = false, private val over: ((Canvas, RectF, Float) -> Unit)? = null) : Moving(live, 11000, if (over != null) 33 else 50) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val f = RectF(); private var made = Rect(); private var spots = emptyList<Shader>(); private val m = Matrix(); private val clip = Path()
    override fun draw(k: Canvas) {
        f.set(bounds); if (f.isEmpty) return; val w = f.width(); val h = f.height(); val big = max(w, h)
        if (made != bounds) { made = Rect(bounds); clip.reset(); clip.addRoundRect(f, radius, radius, Path.Direction.CW)
            fun spot(x: Float, y: Float, r: Float, col: Int) = RadialGradient(f.left + x * w, f.top + y * h, r * big, intArrayOf(Tint.alpha(col, strength), Tint.alpha(col, strength / 3), Tint.alpha(col, 0)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            spots = listOf(spot(0.05f, 0f, 0.62f, a()), spot(0.98f, 0.12f, 0.5f, b()), spot(0.6f, 1.15f, 0.55f, c())) }
        val q = at * 2 * PI.toFloat()
        p.shader = null; p.color = base; k.drawRoundRect(f, radius, radius, p); p.color = -1
        spots.forEachIndexed { i, s -> val x = if (q == 0f) 0f else sin(q + i * 2.1f) - sin(i * 2.1f); val y = if (q == 0f) 0f else cos(q + i * 1.4f) - cos(i * 1.4f); m.setTranslate(x * w * 0.13f, y * h * 0.16f); s.setLocalMatrix(m); p.shader = s; k.drawRoundRect(f, radius, radius, p) }
        over?.let { k.save(); k.clipPath(clip); it(k, f, seconds); k.restore() }
    }
    override fun getOutline(o: Outline) = o.setRoundRect(bounds, radius)
}

/** Una vista que solo dibuja. */
class Drawn(c: Context, private val wide: Int = 0, private val tall: Int = 0, private val f: (Canvas, Float, Float) -> Unit) : View(c) {
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(if (wide > 0) resolveSize(wide, w) else MeasureSpec.getSize(w), if (tall > 0) resolveSize(tall, h) else MeasureSpec.getSize(h))
    override fun onDraw(k: Canvas) = f(k, width.toFloat(), height.toFloat())
}

/** Papelitos que saltan una vez y se van. No tapa los toques y respeta «quitar animaciones». */
class Burst(c: Context, private val x: Float, private val y: Float, private val colors: IntArray, private val many: Int) : View(c) {
    private class Bit(val a: Double, val v: Float, val s: Float, val c: Int, val turn: Float)
    private val d = resources.displayMetrics.density; private val rnd = java.util.Random(); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var t = 0f
    private val bits = List(many) { Bit(-PI / 2 + (rnd.nextDouble() - 0.5) * PI * 1.5, (90 + rnd.nextInt(170)) * d, (3 + rnd.nextInt(4)) * d, colors[rnd.nextInt(colors.size)], rnd.nextFloat() * 720) }
    override fun onDraw(k: Canvas) { bits.forEach { b -> val q = 1 - (1 - t) * (1 - t); val px = x + cos(b.a).toFloat() * b.v * q; val py = y + sin(b.a).toFloat() * b.v * q + 260 * d * t * t; p.color = b.c; p.alpha = (255 * (1 - t * t)).toInt()
        k.save(); k.translate(px, py); k.rotate(b.turn * t); k.drawRoundRect(-b.s, -b.s * 0.55f, b.s, b.s * 0.55f, b.s * 0.4f, b.s * 0.4f, p); k.restore() } }
    companion object {
        fun from(v: View, root: ViewGroup, colors: IntArray, big: Boolean) {
            if (!ValueAnimator.areAnimatorsEnabled()) return
            val at = IntArray(2); val o = IntArray(2); v.getLocationInWindow(at); root.getLocationInWindow(o)
            val b = Burst(v.context, at[0] - o[0] + v.width / 2f, at[1] - o[1] + v.height / 2f, colors, if (big) 90 else 22).apply { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
            root.addView(b, ViewGroup.LayoutParams(-1, -1))
            ValueAnimator.ofFloat(0f, 1f).apply { duration = if (big) 1500 else 750; interpolator = DecelerateInterpolator(1.2f); addUpdateListener { b.t = it.animatedValue as Float; b.invalidate() }
                addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { root.post { root.removeView(b) } } }); start() }
        }
    }
}
