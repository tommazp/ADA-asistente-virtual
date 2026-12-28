package app.ada.movil.core

import kotlin.math.*

/**
 * Le saca al micrófono la voz de la propia ADA. Recibe lo que entró por el micrófono y lo que ella estaba
 * reproduciendo en ese momento, aprende cómo suena una cosa dentro de la otra (retardo, parlante, pieza) y la resta.
 * Lo que queda es la persona. Es un filtro adaptativo por tramos en frecuencia con paso de Kalman, que no se
 * desajusta cuando hablan los dos a la vez, y después un supresor para lo que el parlante distorsiona.
 *
 * Todo a 16 kHz. No guarda audio más allá de un segundo largo.
 */
class Echo(/** Retardo aprendido otras veces, en muestras; -1 si no hay. */ start: Int = -1, private val learned: (Int) -> Unit = {}) {
    /** [audio]: el micrófono sin su voz. [person]: hay alguien hablando que no es ella. */
    class Out(val audio: FloatArray, val person: Boolean, /** Ya aprendió a separar su voz: lo que queda es de fiar. */ val sure: Boolean)

    /** Cuántas veces se oyó a sí misma y lo descartó, para el diagnóstico. */
    @Volatile var dropped = 0L; private set
    /** Cuántos decibeles de su propia voz está sacando. */
    @Volatile var removed = 0f; private set
    @Volatile var delay = start; private set

    private val small = Fft(2 * N); private val big = Fft(LONG)
    // Lo último reproducido y lo último oído, para medir el retardo.
    private val far = FloatArray(LONG + MAX_DELAY + N); private val mic = FloatArray(LONG)
    private val cross = FloatArray(LONG); private val crossI = FloatArray(LONG)
    private var sinceDelay = 0; private var candidate = -1; private var votes = 0
    // El filtro: P tramos de N muestras.
    private val xr = Array(P) { FloatArray(N + 1) }; private val xi = Array(P) { FloatArray(N + 1) }; private var head = 0
    private val hr = Array(P) { FloatArray(N + 1) }; private val hi = Array(P) { FloatArray(N + 1) }
    private val pp = Array(P) { FloatArray(N + 1) { P0 } }
    private val noise = FloatArray(N + 1)
    // El supresor.
    private val win = FloatArray(2 * N) { sin(PI * (it + 0.5) / (2 * N)).toFloat() }
    private val lastE = FloatArray(N); private val lastY = FloatArray(N); private val tail = FloatArray(N)
    private val ee = FloatArray(N + 1); private val yy = FloatArray(N + 1); private val leak = FloatArray(BANDS) { 3f }
    private val floor = FloatArray(BANDS) { 1e-3f }
    private val seen = FloatArray(BANDS)
    /** Cuánto sobra, en decibeles, por encima de lo que su voz explica. */
    var score = 0f; private set
    private var learnedHops = 0; private var going = 0
    // Cuánto hace que habla sin oírse volver. Si antes se oía, hace falta más para creer que se pusieron auriculares.
    private var lone = 0; private var heard = false
    /** Hace cuánto se la reconoció volviendo por el micrófono. Mientras se la oiga volver, no hay auriculares por más que no se la pueda restar. */
    private var back = ALONE
    private val alone get() = back >= ALONE && lone > if (heard) ALONE * 4 else ALONE
    private var talking = 0; private var hold = 0; private var active = 0; private var trained = 0
    private var slowM = 0f; private var slowE = 0f
    private var loudFar = 0f; private var usual = Float.NaN
    private val re = FloatArray(2 * N); private val im = FloatArray(2 * N)

    /** ¿Ya sabe separar su voz? Mientras no, solo cree que hay alguien si se oye mucho más fuerte que ella. */
    val sure get() = delay >= 0 && trained > SURE && removed > 2f

    fun feed(m: FloatArray, played: FloatArray?): Out {
        val out = FloatArray(m.size); var person = false; var i = 0
        while (i + N <= m.size) { if (hop(m, played, i, out)) person = true; i += N }
        // Si después de un rato no se la oye volver (auriculares), lo que supera lo de siempre es la persona.
        val firm = active == 0 || sure || alone
        // Mientras aprende no toca nada: ahí la defensa es comparar lo oído con lo que ella está diciendo.
        return if (firm) Out(out, person, true) else Out(m, true, false)
    }

