package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test
import java.util.Random
import kotlin.math.*

class EcoTest {
    private val rnd = Random(7)
    /** Algo que se parece a una voz: sílabas de una nota con armónicos que cambian. */
    private fun voice(n: Int, f0: Double, seed: Long): FloatArray {
        val r = Random(seed); val o = FloatArray(n); var at = 0; var ph = 0.0
        while (at < n) { val len = 2000 + r.nextInt(3000); val f = f0 * (0.8 + 0.5 * r.nextDouble()); val a = DoubleArray(18) { r.nextDouble() / (1 + it * .3) }; val loud = r.nextDouble() > .2
            for (i in 0 until min(len, n - at)) { ph += 2 * PI * f / 16000; var s = 0.0; for (k in a.indices) s += a[k] * sin(ph * (k + 1)); o[at + i] = if (loud) (s * .06 * sin(PI * i / len)).toFloat() else 0f }; at += len }
        return o
    }
    private fun room(x: FloatArray, delay: Int, gain: Float) = FloatArray(x.size) { i -> var s = 0f; for ((d, g) in listOf(0 to 1f, 90 to .5f, 400 to .3f, 1100 to .15f)) if (i - delay - d >= 0) s += g * x[i - delay - d]; s * gain }
    private fun rms(x: FloatArray, a: Int, b: Int): Double { var s = 0.0; for (i in a until b) s += x[i] * x[i]; return sqrt(s / (b - a)) }

    @Test fun seSacaSuPropiaVoz() {
        val n = 16000 * 18 / 512 * 512; val her = voice(n, 210.0, 1); val back = room(her, 1900, .8f); val me = voice(32000, 120.0, 9); val from = 16000 * 14
        val e = Echo(); val out = FloatArray(n); var alone = 0; var both = 0
        for (j in 0 until n / 512) {
            val o = e.feed(FloatArray(512) { val i = j * 512 + it; back[i] + (if (i - from in me.indices) me[i - from] else 0f) + rnd.nextGaussian().toFloat() * .0005f }, her.copyOfRange(j * 512, j * 512 + 512)); o.audio.copyInto(out, j * 512)
            val i = j * 512; if (i in 16000 * 9 until from) { assertTrue("a los ${i / 16} ms: retardo ${e.delay} saca ${e.removed}", o.sure); if (o.person) alone++ } else if (i in from + 8000 until from + 32000 && o.person) both++
        }
        assertTrue("retardo ${e.delay}", e.delay in 1600..1950)
        val db = 20 * log10(rms(back, 16000 * 10, from) / rms(out, 16000 * 10, from)); assertTrue("saca $db dB", db > 15)
        assertTrue("cree que hay alguien $alone veces", alone <= 3); assertTrue("oye a la persona $both", both > 30)
    }
    @Test fun mientrasAprendeNoTocaNada() { val e = Echo(); val m = FloatArray(512) { it / 1000f }; val o = e.feed(m, FloatArray(512) { .1f }); assertFalse(o.sure); assertTrue(o.person); assertArrayEquals(m, o.audio, 0f); val s = Echo().feed(m, null); assertTrue(s.sure); assertArrayEquals(m, s.audio, 0f) }

