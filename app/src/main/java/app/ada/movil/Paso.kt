package app.ada.movil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Picture
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import app.ada.movil.core.Tint
import kotlin.math.max
import kotlin.math.min

/** Cómo quedó una pantalla al irse: un dibujo, sin nada que tocar. */
internal open class Ghost(c: Context, v: View) : View(c) {
    protected val p = Picture().apply { v.draw(beginRecording(max(1, v.width), max(1, v.height))); endRecording() }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(k: Canvas) { k.drawPicture(p) }
}

/**
 * La pantalla «Todo a mano» sale del botón del logo y vuelve a él: un rectángulo de bordes redondeados que crece desde el botón y se va poniendo negro.
 * Recién cuando tapó todo aparece el contenido. Al salir, primero el contenido se va para arriba y después el rectángulo se contrae igual que se expandió.
 * [open]: si crece. [from]: por dónde arranca, de 0 a 1, para poder darse vuelta a mitad de camino.
 */
internal class Iris(c: Context, v: View, val open: Boolean, private val from: Float, private val back: Int, private val disc: Int, private val line: Int, private val mark: Int) : Ghost(c, v) {
    var cx = 0f; var cy = 0f; var small = 0f; private val f = RectF(); private val q = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private val grow = PathInterpolator(0.45f, 0f, 0.15f, 1f)
    /** Lo que tarda el contenido en irse, y el rectángulo en cambiar de tamaño. */
    val leave = if (open || from < 1f) 0L else 190L; val size = (380 * (if (open) 1 - from else from)).toLong().coerceAtLeast(1)
    /** Cuánto del rectángulo está abierto, y cuánto se fue el contenido. */
    var wide = from; private set
    private var gone = if (open || from < 1f) 1f else 0f
    /** Lo pone como está a los [ms] de arrancar. */
    fun set(ms: Float) { if (leave > 0) gone = (ms / leave).coerceIn(0f, 1f); val g = grow.getInterpolation(((ms - leave) / size).coerceIn(0f, 1f)); wide = if (open) from + (1 - from) * g else from * (1 - g); invalidate() }
    /** El centro y el tamaño del botón [v] adentro de [page]. */
    fun aim(v: View, page: View) { val s = IntArray(2); v.getLocationInWindow(s); cx = s[0] + v.width / 2f; cy = s[1] + v.height / 2f; page.getLocationInWindow(s); cx -= s[0]; cy -= s[1]; small = v.width / 2f }
    override fun onDraw(k: Canvas) {
        val w = wide; if (open) { if (w >= 1f) return; k.drawColor(back); k.drawPicture(p) }
        // De ancho crece un poco antes que de alto.
        val side = 1 - (1 - w) * (1 - w)
        fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
        f.set(mix(cx - small, 0f, side), mix(cy - small, 0f, w), mix(cx + small, width.toFloat(), side), mix(cy + small, height.toFloat(), w)); val r = small * (1 - w * w * w * w)
        q.style = Paint.Style.FILL; q.color = Tint.mix(disc or (0xFF shl 24), back, min(1f, w * 1.8f)); k.drawRoundRect(f, r, r, q)
        if (w < 1f) { q.style = Paint.Style.STROKE; q.strokeWidth = d; q.color = Tint.alpha(line, (255 * (1 - w)).toInt()); f.inset(d / 2, d / 2); k.drawRoundRect(f, r, r, q) }
        if (!open && gone < 1f) { val e = gone * gone; k.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (255 * (1 - gone)).toInt()); k.translate(0f, -90 * d * e); k.drawPicture(p); k.restore() }
        // El logo se va para arriba al abrir y baja a su lugar al cerrar.
        val seen = (1 - w / 0.35f).coerceIn(0f, 1f); if (seen > 0) context.getDrawable(R.drawable.ic_ada)!!.mutate().run { val g = small * LOGO; val top = cy - (1 - seen) * (small + 26 * d); setTint(mark); alpha = (255 * seen).toInt(); setBounds((cx - g).toInt(), (top - g).toInt(), (cx + g).toInt(), (top + g).toInt()); draw(k) }
    }
    private companion object { /** Lo que ocupa el logo adentro del botón: 44 de 68. */ const val LOGO = 44f / 68 }
}

/**
 * El paso de una sección a otra. La página de antes se desliza para el costado del botón que se tocó,
 * y todo lo de la nueva entra escalonado de abajo hacia arriba, nunca de costado: eso es solo del menú lateral. La barra de abajo y las solapas no se mueven: solo su marca.
 */
