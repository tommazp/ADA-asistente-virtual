package app.ada.movil.core

import kotlin.math.log10
import kotlin.math.max

/**
 * Se queda con la voz de quien está cerca. Aprende con qué fuerza le llega la voz de quien la llama
 * y deja afuera lo que suena bastante más bajo: la tele, otra gente, el ruido de fondo.
 * [margin]: cuántos decibeles más baja puede llegar una voz; 0 escucha todo.
 */
class Near(private val margin: () -> Float, start: Float?, private val save: (Float) -> Unit) {
    /** La fuerza habitual de los llamados. */
    var usual: Float? = start; private set
    /** La de quien está hablando ahora. */
    private var current: Float? = null
    private val recent = FloatArray(10); private var at = 0

    fun on() = margin() > 0
    /** Cuánto tiene que bajar el sonido para pensar que quien estaba cerca se calló. */
    fun drop() = if (on()) minOf(margin(), 20f) else 20f

    /** ¿Esta voz es de alguien que está cerca? Sin referencia todavía, se acepta. */
    fun accepts(audio: FloatArray, talking: Boolean): Boolean {
        if (!on()) return true
        val ref = (if (talking) current ?: usual else usual) ?: return true
        // Para llamarla alcanza con bastante menos: puede estar el teléfono en la mesa.
        return level(audio) >= ref - margin() - if (talking) 0f else 10f
    }

    fun called(audio: FloatArray) {
        val l = level(audio); current = l
        // Un grito o un susurro sueltos mueven poco la costumbre.
        val u = usual?.let { it + (l - it).coerceIn(-10f, 10f) * 0.25f } ?: l
        usual = u; save(u)
    }

    fun done() { current = null; recent.fill(-120f) }

    /** Baja a casi nada los pedacitos lejanos, para saber cuándo terminó de hablar quien está cerca. */
    fun gate(chunk: FloatArray): FloatArray {
        recent[at] = db(chunk, 0, chunk.size); at = (at + 1) % recent.size
        // Mientras espera que la llamen es más tolerante: todavía no sabe a qué distancia le van a hablar.
        val ref = current ?: usual?.minus(10) ?: return chunk
        if (!on() || recent.max() >= ref - margin()) return chunk
        return FloatArray(chunk.size) { chunk[it] * 0.02f }
    }

    /** Deja en silencio los pedazos donde solo se oye algo mucho más bajo que la voz principal. */
    fun clean(audio: FloatArray): FloatArray {
        if (!on() || audio.size < 1024) return audio
        val n = (audio.size + 511) / 512; val ref = level(audio) - margin()
        val near = BooleanArray(n) { db(audio, it * 512, minOf(audio.size, it * 512 + 512)) >= ref }
        val first = near.indexOf(true); val last = near.lastIndexOf(true); if (first < 0) return audio
        // Solo las puntas y los huecos largos: las consonantes suaves van pegadas a la voz.
        val out = audio.copyOf(); var i = 0; var cut = 0
        while (i < n) {
            if (near[i]) { i++; continue }
            var j = i; while (j < n && !near[j]) j++
            val a = if (i == 0) 0 else i + KEEP; val b = if (j == n) n else j - KEEP
            if ((i <= first || j > last || j - i > 3 * KEEP) && b > a) { cut += b - a; for (k in a * 512 until minOf(audio.size, b * 512)) out[k] *= 0.02f }
            i = j
        }
        return if (cut < 8) audio else out
    }

    companion object {
        /** Unos 200 ms alrededor de la voz quedan intactos. */
        private const val KEEP = 6
        const val CLOSE = 10f; const val NORMAL = 14f; const val ALL = 0f
        internal fun db(x: FloatArray, from: Int, to: Int): Float { var s = 0.0; for (i in from until to) s += x[i] * x[i]; return (10 * log10(max(s / max(1, to - from), 1e-12))).toFloat() }
        /** La fuerza de la voz, sin contar los silencios entre palabras. */
        fun level(x: FloatArray): Float { val n = x.size / 512; if (n == 0) return -120f; val f = FloatArray(n) { db(x, it * 512, it * 512 + 512) }; f.sort(); return f[(n * 9 / 10).coerceAtMost(n - 1)] }
    }
}
