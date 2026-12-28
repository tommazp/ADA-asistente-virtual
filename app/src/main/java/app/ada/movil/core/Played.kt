package app.ada.movil.core

import kotlin.math.*

/**
 * Relaciona muestras con la hora. Lo que informa el sistema tiembla unos milisegundos: se corrige solo cuando el
 * desvío es grande, porque al cancelador le hace peor un salto que un error parejo.
 */
class Beat(private val rate: Int) {
    private var frame = 0L; private var nano = Long.MIN_VALUE
    val ready get() = nano != Long.MIN_VALUE
    fun clear() { nano = Long.MIN_VALUE }
    fun sync(f: Long, n: Long) { if (!ready || abs(frameAt(n) - f) > rate / 100) { frame = f; nano = n } }
    fun frameAt(n: Long) = frame + ((n - nano) * 1e-9 * rate).roundToLong()
    fun timeAt(f: Long) = nano + ((f - frame) * 1e9 / rate).roundToLong()
}

/** Lo que ADA fue reproduciendo y cuándo sonó: es la referencia para sacar su voz del micrófono y para saber hasta dónde se la oyó. */
class Played {
    private val ring = FloatArray(RATE * 8)
    /** Total escrito desde siempre, en muestras de 16 kHz. */
    private var wrote = 0L
    private var rate = RATE; private var base = 0L; private var end = Long.MAX_VALUE
    private var frames = 0L; private var last = 0f; private var low = 0f
    private var beat = Beat(RATE)
    val ready: Boolean @Synchronized get() = beat.ready
    /** Volumen con el que está sonando. */
    @Volatile var gain = 1f

    /** Empieza a sonar algo nuevo, con un reproductor nuevo. */
    @Synchronized fun take(rate: Int) { this.rate = rate; base = wrote; end = Long.MAX_VALUE; frames = 0; last = 0f; low = 0f; beat = Beat(rate); gain = 1f }

    /** Se mandó a sonar [n] bytes de PCM de 16 bits desde [from]. */
    @Synchronized fun write(b: ByteArray, from: Int, n: Int) {
        val step = rate.toDouble() / RATE; val soft = if (rate > RATE) 1 - exp(-2 * PI * 7000 / rate).toFloat() else 1f
        for (i in from until from + n - 1 step 2) {
            val v = ((b[i].toInt() and 255) or (b[i + 1].toInt() shl 8)) / 32768f; low += soft * (v - low)
            // Todas las muestras de salida que caen entre la anterior y esta.
            while (true) { val at = (wrote - base) * step; if (at > frames) break; val f = (at - (frames - 1)).toFloat().coerceIn(0f, 1f); ring[(wrote % ring.size).toInt()] = last + (low - last) * f; wrote++ }
            last = low; frames++
        }
    }

    /** El reproductor informa que la muestra [frame] está sonando en ese instante. */
    @Synchronized fun sync(frame: Long, nano: Long) { if (end == Long.MAX_VALUE) beat.sync(frame, nano) }

    /** Se cortó: de ahí en adelante no sonó nada más. */
    @Synchronized fun cut(nano: Long) { if (end == Long.MAX_VALUE) end = if (beat.ready) min(wrote, base + scale(beat.frameAt(nano))) else base }

    /** Cuántas muestras de lo último sonaron ya, a la frecuencia del reproductor. */
    @Synchronized fun heard(nano: Long): Long = if (!beat.ready) 0 else min(beat.frameAt(nano), if (end == Long.MAX_VALUE) frames else (end - base) * rate / RATE).coerceAtLeast(0)
    val written: Long @Synchronized get() = frames

    /** Lo que sonó desde [nano], un poco adelantado para que el eco siempre llegue después. null si no sonaba nada. */
    @Synchronized fun during(nano: Long, n: Int): FloatArray? {
        if (!beat.ready) return null
        val from = base + scale(beat.frameAt(nano)) + AHEAD; val stop = min(wrote, end); val first = max(base, wrote - ring.size)
        if (from >= stop || from + n <= first) return null
        val g = gain; return FloatArray(n) { val i = from + it; if (i < first || i >= stop) 0f else ring[(i % ring.size).toInt()] * g }
    }
    /** Lo último que dijo, si alcanza para reconocerle la voz. */
    @Synchronized fun sample(n: Int): FloatArray? = if (wrote - base < n) null else FloatArray(n) { ring[((wrote - n + it) % ring.size).toInt()] }
    private fun scale(f: Long) = f * RATE / rate

    companion object { private const val RATE = 16000; private const val AHEAD = 960 }
}

/** Cambia el ritmo de la voz sin cambiarle el tono, uniendo pedacitos donde la onda coincide. Lo hace la app y no el teléfono, para saber exactamente qué suena. */
class Pace(rate: Int, private val speed: Float) {
    private val size = rate / 25; private val lap = size / 4; private val seek = rate / 100
    private var rest = ShortArray(0); private var tail: ShortArray? = null; private var skip = 0

    fun push(b: ByteArray): ByteArray = if (speed == 1f) b else run(ShortArray(b.size / 2) { ((b[2 * it].toInt() and 255) or (b[2 * it + 1].toInt() shl 8)).toShort() })
    /** Lo que quedó guardado al terminar. */
    fun end(): ByteArray { val r = rest; val t = tail; rest = ShortArray(0); tail = null; if (speed == 1f) return ByteArray(0); val from = min(skip, r.size); skip = 0
        return bytes(if (t == null) r else if (r.size - from < lap) t else fade(t, r, from) + r.copyOfRange(from + lap, r.size)) }

