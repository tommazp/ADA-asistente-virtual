package app.ada.movil.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * El camino de la barrita: da toda la vuelta a la pantalla pegado al borde, dobla en las esquinas redondeadas y rodea la cámara.
 * Va para la derecha de las agujas del reloj, desde la esquina de abajo a la izquierda. [round]: el radio de cada esquina, de arriba a la izquierda en adelante.
 * [holes]: lo que hay que rodear de cada lado, medido desde la izquierda o desde arriba.
 */
class Rail(private val l: Float, private val t: Float, private val r: Float, private val b: Float, round: FloatArray, holes: List<Hole>, private val soft: Float) {
    /** Algo pegado al borde [side], de [from] a [to], que entra [deep]. */
    class Hole(val side: Int, val from: Float, val to: Float, val deep: Float)

    private val xs = ArrayList<Float>(); private val ys = ArrayList<Float>(); private val tags = ArrayList<Int>(); private val far = ArrayList<Float>()
    val length: Float
    /** De qué punto a qué punto va cada rodeo. */ private val round = ArrayList<IntArray>()

    init {
        val most = min(r - l, b - t) / 2; val q = FloatArray(4) { round[it].coerceIn(0f, most) }
        side(Dock.LEFT, l, b - q[3], 0f, -1f, 1f, 0f, b - t - q[3] - q[0], holes) { b - q[3] - it.to to b - q[3] - it.from }
        turn(l + q[0], t + q[0], q[0], 180, Dock.LEFT or Dock.TOP)
        side(Dock.TOP, l + q[0], t, 1f, 0f, 0f, 1f, r - l - q[0] - q[1], holes) { it.from - l - q[0] to it.to - l - q[0] }
        turn(r - q[1], t + q[1], q[1], 270, Dock.RIGHT or Dock.TOP)
        side(Dock.RIGHT, r, t + q[1], 0f, 1f, -1f, 0f, b - t - q[1] - q[2], holes) { it.from - t - q[1] to it.to - t - q[1] }
        turn(r - q[2], b - q[2], q[2], 0, Dock.RIGHT or Dock.BOTTOM)
        side(Dock.BOTTOM, r - q[2], b, -1f, 0f, 0f, -1f, r - l - q[2] - q[3], holes) { r - q[2] - it.to to r - q[2] - it.from }
        turn(l + q[3], b - q[3], q[3], 90, Dock.LEFT or Dock.BOTTOM)
        put(xs[0], ys[0], tags[0]); length = far.last()
    }

    private fun put(x: Float, y: Float, tag: Int) { val n = xs.size; val d = if (n == 0) 0f else hypot(x - xs[n - 1], y - ys[n - 1]); if (n > 0 && d < 0.01f) return; far += if (n == 0) 0f else far[n - 1] + d; xs += x; ys += y; tags += tag }
    private fun turn(cx: Float, cy: Float, q: Float, from: Int, tag: Int) { for (i in 1..STEPS) { val a = (from + 90f * i / STEPS) * PI.toFloat() / 180; put(cx + q * cos(a), cy + q * sin(a), tag) } }
    /** Un lado, desde ([x], [y]) para ([ux], [uy]); ([vx], [vy]) es hacia adentro de la pantalla. */
    private fun side(tag: Int, x: Float, y: Float, ux: Float, uy: Float, vx: Float, vy: Float, size: Float, holes: List<Hole>, at: (Hole) -> Pair<Float, Float>) {
        fun p(u: Float, v: Float) = put(x + ux * u + vx * v, y + uy * u + vy * v, tag)
        fun arc(cu: Float, cv: Float, ru: Float, rv: Float, from: Int, sweep: Int) { for (i in 0..STEPS) { val a = (from + sweep * i / STEPS.toFloat()) * PI.toFloat() / 180; p(cu + ru * cos(a), cv + rv * sin(a)) } }
        p(0f, 0f)
        for ((h, u) in holes.filter { it.side == tag }.map { it to at(it) }.sortedBy { it.second.first }) { val d = h.deep; if (d < 1) continue; val f = min(soft, d / 2); val (u0, u1) = u
            // Si no entra entre las dos esquinas, sigue derecho.
            if (u0 - f < 0 || u1 + f > size) continue
            val w = min((u1 - u0) / 2, d - f)
            p(u0 - f, 0f); val first = xs.size - 1; arc(u0 - f, f, f, f, -90, 90); arc(u0 + w, d - w, w, w, 180, -90); arc(u1 - w, d - w, w, w, 90, -90); arc(u1 + f, f, f, f, 180, 90); round += intArrayOf(first, xs.size - 1) }
        p(size, 0f)
    }

