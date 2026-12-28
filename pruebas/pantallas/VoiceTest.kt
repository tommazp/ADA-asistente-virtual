package app.ada.movil
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowAudioTrack
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class VoiceTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { UiTest().up() }
    @Test fun deCorrido() {
        app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099")
        val s = Store(app); s.voiceKey = "k"; s.voice = "v1"
        val tracks = java.util.Collections.synchronizedSet(HashSet<Int>()); val bytes = java.util.concurrent.atomic.AtomicInteger()
        ShadowAudioTrack.addAudioDataListener { t, b, _ -> tracks += System.identityHashCode(t); bytes.addAndGet(b.size) }
        val problems = ArrayList<String>(); val v = Voice(app, s) { if (it != null) problems += it }
        v.say("Mañana llueve a la tarde."); v.say("Llevá paraguas y una campera."); v.say("El viernes sale el sol.")
        val t = Thread { v.awaitSilence() }.apply { start(); join(20000) }
        println("TRACKS ${tracks.size} BYTES ${bytes.get()} PROBLEMAS $problems")
        assertFalse("no terminó", t.isAlive); assertEquals("un solo reproductor", 1, tracks.size); assertTrue(bytes.get() > 48000 * 3); assertTrue(problems.isEmpty())
        // Interrumpirla la calla y después puede volver a hablar.
        v.say("Una frase muy larga para que alcance a cortarla antes de que termine de sonar del todo."); v.stop()
        val t2 = Thread { v.awaitSilence() }.apply { start(); join(5000) }; assertFalse("no se calló", t2.isAlive)
        val was = bytes.get(); v.say("Seguimos."); Thread { v.awaitSilence() }.apply { start(); join(8000) }; assertTrue(bytes.get() > was); v.close()
    }
}
