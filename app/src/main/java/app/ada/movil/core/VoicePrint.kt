package app.ada.movil.core

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reconoce "Che, ADA" comparando el sonido con las grabaciones de la persona
 * (MFCC + alineación temporal dinámica). No depende de que el transcriptor
 * escriba bien el nombre. Todo ocurre en el teléfono.
 */
class VoicePrint(takes: List<Take> = emptyList()) {
    /** Una grabación: de qué llamado es, qué se entendió esa vez y cómo suena. */
    class Take(val label: String, val heard: String, internal val sound: Array<FloatArray>)

    /** [end] es la muestra del audio donde termina la llamada; [speechEnd], donde termina la voz. */
    data class Match(val distance: Double, val end: Int, val speechEnd: Int = 0, /** Cuántas grabaciones del mismo llamado también se le parecen. */ val votes: Int = 0)

    // Cada grabación se guarda como energía por banda, para poder sumarle el ruido del momento.
    private val takes = takes.toMutableList()
    private val items get() = takes.map { it.sound }
    val size get() = takes.size
    /** Cada llamado con cuántas grabaciones tiene; vacío, las de antes de ponerles nombre. */
    val calls: Map<String, Int> get() = takes.groupingBy { it.label }.eachCount()
    /** Lo escrito a mano vale tal cual, además de lo que se oyó cada vez. */
    val phrases get() = Calls.phrases(takes.flatMap { listOf(it.label to it.heard, it.label to it.label) })
    val misheard get() = Calls.mishearings(takes.map { it.label to it.heard })
    /** ¿Suena a otra cosa que las grabaciones de ese llamado? */
    fun differs(label: String, audio: FloatArray) = (VoicePrint(takes.filter { it.label == label }).match(audio)?.distance ?: 0.0) > OTHER
    fun without(label: String) = VoicePrint(takes.filter { it.label != label })

    /** Cuánto puede alejarse una llamada de las grabaciones, según lo parecidas que sean entre sí. */
    var limit = calibrate(); private set

    fun add(audio: FloatArray, label: String = "", heard: String = ""): Boolean {
        val r = bounds(audio)
        val f = energies(audio.copyOfRange(r.first, r.last + 1))
        if (f.size < 25 || f.size > 320) return false
        takes += Take(label, heard, f)
        limit = calibrate()
        return true
    }

    fun match(audio: FloatArray): Match? {
        val items = items; if (items.isEmpty()) return null
        val r = bounds(audio)
        val end = min(r.last + 1, r.first + 4 * 16000)
        val f = energies(audio.copyOfRange(r.first, end))
        if (f.size < 20) return null
        val noise = quiet(energies(audio.copyOfRange(0, min(audio.size, 6 * 16000))))
        val level = loudness(f)
        val heard = cepstra(f)
        val all = takes.map { k -> val t = k.sound
            val gain = level / loudness(t)
            distance(cepstra(Array(t.size) { i -> FloatArray(MELS) { m -> t[i][m] * gain + noise[m] } }), heard)
        }
        val i = all.indices.minByOrNull { all[it].distance }!!; val best = all[i]
        return Match(best.distance, r.first + best.end, r.last + 1, all.indices.count { takes[it].label == takes[i].label && all[it].distance <= VOTE })
    }

    private fun calibrate(): Double {
        val items = items; if (items.size < 3) return MIN_LIMIT
        val c = items.map(::cepstra)
        val nearest = c.indices.map { i -> c.indices.filter { it != i }.minOf { distance(c[i], c[it]).distance } }
        return nearest.max().coerceIn(MIN_LIMIT, MAX_LIMIT)
    }

    fun save(file: File) {
        val tmp = File(file.path + ".tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { o ->
            o.writeInt(VERSION); o.writeInt(takes.size)
            for (k in takes) { o.writeUTF(k.label); o.writeUTF(k.heard); o.writeInt(k.sound.size); for (r in k.sound) for (v in r) o.writeFloat(v) }
        }
        tmp.renameTo(file)
    }