    private fun hop(m: FloatArray, played: FloatArray?, at: Int, out: FloatArray): Boolean {
        far.copyInto(far, 0, N); mic.copyInto(mic, 0, N)
        var s = 0f; for (k in 0 until N) { val v = played?.get(at + k) ?: 0f; far[far.size - N + k] = v; s += v * v; mic[LONG - N + k] = m[at + k] }
        val p = s / N; loudFar = max(p, loudFar * 0.93f)
        // Su voz todavía puede estar rebotando un rato después de callarse.
        if (p > SILENT) active = TAIL + max(delay, 0) / N else if (active > 0) active--
        if (active == 0) { m.copyInto(out, at, at, at + N); m.copyInto(lastE, 0, at, at + N); lastY.fill(0f); tail.fill(0f); hold = 0; talking = 0; return true }
        if (p > SILENT) { if (++sinceDelay >= EVERY) { sinceDelay = 0; align() } }
        val d = max(delay, 0)
        // Transformada de lo reproducido, corrida por el retardo.
        val from = far.size - d - 2 * N
        for (k in 0 until 2 * N) { re[k] = far[from + k]; im[k] = 0f }
        small.run(re, im); head = (head + P - 1) % P
        for (k in 0..N) { xr[head][k] = re[k]; xi[head][k] = im[k] }
        // Cómo tendría que sonar su voz en el micrófono.
        val yr = FloatArray(N + 1); val yi = FloatArray(N + 1)
        for (q in 0 until P) { val a = xr[(head + q) % P]; val b = xi[(head + q) % P]; val c = hr[q]; val e = hi[q]; for (k in 0..N) { yr[k] += c[k] * a[k] - e[k] * b[k]; yi[k] += c[k] * b[k] + e[k] * a[k] } }
        back(yr, yi)
        val y = FloatArray(N) { re[N + it] }; val e = FloatArray(N) { m[at + it] - y[it] }
        var me = 0f; var ey = 0f; for (k in 0 until N) { me += m[at + k] * m[at + k]; ey += e[k] * e[k] }
        // Si restar empeora mucho, el filtro está mal: vale más lo que entró.
        slowM = 0.97f * slowM + 0.03f * me; slowE = 0.97f * slowE + 0.03f * ey
        val worse = ey > me * 1.5f; if (sure && slowE > slowM * 2.5f || trained > SURE && removed < -3f && slowE > slowM * 2.5f + SILENT * N) { if (removed < 0) removed = 0f; forget() }
        adapt(e, p)
        val near = suppress(if (worse) FloatArray(N) { m[at + it] } else e, y, out, at, p, hold > 0)
        val known = sure; val outside = if (known) near else level(me / N)
        // Con auriculares no hay nada que sacar: vale lo que entró, sin tocar.
        if (!known && alone) for (k in 0 until N) out[at + k] = m[at + k]
        // Hace falta que dure un poquito: un golpe o un resto suelto no son una persona.
        talking = if (outside) min(talking + 1, FIRM + 7) else max(talking - 1, 0)
        if (talking >= FIRM) hold = KEEP else if (hold > 0) hold--
        if (hold == 0) dropped += N
        if (!near && !outside && loudFar > SILENT * 10 && delay >= 0) removed += 0.02f * (10 * log10(me / max(ey, 1e-9f)) - removed)
        return hold > 0
    }

    /** Antes de aprender: ¿se oye mucho más de lo que su voz viene sonando? */
    private fun level(m: Float): Boolean {
        if (loudFar < SILENT * 10) return false
        val r = 10 * log10(max(m, 1e-9f) / loudFar)
        val u = usual; if (u.isNaN()) { usual = r; return false }
        if (going < 90) { usual = u + (r - u) * 0.1f; return false }
        usual = u + (r - u) * if (r > u + 9) 0.001f else if (r > u) 0.05f else 0.01f
        return r > u + 9
    }

    private fun adapt(e: FloatArray, far: Float) {
        if (far > SILENT) { going++; lone++; back++ }; if (sure) { lone = 0; heard = true }
        if (delay < 0) return
        for (k in 0 until N) { re[k] = 0f; re[N + k] = e[k] }; im.fill(0f); small.run(re, im)
        val er = re.copyOf(N + 1); val ei = im.copyOf(N + 1)
        if (far > SILENT) trained++
        for (k in 0..N) noise[k] = 0.9f * noise[k] + 0.1f * (er[k] * er[k] + ei[k] * ei[k])
        val r = FloatArray(N + 1) { NOISE * noise[it] + 1e-6f }
        for (q in 0 until P) { val a = xr[(head + q) % P]; val b = xi[(head + q) % P]; val c = pp[q]; for (k in 0..N) r[k] += c[k] * (a[k] * a[k] + b[k] * b[k]) }
        for (q in 0 until P) {
            val a = xr[(head + q) % P]; val b = xi[(head + q) % P]; val c = pp[q]; val u = hr[q]; val v = hi[q]
            val gr = FloatArray(N + 1); val gi = FloatArray(N + 1)
            for (k in 0..N) {
                val mu = c[k] / r[k]; val x2 = a[k] * a[k] + b[k] * b[k]
                gr[k] = mu * (a[k] * er[k] + b[k] * ei[k]); gi[k] = mu * (a[k] * ei[k] - b[k] * er[k])
                c[k] = A2 * (1 - 0.5f * mu * x2) * c[k] + (1 - A2) * (u[k] * u[k] + v[k] * v[k]) + 1e-9f
            }
            // El tramo solo puede durar N muestras: lo que se pasa se descarta.
            back(gr, gi); for (k in N until 2 * N) { re[k] = 0f }; im.fill(0f); small.run(re, im)
            for (k in 0..N) { u[k] += re[k]; v[k] += im[k] }
        }
    }