    private fun run(x: ShortArray): ByteArray {
        rest += x; var at = 0; val out = ArrayList<ShortArray>()
        while (at + skip + seek + size + lap <= rest.size) {
            val t = tail; var from = at + skip
            if (t != null) {
                var best = -2.0
                for (d in 0..seek step 2) { var xy = 0.0; var yy = 1.0; for (k in 0 until lap step 3) { val y = rest[at + skip + d + k].toDouble(); xy += t[k] * y; yy += y * y }; val s = xy / sqrt(yy); if (d == 0 || s > best) { best = s; from = at + skip + d } }
                out += fade(t, rest, from); out += rest.copyOfRange(from + lap, from + size - lap)
            } else out += rest.copyOfRange(from, from + size - lap)
            tail = rest.copyOfRange(from + size - lap, from + size)
            // Avanza lo que corresponde al ritmo pedido, no a dónde encontró el empalme.
            at += skip + 0; skip = 0; val go = ((size - lap) * speed).toInt() + extra(); at += go
            if (at > rest.size) { skip = at - rest.size; at = rest.size }
        }
        rest = rest.copyOfRange(at, rest.size); return bytes(join(out))
    }
    private var owed = 0.0
    private fun extra(): Int { owed += ((size - lap) * speed).toDouble() - ((size - lap) * speed).toInt(); val e = owed.toInt(); owed -= e; return e }
    private fun fade(a: ShortArray, b: ShortArray, from: Int) = ShortArray(lap) { ((a[it] * (lap - it) + b[from + it] * it) / lap).toShort() }
    private fun join(l: List<ShortArray>): ShortArray { val r = ShortArray(l.sumOf { it.size }); var i = 0; for (s in l) { s.copyInto(r, i); i += s.size }; return r }
    private fun bytes(s: ShortArray) = ByteArray(s.size * 2) { (s[it / 2].toInt() shr (if (it % 2 == 0) 0 else 8)).toByte() }
}

/** Empareja el volumen entre una voz y otra. Aprende cómo suena cada voz y lo corrige de una frase a la otra, nunca en el medio. */
class Even {
    private val known = HashMap<String, Float>()
    private var voice = ""; private var gain = 1f; private var sum = 0.0; private var n = 0L
    fun start(voice: String) { settle(); this.voice = voice; gain = known[voice] ?: 1f; sum = 0.0; n = 0 }
    fun apply(b: ByteArray, rate: Int): ByteArray {
        val f = rate / 50; val out = b.copyOf(b.size / 2 * 2); var i = 0
        while (i < out.size / 2) {
            val to = min(i + f, out.size / 2); var e = 0.0
            for (k in i until to) { val v = ((b[2 * k].toInt() and 255) or (b[2 * k + 1].toInt() shl 8)); e += v.toDouble() * v; if (gain != 1f) { val w = limit(v * gain); out[2 * k] = w.toByte(); out[2 * k + 1] = (w shr 8).toByte() } }
            if (e / (to - i) > 200.0 * 200) { sum += e; n += to - i }
            i = to
        }
        return out
    }
    private fun settle() { if (n < 8000) return; val rms = sqrt(sum / n); val want = (TARGET / rms).toFloat().coerceIn(0.5f, 2.5f); known[voice] = known[voice]?.let { 0.7f * it + 0.3f * want } ?: want }
    /** Los picos se doblan de a poco en vez de cortarse. */
    private fun limit(v: Float): Int { val a = abs(v); return if (a < 26000) v.toInt() else (sign(v) * (26000 + 6000 * tanh((a - 26000) / 6000))).toInt() }
    private companion object { const val TARGET = 3600.0 }
}

/** Lee un WAV de 16 bits: a cuántos hercios y el audio en un solo canal. */
object Wav {
    fun read(b: ByteArray): Pair<Int, ByteArray>? {
        fun u(i: Int, n: Int): Int { var v = 0; for (k in 0 until n) v = v or ((b[i + k].toInt() and 255) shl (8 * k)); return v }
        if (b.size < 44 || String(b, 0, 4, Charsets.ISO_8859_1) != "RIFF") return null
        var at = 12; var rate = 0; var many = 1; var bits = 0
        while (at + 8 <= b.size) {
            val id = String(b, at, 4, Charsets.ISO_8859_1); val n = u(at + 4, 4); at += 8
            if (id == "fmt " && at + 16 <= b.size) { many = u(at + 2, 2); rate = u(at + 4, 4); bits = u(at + 14, 2) }
            if (id == "data") {
                // Algunas voces dejan el largo en cero porque escriben sin volver atrás.
                val end = if (n <= 0 || at + n > b.size) b.size else at + n; val pcm = b.copyOfRange(at, at + (end - at) / (2 * many.coerceAtLeast(1)) * 2 * many)
                if (bits != 16 || rate !in 8000..48000 || pcm.isEmpty()) return null
                return rate to if (many == 1) pcm else ByteArray(pcm.size / many) { pcm[it / 2 * 2 * many + it % 2] }
            }
            if (n < 0) return null; at += n + (n and 1)
        }
        return null
    }
}