    @Test fun ritmoYVolumen() {
        val x = voice(16000 * 6, 200.0, 3); val b = ByteArray(x.size * 2) { ((x[it / 2] * 20000).toInt() shr (if (it % 2 == 0) 0 else 8)).toByte() }
        for (s in listOf(.9f, 1f, 1.12f)) { val p = Pace(16000, s); var n = 0; for (i in b.indices step 5000) n += p.push(b.copyOfRange(i, min(b.size, i + 5000))).size; n += p.end().size; assertEquals(b.size / s, n.toFloat(), 2500f) }
        val e = Even(); fun level(k: Float): Double { val o = e.apply(ByteArray(b.size) { ((x[it / 2] * 20000 * k).toInt() shr (if (it % 2 == 0) 0 else 8)).toByte() }, 16000); return rms(FloatArray(o.size / 2) { ((o[2 * it].toInt() and 255) or (o[2 * it + 1].toInt() shl 8)).toFloat() }, 0, o.size / 2) }
        e.start("a"); val a = level(1.6f); e.start("b"); val c = level(5f); e.start("a"); val a2 = level(1.6f); e.start("b"); val c2 = level(5f)
        assertTrue("$a $c -> $a2 $c2", abs(ln(a2 / c2)) < abs(ln(a / c)) / 2)
    }
    @Test fun sabeQueSono() {
        val p = Played(); p.take(32000); val b = ByteArray(32000 * 2) { val i = it / 2; val v = (i % 1000) * 20; (v shr (if (it % 2 == 0) 0 else 8)).toByte() }
        assertNull(p.during(0, 512)); p.write(b, 0, b.size); p.sync(0, 1_000_000_000); assertNotNull(p.during(1_100_000_000, 512)); assertNull(p.during(3_000_000_000, 512))
        // Un temblor de pocos milisegundos no mueve nada.
        val one = p.during(1_300_000_000, 512)!!; p.sync(9_700, 1_300_000_000); assertArrayEquals(one, p.during(1_300_000_000, 512)!!, 0f)
        assertEquals(16000L, p.heard(1_500_000_000)); p.cut(1_500_000_000); assertEquals(16000L, p.heard(1_900_000_000)); assertNull(p.during(1_600_000_000, 512))
    }
    @Test fun leeWav() {
        fun le(v: Int, n: Int) = ByteArray(n) { (v shr (8 * it)).toByte() }
        fun wav(ch: Int, data: ByteArray, said: Int) = "RIFF".toByteArray() + le(0, 4) + "WAVEfmt ".toByteArray() + le(16, 4) + le(1, 2) + le(ch, 2) + le(22050, 4) + le(0, 4) + le(2 * ch, 2) + le(16, 2) + "LIST".toByteArray() + le(3, 4) + ByteArray(4) + "data".toByteArray() + le(said, 4) + data
        val d = ByteArray(80) { it.toByte() }; assertArrayEquals(d, Wav.read(wav(1, d, 80))!!.second); assertEquals(22050, Wav.read(wav(1, d, 0))!!.first); assertArrayEquals(byteArrayOf(0, 1, 4, 5), Wav.read(wav(2, d, 80))!!.second.copyOf(4)); assertNull(Wav.read(ByteArray(50)))
    }

    /** Un oído de mentira: habla quien diga [talk], y lo que se transcribe sale de [said] según de dónde es el audio. */
    private class Ear(val talk: (Long) -> Boolean, val said: (FloatArray) -> String) : Segmenter, Listener.Out {
        var n = 0L; var from = -1L; val done = ArrayDeque<Pair<Long, Int>>(); val log = ArrayList<String>(); val l = Listener(this, said, { VoicePrint() }, this)
        override fun accept(chunk: FloatArray) { n += chunk.size; val t = chunk.any { it != 0f }; if (t && from < 0) from = n - chunk.size; if (!t && from >= 0) { done += from to (n - chunk.size - from).toInt(); from = -1 } }
        override fun speaking() = from >= 0
        override fun next() = done.removeFirstOrNull()
        override fun onCalled() { log += "llamada" }; override fun onHearing() {}; override fun onCommand(text: String, audio: FloatArray) { log += "pedido $text" }; override fun onSilence() { log += "nada" }; override fun onStop() { log += "frenar" }
        override fun onBarge(): Boolean { log += "corte"; return true }; override fun onFalseBarge() { log += "por nada" }
        fun run(seconds: Double, level: Float = .1f, person: Boolean = true, sure: Boolean = false) = repeat((seconds * 16000 / 512).toInt()) { l.feed(FloatArray(512) { i -> if (level > 0) (if (i % 2 == 0) level else -level) else 0f }, person, sure) }
    }