    fun wrap(s: Float) = ((s % length) + length) % length
    /** Lo que falta para ir de [a] a [b] por el lado más corto, con signo. */
    fun way(a: Float, b: Float): Float { val d = wrap(b - a); return if (d > length / 2) d - length else d }
    private fun find(s: Float): Int { var lo = 0; var hi = far.size - 1; while (hi - lo > 1) { val m = (lo + hi) / 2; if (far[m] <= s) lo = m else hi = m }; return lo }
    private inline fun <T> at(s: Float, f: (Float, Float) -> T): T { val w = wrap(s); val i = find(w); val k = ((w - far[i]) / (far[i + 1] - far[i])).coerceIn(0f, 1f); return f(xs[i] + (xs[i + 1] - xs[i]) * k, ys[i] + (ys[i + 1] - ys[i]) * k) }
    fun x(s: Float) = at(s) { x, _ -> x }
    fun y(s: Float) = at(s) { _, y -> y }
    /** El mismo punto como si el borde no tuviera rodeos: lo que hay que guardar para volver a encontrarlo con [near]. */
    private fun bare(s: Float, l: List<Float>): Float { val w = wrap(s); val i = find(w); val h = round.firstOrNull { i >= it[0] && i < it[1] }; val a = h?.get(0) ?: i; val b = h?.get(1) ?: (i + 1); return l[a] + (l[b] - l[a]) * ((w - far[a]) / (far[b] - far[a])).coerceIn(0f, 1f) }
    fun flatX(s: Float) = bare(s, xs)
    fun flatY(s: Float) = bare(s, ys)
    /** De qué lado es ese punto: uno, o dos si es una esquina. */
    fun dock(s: Float) = tags[find(wrap(s)) + 1]
    /** El punto del camino más cerca. */
    fun near(x: Float, y: Float): Float { var best = Float.MAX_VALUE; var s = 0f; var i = 0
        // Un rodeo cuenta como si fuera derecho: así se pasa por debajo de la cámara sin saltar de un lado al otro.
        while (i < xs.size - 1) { val j = round.firstOrNull { it[0] == i }?.get(1) ?: (i + 1); val dx = xs[j] - xs[i]; val dy = ys[j] - ys[i]; val k = (((x - xs[i]) * dx + (y - ys[i]) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f); val d = hypot(xs[i] + dx * k - x, ys[i] + dy * k - y); if (d < best) { best = d; s = far[i] + (far[j] - far[i]) * k }; i = j }
        return s }

    /** [out] queda con los puntos (x, y) de un pedazo de largo [size] centrado en [s]. Con [bend] 1 sigue el camino; con 0 es una raya acostada en ([fx], [fy]), y en el medio, a medio doblar. */
    fun line(out: FloatArray, s: Float, size: Float, bend: Float, fx: Float, fy: Float) { val n = out.size / 2; val way = if (x(s + 1) < x(s - 1) - 0.01f) -1 else 1
        for (i in 0 until n) { val o = (i / (n - 1f) - 0.5f) * size; val qx = fx + o * way; if (bend <= 0) { out[2 * i] = qx; out[2 * i + 1] = fy; continue }
            at(s + o) { x, y -> out[2 * i] = qx + (x - qx) * bend; out[2 * i + 1] = fy + (y - fy) * bend } } }
    private companion object { const val STEPS = 14 }
}
