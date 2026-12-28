package app.ada.movil
import android.content.Intent
import app.ada.movil.core.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
/** El recorrido entero por voz, con un oído de mentira y Duet de mentira. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class ServiceTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun until(what: String, s: Long = 12, f: () -> Boolean) { val e = System.currentTimeMillis() + s * 1000; while (!f()) { if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}"); org.robolectric.shadows.ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(20) } }
    @Test fun charla() {
        UiTest().up(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText("")
        val s = Store(app); s.name = "Tomi"; s.voiceKey = "k"; s.voice = "v1"; s.providerKey("groq", "x"); s.fastest = false
        val h = HandsTest(); h.install(To.DUET.pkg); val f = HandsTest.Fake(h.hands(), To.DUET.pkg).apply { draw() }
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque", 20) { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        val l = Listener(seg, { "" }, { VoicePrint() }, a)
        fun set(n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
        set("listener", l); set("ready", true); set("running", true)
        val z = FloatArray(1600); fun feed() = l.feed(z)
        // La llaman: saluda y ya escucha, sin esperar a terminar de saludar.
        a.onCalled(); assertEquals(Phase.SPEAKING, State.now.phase); feed(); assertEquals(Listener.Mode.COMMAND, l.mode); until("te escucho") { State.now.phase == Phase.LISTENING }; feed(); assertEquals(Listener.Mode.COMMAND, l.mode); assertEquals("", l.speaking)
        a.onCalled(); feed(); a.onCommand("¿Qué hora es?", z); until("encima del saludo") { State.now.messages.lastOrNull()?.text?.let { it.startsWith("Son las") || it.startsWith("Es la") } == true }; until("sigue") { State.now.phase == Phase.LISTENING }
        State.update { copy(messages = emptyList()) }
        // El pedido sale directo, sin preguntar nada.
        a.onCommand("has que Chamigo agende una cita de prueba", z); until("mandado") { State.now.messages.lastOrNull()?.text?.contains("Falta que toques enviar") == true }; assertTrue("no toca nada en Duet", f.sent.isEmpty() && f.tapped.isEmpty())
        until("sigue escuchando") { State.now.phase == Phase.LISTENING }; assertNull(State.now.asking)
        // Duet pregunta; ADA lo lee y la persona dice que sí.
        f.texts += "¿Confirmo la cita?"; f.draw(); a.onSilence(); a.heard(To.DUET, "¿Confirmo la cita?")
        assertTrue(f.sent.isEmpty() && f.tapped.isEmpty()); until("lee la pregunta") { State.now.phase == Phase.LISTENING && State.now.line == "¿Qué le digo?" }; assertTrue(State.now.asking!!.endsWith("¿Confirmo la cita?"))
        a.onCommand("sí, dale", z); until("cierra la pregunta") { State.now.asking == null && State.now.phase == Phase.LISTENING }
        // Repetida por la notificación y por la pantalla: una sola vez.
        val n = State.now.messages.size; a.heard(To.DUET, "¿Confirmo la cita?"); Thread.sleep(300); assertEquals(n, State.now.messages.size)
        // Orden rápida, sin IA.
        a.onCommand("¿Qué hora es?", z); until("hora") { State.now.messages.last().text.let { it.startsWith("Son las") || it.startsWith("Es la") } }; until("vuelve") { State.now.phase == Phase.LISTENING }
        // Una acción: la hace, no la cuenta en voz alta, y después de poner música no sigue escuchando.
        a.onCommand("pausá la música", z); until("pausa") { State.now.messages.last().text == "Pausado." }; until("vuelve3") { State.now.phase == Phase.LISTENING }
        a.onCommand("siguiente tema", z); until("siguiente") { State.now.messages.last().text == "Siguiente." }; until("descansa") { State.now.phase == Phase.WAITING }
        // Charla con la IA y permiso en el medio de un turno.
        a.onCommand("hola, ¿todo bien?", z); until("ia") { "groq" in State.now.messages.last().text }; until("vuelve2") { State.now.phase == Phase.LISTENING }; assertEquals("", State.now.partial)
        val sent = f.sent.size
        a.onCommand("Gracias, byeee", z); until("cierra") { State.now.phase == Phase.WAITING }; feed(); assertEquals(Listener.Mode.WAITING, l.mode); assertEquals(sent, f.sent.size)
        // Permiso: la respuesta le llega al que preguntó.
        var got: String? = "?"; val ask = AdaService::class.java.getDeclaredMethod("ask", String::class.java, Double::class.javaPrimitiveType).apply { isAccessible = true }
        fun asking(answer: () -> Unit) { val t = Thread { got = ask.invoke(a, "¿Entro?", 12.0) as String? }.apply { start() }; until("pregunta") { State.now.asking == "¿Entro?" && State.now.phase == Phase.LISTENING }; answer(); t.join(3000); assertFalse(t.isAlive); assertNull(State.now.asking) }
        asking { a.onCommand("dale", z) }; assertEquals("dale", got); asking { a.onSilence() }; assertNull(got); asking { a.interrupt() }; assertNull(got)
        println("DEMORA ${s.lastDelay}"); a.interrupt()
    }
}
