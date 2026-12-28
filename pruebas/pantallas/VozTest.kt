package app.ada.movil
import app.ada.movil.core.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowAudioTrack
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class VozTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { UiTest().up(); app.filesDir.mkdirs(); val d = File(app.filesDir, "voces"); d.mkdirs()
        mapOf("super" to "sherpa-onnx-supertonic-3-tts-int8-2026-05-11", "ar" to "dani", "mx" to "vits-piper-es_MX-claude-high-int8", "es" to "vits-piper-es_ES-sharvard-medium-int8").forEach { (id, n) -> val t = File(d, id); t.mkdirs(); File("/tmp/claude-0/s/441393946194/scratchpad/tts/m/$n").listFiles()!!.forEach { java.nio.file.Files.createSymbolicLink(File(t, it.name).toPath(), it.toPath()) }; File(t, "listo").writeText("x") }
        File(d, "kokoro").let { t -> t.mkdirs(); File("/tmp/claude-0/s/441393946194/scratchpad/kok/d/kokoro-int8-multi-lang-v1_0").listFiles()!!.forEach { java.nio.file.Files.createSymbolicLink(File(t, it.name).toPath(), it.toPath()) }; File(t, "listo").writeText("x") } }
    private fun quiet(v: Voice) { val t = Thread { v.awaitSilence() }.apply { start(); join(25000) }; assertFalse("no terminó", t.isAlive) }
    @Test fun lasDeAdentro() {
        val sp = Speaker(app); for (p in Packs.all) for (s in p.speakers) { var n = 0; var first = 0L; var r = 0; val t = System.nanoTime(); sp.speak("Dale, ahora lo busco y te cuento.", Packs.voice(p, s), { b, x -> if (n == 0) first = System.nanoTime() - t; n += b.size; r = x }) { false }; println("${p.id} ${s.name} ${r} Hz, ${n / 2 * 1000 / r} ms de audio, empieza a los ${first / 1_000_000} ms, total ${(System.nanoTime() - t) / 1_000_000} ms"); assertEquals(p.rate, r); assertTrue(n / 2f / r in 1f..5f) }; sp.close()
        val s = Store(app); val bytes = java.util.concurrent.atomic.AtomicInteger(); val rates = java.util.Collections.synchronizedSet(HashSet<Int>()); ShadowAudioTrack.addAudioDataListener { _, b, f -> bytes.addAndGet(b.size); rates += f.sampleRate }
        val problems = ArrayList<String>(); val v = Voice(app, s) { if (it != null) problems += it }
        s.voice = "local:es:1"; v.say("Hola, Tomi."); v.say("¿Cómo va?"); quiet(v); assertEquals(setOf(22050), rates); assertTrue(bytes.get() > 40000); assertTrue(problems.isEmpty())
        // Cambia de voz sin reiniciar, y si ElevenLabs no anda la reemplaza una de las bajadas.
        s.voice = "local:super:1"; v.say("Ahora soy otra."); quiet(v); assertEquals(setOf(22050, 44100), rates)
        rates.clear(); s.voice = ""; s.voiceKey = ""; v.say("Sin clave también hablo."); quiet(v); assertEquals(setOf(44100), rates)
        // Cortarla en medio de una frase larga.
        s.voice = "local:mx:0"; v.say("Esto es una frase bastante larga, para que tarde un rato en armarla. ".repeat(4)); Thread.sleep(150); v.stop(); val t = System.currentTimeMillis(); quiet(v); assertTrue(System.currentTimeMillis() - t < 1500); v.say("Listo."); quiet(v); println("PROBLEMAS $problems"); v.close()
    }
}