    companion object {
        private const val VERSION = 3
        const val MIN_LIMIT = 2.0
        const val MAX_LIMIT = 2.15
        /** La misma frase en otro tono queda por debajo de 2,4; otra frase, por encima de 2,65. */
        private const val OTHER = 2.6
        /** Margen extra cuando el texto también suena parecido al nombre. */
        const val WITH_TEXT = 0.3
        /** Lo que se perdona cuando varias grabaciones del mismo llamado coinciden, no dijo nada más y no es una voz desconocida. */
        const val AGREED = 2.32
        private const val VOTE = 2.45
        private const val HOP = 160
        private const val WIN = 400
        private const val FFT = 512
        private const val MELS = 26
        private const val CEPS = 12

        fun load(file: File): VoicePrint = runCatching {
            DataInputStream(file.inputStream().buffered()).use { i ->
                // La 2 no guardaba de qué llamado era cada una.
                val v = i.readInt(); require(v == VERSION || v == 2)
                VoicePrint(List(i.readInt()) { Take(if (v > 2) i.readUTF() else "", if (v > 2) i.readUTF() else "", Array(i.readInt()) { FloatArray(MELS) { _ -> i.readFloat() } }) })
            }
        }.getOrElse { VoicePrint() }

        private val window = DoubleArray(WIN) { 0.5 - 0.5 * cos(2 * PI * it / (WIN - 1)) }
        private val bank: Array<DoubleArray> = run {
            fun mel(f: Double) = 2595 * log10(1 + f / 700)
            fun hz(m: Double) = 700 * (10.0.pow(m / 2595) - 1)
            val lo = mel(100.0); val hi = mel(7000.0)
            val p = IntArray(MELS + 2) { floor((FFT + 1) * hz(lo + (hi - lo) * it / (MELS + 1)) / 16000).toInt() }
            Array(MELS) { m ->
                DoubleArray(FFT / 2 + 1) { k ->
                    when {
                        k >= p[m] && k < p[m + 1] -> (k - p[m]).toDouble() / (p[m + 1] - p[m])
                        k >= p[m + 1] && k < p[m + 2] -> (p[m + 2] - k).toDouble() / (p[m + 2] - p[m + 1])
                        else -> 0.0
                    }
                }
            }
        }
        private val dct = Array(CEPS) { c -> DoubleArray(MELS) { sqrt(2.0 / MELS) * cos(PI * (c + 1) * (it + 0.5) / MELS) } }

        /** Dónde empieza y termina la voz, sin el silencio (o el ruido de fondo) de los extremos. */
        fun bounds(x: FloatArray): IntRange {
            val n = x.size / HOP
            if (n < 3) return x.indices
            val e = DoubleArray(n) { i ->
                var s = 0.0
                for (j in i * HOP until (i + 1) * HOP) s += x[j] * x[j]
                sqrt(s / HOP)
            }
            val t = max(e.max() * 0.06, min(e.sorted()[n / 10] * 2, e.max() * 0.25))
            val a = e.indexOfFirst { it > t }; val b = e.indexOfLast { it > t }
            if (a < 0) return x.indices
            return max(0, a - 3) * HOP until min(x.size, (b + 4) * HOP)
        }

        /** El fondo: promedio de los momentos más silenciosos. */
        private fun quiet(f: Array<FloatArray>): FloatArray {
            val low = f.sortedBy { it.sum() }.take(max(1, f.size / 10))
            return FloatArray(MELS) { m -> low.sumOf { it[m].toDouble() }.toFloat() / low.size }
        }

        private fun loudness(f: Array<FloatArray>): Float {
            val e = f.map { it.sum() }.sortedDescending()
            return e.take(max(1, e.size / 3)).average().toFloat() + 1e-9f
        }

        private fun cepstra(f: Array<FloatArray>) = Array(f.size) { i ->
            val l = DoubleArray(MELS) { ln(f[i][it] + 1e-8) }
            FloatArray(CEPS) { c -> var s = 0.0; for (m in 0 until MELS) s += dct[c][m] * l[m]; s.toFloat() }
        }

        fun energies(x: FloatArray): Array<FloatArray> {
            val n = (x.size - WIN) / HOP + 1
            if (n < 1) return emptyArray()
            val re = DoubleArray(FFT); val im = DoubleArray(FFT)
            return Array(n) { f ->
                re.fill(0.0); im.fill(0.0)
                for (i in 0 until WIN) {
                    val k = f * HOP + i
                    re[i] = (x[k] - (if (k > 0) 0.97 * x[k - 1] else 0.0)) * window[i]
                }
                fft(re, im)
                FloatArray(MELS) { m ->
                    var s = 0.0
                    val w = bank[m]
                    for (k in w.indices) if (w[k] != 0.0) s += w[k] * (re[k] * re[k] + im[k] * im[k])
                    s.toFloat()
                }
            }
        }

        private fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j xor bit
                if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t; val u = im[i]; im[i] = im[j]; im[j] = u }
            }
            var len = 2
            while (len <= n) {
                val a = -2 * PI / len
                for (i in 0 until n step len) for (k in 0 until len / 2) {
                    val c = cos(a * k); val s = sin(a * k)
                    val p = i + k; val q = p + len / 2
                    val xr = re[q] * c - im[q] * s; val xi = re[q] * s + im[q] * c
                    re[q] = re[p] - xr; im[q] = im[p] - xi; re[p] += xr; im[p] += xi
                }
                len = len shl 1
            }
        }

        private fun normalize(x: Array<FloatArray>, ref: Int): Array<DoubleArray> {
            val n = min(ref, x.size)
            val mean = DoubleArray(CEPS); val dev = DoubleArray(CEPS)
            for (i in 0 until n) for (c in 0 until CEPS) mean[c] += x[i][c] / n.toDouble()
            for (i in 0 until n) for (c in 0 until CEPS) dev[c] += (x[i][c] - mean[c]).pow(2) / n
            return Array(x.size) { i -> DoubleArray(CEPS) { c -> (x[i][c] - mean[c]) / (sqrt(dev[c]) + 1e-3) } }
        }

        /** Compara la plantilla con el comienzo del audio; el final queda libre por si sigue una orden. */
        fun distance(template: Array<FloatArray>, audio: Array<FloatArray>): Match {
            val n = template.size
            val head = audio.copyOfRange(0, min(audio.size, (n * 1.7).toInt()))
            val a = normalize(template, n); val b = normalize(head, (n * 1.2).toInt())
            val m = b.size
            var prev = DoubleArray(m + 1) { if (it == 0) 0.0 else 1e9 }
            var cur = DoubleArray(m + 1)
            for (i in 1..n) {
                cur[0] = 1e9
                for (j in 1..m) {
                    var s = 0.0
                    for (c in 0 until CEPS) { val d = a[i - 1][c] - b[j - 1][c]; s += d * d }
                    s = sqrt(s)
                    cur[j] = min(prev[j - 1] + 2 * s, min(prev[j] + s, cur[j - 1] + s))
                }
                val t = prev; prev = cur; cur = t
            }
            var best = 1e9; var at = m
            for (j in max(1, (n * 0.6).toInt())..m) {
                val d = prev[j] / (n + j)
                if (d < best) { best = d; at = j }
            }
            return Match(best, at * HOP + WIN)
        }
    }
}