    /** Baja, frecuencia por frecuencia, lo que todavía se parece a su voz. Devuelve si queda alguien más. */
    private fun suppress(e: FloatArray, y: FloatArray, out: FloatArray, at: Int, p: Float, people: Boolean): Boolean {
        val yr = FloatArray(2 * N); val yi = FloatArray(2 * N)
        for (k in 0 until N) { re[k] = lastE[k] * win[k]; re[N + k] = e[k] * win[N + k]; yr[k] = lastY[k] * win[k]; yr[N + k] = y[k] * win[N + k] }
        im.fill(0f); e.copyInto(lastE); y.copyInto(lastY); small.run(re, im); small.run(yr, yi)
        for (k in 0..N) { ee[k] = 0.5f * ee[k] + 0.5f * (re[k] * re[k] + im[k] * im[k]); val v = yr[k] * yr[k] + yi[k] * yi[k]; yy[k] = max(v, 0.8f * yy[k]) }
        val rate = if (people || score > PERSON / 2 && learnedHops > 90) SLOW else max(FAST, 3f / (1 + learnedHops / 15f)); if (p > SILENT) learnedHops++
        var mean = 0f; val ys = FloatArray(BANDS); val es = FloatArray(BANDS)
        for (b in 0 until BANDS) { val w = EDGES[b + 1] - EDGES[b]; for (k in EDGES[b] until EDGES[b + 1]) { es[b] += ee[k]; ys[b] += yy[k] }; es[b] /= w; ys[b] /= w; mean += ys[b] / BANDS }
        var sum = 0f; val gain = FloatArray(BANDS)
        for (b in 0 until BANDS) {
            floor[b] = if (es[b] < floor[b]) 0.7f * floor[b] + 0.3f * es[b] else floor[b] * 1.002f
            // Un parlante chico desparrama su distorsión por todas las frecuencias: por eso cuenta también el promedio.
            val echo = ys[b] + SPREAD * mean + 1e-9f; val x = db(es[b] / echo)
            // Cuánto queda, casi siempre, de lo que el filtro no llegó a sacar.
            if (mean > 1e-5f) leak[b] = (leak[b] + if (x > leak[b]) rate * QUANT else -rate * (1 - QUANT)).coerceIn(-45f, 12f)
            val left = echo * pow(leak[b]); seen[b] = 0.6f * seen[b] + 0.4f * db(es[b] / (left + 3 * floor[b])).coerceIn(-10f, 25f)
            if (b in 1..9) sum += max(0f, seen[b])
            gain[b] = (1 - left / max(es[b], 1e-9f)).coerceIn(0.05f, 1f)
        }
        score = SMOOTH * score + (1 - SMOOTH) * sum / 9
        for (b in 0 until BANDS) for (k in EDGES[b] until EDGES[b + 1]) { re[k] *= gain[b]; im[k] *= gain[b]; if (k in 1 until N) { re[2 * N - k] = re[k]; im[2 * N - k] = -im[k] } }
        for (k in im.indices) im[k] = -im[k]; small.run(re, im)
        for (k in 0 until N) { out[at + k] = tail[k] + re[k] / (2 * N) * win[k]; tail[k] = re[N + k] / (2 * N) * win[N + k] }
        return score > PERSON
    }