    /** El bucle de la 1.8: el oído atrasado tomaba el final de su propia frase como un pedido. */
    @Test fun loQueQuedoEnLaColaNoEsUnPedido() {
        val e = Ear({ true }) { "que se llama supernova" }
        e.l.busy(); e.l.speaking = "Al final queda algo que se llama supernova."
        // El micrófono ya va 3 segundos más adelante, y lo que falta oír es ella.
        e.run(1.0, 0f); e.l.captured = 16000L * 4; e.l.speaking = ""; e.l.listen(10.0)
        e.run(2.5); e.run(1.5, 0f); assertEquals(emptyList<String>(), e.log)
        e.l.captured = 0; e.run(9.6, 0f); assertEquals(listOf("nada"), e.log)
    }
    @Test fun acompaniarNoEsInterrumpir() {
        for ((t, cuts) in listOf("Sí, claro." to false, "Ajá." to false, "mm, dale" to false, "Pero eso no es lo que te pregunté" to true, "¿Y cuánto tarda en llegar?" to true, "agujeros negros se forman" to false)) {
            val e = Ear({ true }) { t }; e.l.busy(); e.l.speaking = "Los agujeros negros se forman cuando una estrella muy grande se queda sin combustible."
            e.run(1.0, 0f, sure = true); e.run(1.2, sure = true); e.run(1.5, 0f, sure = true); assertEquals(t, cuts, "corte" in e.log)
        }
    }
    @Test fun soloSuVozNoLaCorta() { val e = Ear({ true }) { "otra cosa que se oyó mal" }; e.l.busy(); e.l.speaking = "Los agujeros negros."; e.run(8.0, person = false, sure = true); assertEquals(emptyList<String>(), e.log) }
    @Test fun palabrasDeControl() {
        assertTrue(Wake.nods("Sí, claro")); assertFalse(Wake.nods("Sí, pero pará")); assertTrue(Wake.breaks("Esperá")); assertTrue(Wake.hushes("Cayates")); assertFalse(Wake.hushes("tomate")); assertFalse(Wake.hushes("chocolate"))
        assertEquals(1.0, Wake.echoShare("agujeros negros se forman", "Los agujeros negros se forman cuando"), .01); assertTrue(Wake.echoShare("eso no es lo que te pregunté", "Lo que no vemos es lo que queda, y no es poco") < .55)
    }
    @Test fun sabeCuandoLaFraseQuedoAbierta() { assertTrue(Listener.patience("me gustaría ir aunque") > Listener.patience("me gustaría ir mañana") + .5); assertTrue(Listener.patience("¿Qué hora es?") < .7) }
    @Test fun cortaBienLasFrases() {
        val o = ArrayList<String>(); val c = SentenceCutter { o += it }; "Vivió en EE. UU. y el Dr. Pérez cobraba 3.500 pesos. Después volvió [acá me interrumpió]".forEach { c.push("$it") }; c.end()
        assertTrue("$o", o[0].endsWith("3.500 pesos.") && "interrumpió" !in o.joinToString())
    }
    @Test fun numerosDeLaVoz() { Gauge.clear(); listOf(900L, 1200, 4000).forEach { Gauge.time(Gauge.SOUND, it) }; Gauge.count(Gauge.BARGES); val l = Gauge.lines().toMap(); assertEquals("1,2 s habitual, 4,0 s la peor", l[Gauge.SOUND]); assertEquals("1", l[Gauge.BARGES]); Gauge.clear() }
    @Test fun largoSegunLaPregunta() { val p = Prompt.system("Tomi", emptyList()); assertFalse("tres frases como máximo" in p); for (s in listOf("no lo resumas por tu cuenta", "en dos o tres frases", "acá me interrumpió")) assertTrue(s, s in p) }
}