internal object Turn {
    /** Se queda quieto. */ const val STILL = "quieto"
    /** Las solapas: quietas si las dos pantallas las tienen. */ const val TABS = "solapas"
    /** El título: entra primero. */ const val HEAD = "titulo"
    /** Su fondo no se mueve, lo de adentro sí. */ const val DOCK = "muelle"
    /** Sube todo junto, sin mirar adentro. */ const val WHOLE = "junto"
    /** El botón del logo, de donde sale «Todo a mano». */ const val ORB = "logo"
    // Si se toca otro botón antes de que termine, lo que sigue va más rápido: no hay que esperar.
    private var quick = false
    private val SLIDE get() = if (quick) 200L else 300L; private val FROM get() = if (quick) 40L else 200L; private val RISE get() = if (quick) 170L else 240L
    /** Cuándo empieza a subir lo nuevo, y cuánto tarda cada bloque. */ private val LATE get() = if (quick) 20L else 90L; private val CLIMB get() = if (quick) 220L else 340L
    /** Cada pieza sale un poco después que la anterior, y no todas con el mismo paso. */
    private val ODD = floatArrayOf(0f, 0.7f, 0.25f, 1f, 0.45f, 0.1f, 0.85f)
    private fun wait(i: Int): Long = ((min(i, 6) * 45 + ODD[i % ODD.size] * 32) * if (quick) 0.35f else 1f).toLong()
    private fun odd(i: Int) = ODD[(i * 3 + 1) % ODD.size]
    /** Lo próximo va rápido si todavía se estaba moviendo lo de antes. */
    fun pace() { quick = on || android.os.SystemClock.uptimeMillis() - cut < 500 }
    private var cut = 0L
    /** Un dedo tocó [page] en [x], [y] mientras se deslizaba: lo que estaba en camino llega ya, para que el toque caiga donde corresponde. La barra de abajo está quieta y no hace falta. */
    fun touched(page: View?, x: Float, y: Float) { if (!on) return
        val bar = if (iris != null) null else page?.let { find(it, STILL) }; if (bar != null) { val s = IntArray(2); bar.getLocationInWindow(s); if (y >= s[1] && y <= s[1] + bar.height && x >= s[0] && x <= s[0] + bar.width) return }
        cut = android.os.SystemClock.uptimeMillis(); finish() }

    private val order = listOf("chat", "dia", "habitos", "numeros", "tareas", "equipos")
    /** 1 si lo nuevo está a la derecha, -1 si está a la izquierda, 0 si no son secciones vecinas. */
    fun side(from: String, to: String): Int { val a = order.indexOf(from); val b = order.indexOf(to); if (from == "todo" || to == "todo") return (if (from == "todo") b else -a).coerceIn(-1, 1).let { if (a < 0 && from != "todo" || b < 0 && to != "todo") 0 else it }; return if (a < 0 || b < 0) 0 else b.compareTo(a) }

    private var ready = 0L
    /** Cuánto falta para que se vea lo de adentro: los números y los gráficos esperan eso para arrancar. */
    val rest get() = max(0L, ready - android.os.SystemClock.uptimeMillis())
    /** Cambia solo un pedazo: lo de arriba ya se ve y no espera. */
    var partial = false; private set
    fun hold() { ready = android.os.SystemClock.uptimeMillis() + FROM }

    private var run: ValueAnimator? = null; private var tidy: (() -> Unit)? = null; private var until = 0L; private var iris: Iris? = null
    /** Hace [f] en la pantalla de [v] cuando ya nada se mueve: rearmarla antes le corta la animación. */
    fun after(v: View, f: () -> Unit) { v.post(object : Runnable { override fun run() { if (!v.isAttachedToWindow) return; if (on) v.postDelayed(this, max(16L, until - android.os.SystemClock.uptimeMillis())) else f() } }) }
    /** Cuánto quedó abierto el rectángulo si todavía se estaba moviendo, o null. */
    val half get() = iris?.wide
    val on get() = tidy != null
    /** Deja todo en su lugar, ya. */
    fun finish() { run?.removeAllListeners(); run?.removeAllUpdateListeners(); run?.cancel(); run = null; iris = null; tidy?.let { tidy = null; it() } }

    private class Part(val v: View, var late: Long, /** Cuánto más que las otras recorre, de 0 a 1. */ var far: Float = 0f) { val x = v.translationX; val y = v.translationY; val a = v.alpha; val s = v.scaleX
        fun grow(k: Float) { val z = s * (0.86f + 0.14f * k); v.scaleX = z; v.scaleY = z }
        fun back() { v.translationX = x; v.translationY = y; v.alpha = a; v.scaleX = s; v.scaleY = s } }