    /** Busca cuánto tarda su voz en volver por el micrófono, comparando el último segundo de los dos lados. */
    private fun align() {
        val ar = FloatArray(LONG); val ai = FloatArray(LONG); val br = FloatArray(LONG); val bi = FloatArray(LONG)
        val half = LONG / 2
        // La mitad vacía evita que el final se mezcle con el principio.
        for (k in 0 until half) ar[k + 0] = mic[half + k]
        for (k in 0 until LONG) br[k] = far[far.size - LONG + k]
        big.run(ar, ai); big.run(br, bi)
        for (k in 0 until LONG) {
            val r = ar[k] * br[k] + ai[k] * bi[k]; val i = ai[k] * br[k] - ar[k] * bi[k]; val f = min(k, LONG - k)
            // Solo donde hay voz y el parlante del teléfono llega.
            val w = if (f < LONG * 300 / 16000 || f > LONG * 5000 / 16000) 0f else 1f / (sqrt(r * r + i * i) + 1e-9f)
            cross[k] = 0.6f * cross[k] + 0.4f * r * w; crossI[k] = 0.6f * crossI[k] + 0.4f * i * w
        }
        val cr = cross.copyOf(); val ci = FloatArray(LONG) { -crossI[it] }; big.run(cr, ci)
        // mic[half + n] ~ far[n + half - d]: el pico cae en half - d, contado al revés.
        var best = 0; var top = 0f; var sum = 0f
        for (d in 0 until MAX_DELAY) { val v = abs(cr[(LONG - half + d) % LONG]); sum += v; if (v > top) { top = v; best = d } }
        if (top < 9 * sum / MAX_DELAY) { votes = 0; return }
        if (abs(best - candidate) < 48) votes++ else { candidate = best; votes = 1 }
        if (votes >= 2) back = 0
        val moved = delay >= 0 && (best < delay + 16 || best > delay + P * N / 2)
        // Mientras habla la persona el parecido engaña: para cambiar lo aprendido hace falta verlo varias veces.
        if (votes < (if (moved && trained > SURE) 8 else 2)) return
        val want = max(0, best - EARLY)
        if (delay < 0 || moved) { if (delay >= 0 || trained > 0) forget(); delay = want; learned(want) }
    }

    /** Cambió la manera de escuchar: hay que aprender de nuevo. */
    fun restart() { forget(); removed = 0f; lone = 0; heard = false; back = ALONE; usual = Float.NaN; going = 0 }
    private fun forget() { for (q in 0 until P) { hr[q].fill(0f); hi[q].fill(0f); pp[q].fill(P0) }; trained = 0; leak.fill(3f); learnedHops = 0; slowE = 0f }

    /** De medio espectro a las 2N muestras, que quedan en [re]. */
    private fun back(r: FloatArray, i: FloatArray) {
        for (k in 0..N) { re[k] = r[k]; im[k] = -i[k]; if (k in 1 until N) { re[2 * N - k] = r[k]; im[2 * N - k] = i[k] } }
        small.run(re, im); for (k in re.indices) re[k] /= 2f * N
    }

    /** Transformada rápida de Fourier, en el lugar. */
    class Fft(private val n: Int) {
        private val c = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }; private val s = FloatArray(n / 2) { -sin(2 * PI * it / n).toFloat() }
        private val rev = IntArray(n).also { r -> val bits = 31 - Integer.numberOfLeadingZeros(n); for (i in 0 until n) r[i] = Integer.reverse(i) ushr (32 - bits) }
        fun run(re: FloatArray, im: FloatArray) {
            for (i in 0 until n) { val j = rev[i]; if (j > i) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
            var len = 2
            while (len <= n) {
                val h = len / 2; val st = n / len; var i = 0
                while (i < n) {
                    var k = 0
                    for (j in i until i + h) { val a = c[k]; val b = s[k]; val x = re[j + h] * a - im[j + h] * b; val y = re[j + h] * b + im[j + h] * a; re[j + h] = re[j] - x; im[j + h] = im[j] - y; re[j] += x; im[j] += y; k += st }
                    i += len
                }
                len *= 2
            }
        }
    }

    companion object {
        private const val N = 256; private const val P = 14
        private const val LONG = 32768
        /** Hasta 700 ms: alcanza para el parlante y para la mayoría de los Bluetooth. */
        const val MAX_DELAY = 11200
        private const val EARLY = 160
        private const val EVERY = 16
        private const val SILENT = 1e-6f
        private const val TAIL = 20
        private const val SURE = 120
        private const val ALONE = 180
        private const val FIRM = 8
        private const val KEEP = 25
        private const val P0 = 1f
        /** Qué tan fijo se supone el camino del parlante al micrófono, y cuánto del resto se toma por ruido. */
        private const val A2 = 0.9995f; private const val NOISE = 0.5f
        /** Del supresor: cuánto desparrama la distorsión, con qué exigencia aprende lo que sobra y cuánto tiene que sobrar para que sea alguien. */
        private const val SPREAD = 0.05f; private const val QUANT = 0.75f; private const val SMOOTH = 0.7f; private const val PERSON = 3f
        private const val FAST = 0.15f; private const val SLOW = 0.01f
        private fun db(x: Float) = 10 * log10(max(x, 1e-12f)); private fun pow(d: Float) = 10f.pow(d / 10)
        private const val BANDS = 12
        /** De 190 a 6500 Hz, más anchas hacia arriba. */
        private val EDGES = intArrayOf(0, 8, 12, 17, 23, 30, 39, 50, 64, 84, 112, 160, N + 1)
    }
}
