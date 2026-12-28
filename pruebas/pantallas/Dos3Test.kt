package app.ada.movil
import android.app.*
import android.content.*
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
/** De la 2.3: enseñarle los llamados, imágenes de ejemplo y charla nueva en cada llamado. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos3Test {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText(""); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(2) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!try { f() } catch (e: NoSuchElementException) { false }) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}") } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun set(a: AdaService, n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
    private fun get(a: AdaService, n: String) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(a)
    private fun service(): Pair<AdaService, Listener> {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; Mind.get(app).reload(); Mind.get(app).db.clear()
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        val l = Listener(seg, { "" }, { VoicePrint() }, a); set(a, "listener", l); set(a, "ready", true); set(a, "running", true); return a to l
    }
    private val z = FloatArray(1600)
    private fun tone(hz: Double, seed: Int) = FloatArray(17600) { i -> if (i in 1600..15000) (0.3 * Math.sin(i * hz * (1 + 0.4 * Math.sin(i / 2300.0 + seed * 0.05)) * 6.283 / 16000) + 0.1 * Math.sin(i * hz * 3.1 * 6.283 / 16000)).toFloat() else 0f }
    private fun texts(v: View) = all(v).filter { it.isShown }.mapNotNull { (it as? TextView)?.text?.toString() }
    private fun last() = State.now.messages.last()

    @Test fun ensenarLlamados() {
        val (a, l) = service(); var said = ""; set(a, "ears", { _: FloatArray -> said }); State.update { copy(phase = Phase.WAITING) }
        val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); c.open("voz"); idle(); val w = c.window.decorView; shot(w, "l1-inicio")
        fun press(t: String) { all(w).first { it is Button && it.isShown && it.text.toString() == t }.performClick(); idle() }
        fun hear(t: String, x: FloatArray) { until("escucha") { l.capture != null }; said = t; val k = l.capture!!; l.capture = null; k(x); idle() }
        fun write(t: String) { all(w).filterIsInstance<EditText>().single().setText(t); press("Ahora lo digo") }
        write("hola"); assertTrue(texts(w).any { "Sumale mi nombre" in it }); write("Chau, Ada"); assertTrue(texts(w).any { "despedirme" in it }); write(""); assertTrue(texts(w).any { "Escribí primero" in it })
        write("¿Qué onda, hada?"); until("la muestra") { "«Qué onda, ADA»" in texts(w) && "Vez 1 de 4" in texts(w) }; shot(w, "l2-repite")
        // Lo que se transcribe mal igual sirve: ya sabe qué dice.
        for (i in 1..4) hear(if (i == 2) "Que onda Ada" else "Que anata", tone(200.0 + i, i)); until("aprendido") { a.calls()["Qué onda, ADA"] == 4 }; until("otro") { "Ya aprendí «Qué onda, ADA»" in texts(w) }; shot(w, "l3-listo")
        assertNotNull(Wake.called("Que anata")); assertNotNull(Wake.called("qué onda ada"))
        write("Computadora, atención"); hear("Computadora atención", tone(500.0, 1)); hear("con esta dora", tone(505.0, 2)); until("va por la 3") { "Vez 3 de 4" in texts(w) }
        // Dos alcanzan; uno solo se descarta, y decir «listo» también termina.
        press("Terminar acá"); assertEquals(mapOf("Qué onda, ADA" to 4, "Computadora, atención" to 2), a.calls()); assertNull(l.capture)
        write("Despertate, vieja"); hear("Despertate vieja", tone(300.0, 1)); hear("listo", tone(250.0, 1)); assertEquals(2, a.calls().size)
        assertTrue(Wake.summons("Computadora, atención")); assertEquals("", Wake.called("computadoras atención")?.command); assertNull(Wake.called("La computadora anda mal"))
        assertEquals(6, Store(app).loadPrint().size)
        all(w).first { it.contentDescription == "Quitar Computadora, atención" }.performClick(); idle(); assertEquals(setOf("Qué onda, ADA"), a.calls().keys); assertNull(Wake.called("Computadora, atención"))
        Folded.open += listOf("Para escucharte siempre", "Nombre y voz"); c.open("ajustes"); idle(); assertTrue(texts(c.window.decorView).any { "Me llamás con «Qué onda, ADA»" in it }); a.forgetCall("Qué onda, ADA"); assertEquals(0, Store(app).loadPrint().size)
    }

    @Test fun imagenesDeEjemplo() {
        val (a, _) = service(); Store(app).searchKey = "tvly-x"; MainActivity.visible = false; val m = Mind.get(app)
        a.onCommand("mostrame algo sobre la cancha de Boca", z); until("contesta") { !last().mine && last().links.isNotEmpty() }
        until("llegan las fotos") { last().images.isNotEmpty() }; assertTrue(last().images.all { m.photos.file(it) != null }); assertTrue(last().links.isNotEmpty()); assertSame(last(), State.now.reply)
        assertEquals(last().images, m.db.shown(1).single().images); println("FOTOS ${last().images.size}"); val n = File(System.getenv("MODO")!!).resolveSibling("fake3.log")
        until("vuelve") { State.now.phase == Phase.LISTENING }; a.onCommand("contame la historia de Boca", z); until("contesta") { last().links.isNotEmpty() && "historia" in State.now.messages[State.now.messages.size - 2].text }
        until("consulta") { n.readText().lines().count { "Le contestaron" in it } >= 2 }; Thread.sleep(300); idle(); assertTrue(last().images.isEmpty())
        // Sin enlaces no hay fotos ni consulta de más.
        until("vuelve") { State.now.phase == Phase.LISTENING }; val q = n.readText().lines().count { "Le contestaron" in it }; a.onCommand("contame un cuento", z); until("cuento") { !last().mine && last().links.isEmpty() && State.now.phase == Phase.LISTENING }; assertEquals(q, n.readText().lines().count { "Le contestaron" in it }); a.interrupt()
    }

    @Test fun charlaNueva() {
        val (a, _) = service(); MainActivity.visible = false; val m = Mind.get(app); fun back() = until("vuelve") { State.now.phase == Phase.LISTENING && !last().mine }
        State.update { copy(phase = Phase.WAITING, aloud = false) }
        a.onCalled(); until("saluda") { State.now.phase == Phase.LISTENING }; a.onHearing(); a.onCommand("contame de los ñoquis", z); back(); val one = m.db.chat
        // En la misma llamada sigue la misma charla, aunque la nombre o la interrumpa.
        a.onHearing(); a.onCommand("¿y con qué salsa?", z); back(); assertEquals(one, m.db.chat); assertEquals(4, State.now.messages.size)
        a.onStop(); a.onCalled(); until("saluda") { State.now.phase == Phase.LISTENING }; a.onHearing(); a.onCommand("¿y con tuco?", z); back(); assertEquals(one, m.db.chat)
        // Cuelga y la llama más tarde con otro tema.
        a.interrupt(); set(a, "hungUp", 0L - 10_000L); a.onCalled(); until("saluda") { State.now.phase == Phase.LISTENING }; assertEquals("todavía no pidió nada", one, m.db.chat)
        a.onHearing(); a.onCommand("contame de los perros", z); back(); val two = m.db.chat; assertNotEquals(one, two); assertEquals(listOf("contame de los perros"), State.now.messages.filter { it.mine }.map { it.text }); assertEquals(2, m.db.chats().size)
        // Con el pedido pegado al llamado también.
        a.interrupt(); set(a, "hungUp", 0L - 10_000L); a.onHearing(); a.onCommand("contame de los gatos", z); back(); assertEquals(3, m.db.chats().size)
        // Desde adentro de la app, o apagado, sigue en la que está abierta.
        val three = m.db.chat; a.interrupt(); set(a, "hungUp", 0L - 10_000L); MainActivity.visible = true; a.onHearing(); a.onCommand("contame más de los gatos", z); back(); assertEquals(three, m.db.chat)
        a.interrupt(); set(a, "hungUp", 0L - 10_000L); MainActivity.visible = false; Store(app).freshCalls = false; a.onHearing(); a.onCommand("contame otra de los gatos", z); back(); assertEquals(three, m.db.chat); Store(app).freshCalls = true; a.interrupt()
    }
}