    fun find(v: View, tag: String): View? = if (v.tag == tag) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), tag) } else null

    /** Abre o cierra el rectángulo [c] sobre [page]. */
    fun orb(page: ViewGroup, c: Iris, gone: () -> Unit) {
        finish(); iris = c; val orb = if (c.open) null else find(page, ORB); orb?.visibility = View.INVISIBLE; val spot = IntArray(2)
        var watch: ViewTreeObserver.OnPreDrawListener? = null; val tree = page.viewTreeObserver
        fun unwatch() { watch?.let { (if (tree.isAlive) tree else page.viewTreeObserver).removeOnPreDrawListener(it) }; watch = null }
        tidy = { unwatch(); gone(); orb?.visibility = View.VISIBLE }
        val all = c.leave + c.size + if (c.open) 440 else 0; until = android.os.SystemClock.uptimeMillis() + all + 60; if (c.open) ready = android.os.SystemClock.uptimeMillis() + c.size
        watch = ViewTreeObserver.OnPreDrawListener { unwatch(); if (orb != null && orb.width > 0) c.aim(orb, page)
            val tall = page.height.coerceAtLeast(1); val lift = 90 * page.resources.displayMetrics.density; val inside = ArrayList<Part>()
            // Al abrir, cada pieza sube cuando ya está todo negro.
            fun sort(v: View) { if (v.visibility != View.VISIBLE) return; if (v.tag != STILL && v is ViewGroup && (v.background == null || v.tag == DOCK)) for (i in 0 until v.childCount) sort(v.getChildAt(i)) else { v.getLocationInWindow(spot); if (spot[1] < tall) inside += Part(v, c.size + 170L * spot[1].coerceAtLeast(0) / tall + (ODD[inside.size % ODD.size] * 70).toLong(), odd(inside.size)) } }
            if (c.open) for (i in 0 until page.childCount) sort(page.getChildAt(i))
            val rise = PathInterpolator(0.1f, 0.8f, 0.2f, 1f)
            fun set(t: Float) { c.set(t); for (p in inside) { val r = rise.getInterpolation(((t - p.late) / 300).coerceIn(0f, 1f)); p.v.alpha = p.a * r; p.v.translationY = p.y + lift * (1 + p.far) * (1 - r); p.grow(r) } }
            tidy = { gone(); orb?.visibility = View.VISIBLE; inside.forEach(Part::back) }
            set(0f); run = ValueAnimator.ofFloat(0f, all.toFloat()).apply { duration = all; interpolator = android.view.animation.LinearInterpolator(); addUpdateListener { set(it.animatedValue as Float) }
                addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = finish() }); start() }
            true }.also(tree::addOnPreDrawListener)
    }

    /** Sube lo de [page] mientras [ghost] sale para el lado contrario a [side]. [tabs] es la altura en que estaban las solapas, o -1. [gone] saca el dibujo. */
    fun go(page: ViewGroup, ghost: View?, side: Int, tabs: Int, gone: () -> Unit) {
        finish(); var watch: ViewTreeObserver.OnPreDrawListener? = null
        val tree = page.viewTreeObserver; fun unwatch() { watch?.let { (if (tree.isAlive) tree else page.viewTreeObserver).removeOnPreDrawListener(it) }; watch = null }
        tidy = { unwatch(); gone() }
        // Recién con todo acomodado se sabe qué hay y dónde.
        watch = ViewTreeObserver.OnPreDrawListener { unwatch(); if (page.width > 0) start(page, ghost, side, tabs, gone) else finish(); true }.also(tree::addOnPreDrawListener)
    }

    /** Una pantalla que no está al lado: sube, sin nada que salga. */
    fun enter(page: ViewGroup) = go(page, null, 1, -1) {}

    private fun start(page: ViewGroup, ghost: View?, side: Int, tabs: Int, gone: () -> Unit) {
        val wide = page.width; val tall = page.rootView.height.coerceAtLeast(1); val lift = 34 * page.resources.displayMetrics.density; val climb = 96 * page.resources.displayMetrics.density; val spot = IntArray(2)
        fun y(v: View): Int { v.getLocationInWindow(spot); return spot[1] }
        val frames = ArrayList<Part>(); val inside = ArrayList<Part>(); var bar: Part? = null; var jump = 0f
        class Box(val part: Part, val at: Int, val left: Int, val own: ArrayList<Part> = ArrayList()); val boxes = ArrayList<Box>()
        fun shown(v: View) = v.visibility == View.VISIBLE && y(v).let { it < tall && it + v.height > 0 }
        fun box(v: View): Box? = if (!shown(v)) null else Box(Part(v, 0), spot[1], spot[0]).also { boxes += it }
        fun sort(v: View) { if (v.visibility != View.VISIBLE) return
            when { v.tag == STILL -> {}
                v.tag == TABS && tabs >= 0 -> { bar = Part(v, 0); jump = (tabs - y(v)).toFloat() }
                v.tag == TABS || v.tag == HEAD -> frames += Part(v, LATE)
                v.tag == WHOLE -> box(v)
                v is ViewGroup && v.background != null && v.tag != DOCK -> box(v)?.let { b -> for (i in 0 until v.childCount) v.getChildAt(i).let { c -> if (shown(c)) b.own += Part(c, 0) } }
                v is ViewGroup -> for (i in 0 until v.childCount) sort(v.getChildAt(i))
                else -> box(v) } }
        for (i in 0 until page.childCount) sort(page.getChildAt(i))
        // De arriba hacia abajo y de izquierda a derecha, cada bloque con su demora y su recorrido; lo de adentro llega después que su bloque.
        boxes.sortWith(compareBy({ it.at }, { it.left })); var last = 0L; var line = -1; var high = Int.MIN_VALUE
        // Mientras viajan, los contenedores no les recortan los bordes.
        val open = LinkedHashMap<ViewGroup, Pair<Boolean, Boolean>>(); fun loose(v: View) { var p = v.parent; while (p is ViewGroup && p !== page && p !is android.widget.ScrollView && p !in open) { open[p] = p.clipChildren to p.clipToPadding; p.clipChildren = false; p.clipToPadding = false; p = p.parent } }
        // Los que están en la misma fila recorren lo mismo, así no se cruzan.
        boxes.forEachIndexed { i, b -> if (b.at != high) { high = b.at; line++ }; loose(b.part.v); b.own.firstOrNull()?.let { loose(it.v) }; b.part.late = LATE + wait(i); b.part.far = odd(line); frames += b.part; b.own.forEachIndexed { k, p -> p.late = b.part.late + (if (quick) 20 else 60) + min(k, 4) * (if (quick) 6 else 18); p.far = odd(i + k); inside += p; last = max(last, p.late + RISE) }; last = max(last, b.part.late + CLIMB) }
        val slide = PathInterpolator(0.2f, 0.85f, 0.2f, 1f); val rise = PathInterpolator(0.1f, 0.8f, 0.2f, 1f)
        fun set(t: Float) { val s = slide.getInterpolation((t / SLIDE).coerceIn(0f, 1f)); ghost?.translationX = -side * wide * s
            for (p in frames) { val k = slide.getInterpolation(((t - p.late) / CLIMB).coerceIn(0f, 1f)); p.v.translationY = p.y + climb * (1 + 0.5f * p.far) * (1 - k); p.v.alpha = p.a * min(1f, k * 1.4f); p.grow(k) }
            bar?.run { v.translationY = y + jump * (1 - s) }
            for (p in inside) { val r = rise.getInterpolation(((t - p.late) / RISE).coerceIn(0f, 1f)); p.v.alpha = p.a * r; p.v.translationY = p.y + lift * (1 + p.far) * (1 - r) } }
        tidy = { gone(); frames.forEach(Part::back); bar?.run { v.translationY = y }; inside.forEach(Part::back); open.forEach { (g, c) -> g.clipChildren = c.first; g.clipToPadding = c.second } }
        hold(); set(0f); val all = maxOf(SLIDE, last, LATE + CLIMB).toFloat(); until = android.os.SystemClock.uptimeMillis() + all.toLong() + 20
        run = ValueAnimator.ofFloat(0f, all).apply { duration = all.toLong(); interpolator = android.view.animation.LinearInterpolator(); addUpdateListener { set(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = finish() }); start() }
    }

    /** Lo mismo para un pedazo de la pantalla: arma lo nuevo con [fill] y lo cambia por lo de antes. */
    fun swap(box: ViewGroup, side: Int, fill: () -> Unit) {
        if (side == 0 || !ValueAnimator.areAnimatorsEnabled() || box.width == 0 || !box.isShown) { fill(); return }
        pace(); finish(); val g = Ghost(box.context, box).apply { layout(0, 0, box.width, box.height) }; hold(); partial = true; try { fill() } finally { partial = false }; box.overlay.add(g); go(box, g, side, -1) { box.overlay.remove(g) }
    }
}
