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
/** De la 2.2: mirar la pantalla a pedido y despedirse de cualquier manera. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos2Test {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText(""); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(2) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!f()) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}") } }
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
    private lateinit var asst: AssistantService
    private val log get() = File(System.getenv("MODO")!!).resolveSibling("fake3.log").readText()
    private fun assistant() { asst = Robolectric.buildService(AssistantService::class.java).create().get(); Store(app).on = false; asst.onReady(); assertSame(asst, Eyes.service); Store(app).providerKey("gemini", "x"); Mind.get(app).reload() }
    private fun bundle() = org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowVoiceInteractionService>(asst).let { s -> s.lastSessionBundle }
    private fun screen(color: Int = 0xFFEEEEEE.toInt()) = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }
    /** Hace de Android: abre la sesión y entrega lo que se ve. */
    private fun give(old: Long, b: Bitmap?, s: android.app.assist.AssistStructure? = null, flags: Int = 3): Long {
        until("pide la pantalla") { (bundle()?.getLong(Eyes.LOOK) ?: 0L).let { it != 0L && it != old } }; val id = bundle()!!.getLong(Eyes.LOOK)
        val v = android.service.voice.VoiceInteractionSession(app); val seven = android.service.voice.VoiceInteractionSession.SHOW_WITH_ASSIST or android.service.voice.VoiceInteractionSession.SHOW_WITH_SCREENSHOT
        assertFalse("otro pedido no entra", Eyes.shown(v, id + 1, seven)); assertTrue(Eyes.shown(v, id, if (flags == 3) seven else flags))
        if (flags == 3) { Eyes.words(s); Eyes.picture(b) }; return id
    }
    private fun last() = State.now.messages.lastOrNull() ?: Message(true, "")
    private fun back() = until("vuelve") { State.now.phase == Phase.LISTENING }

    @Test fun miraLaPantalla() {
        val (a, _) = service(); assistant(); MainActivity.visible = false; val m = Mind.get(app)
        // La primera vez pide permiso; si no, no mira.
        a.onCommand("explicame lo que muestra la pantalla", z); until("pregunta") { State.now.asking?.contains("¿Me dejás") == true && State.now.phase == Phase.LISTENING }
        a.onCommand("no", z); until("respeta") { last().text == "Dale, no miro nada." }; assertFalse(Store(app).mayLook); assertNull(bundle()); back()
        a.onCommand("explicame esta imagen", z); until("pregunta otra vez") { State.now.asking != null && State.now.phase == Phase.LISTENING }; a.onCommand("sí, dale", z)
        var id = give(0, screen()); until("contesta") { !last().mine && "gemini" in last().text }; assertTrue(Store(app).mayLook); back()
        val mine = State.now.messages.last { it.mine }; assertEquals("explicame esta imagen", mine.text); assertEquals(1, mine.images.size); assertNotNull(m.photos.file(mine.images[0]))
        println(log.lines().last { "GEMINI" in it }); assertTrue("IMAGENES=1" in log.lines().last { "GEMINI" in it })
        val kept = m.db.messages(); assertTrue(kept.any { it.text == "explicame esta imagen" }); assertFalse("lo leído no se guarda", kept.any { "en este momento" in it.text })
        // Ya con permiso no vuelve a preguntar. Una app protegida llega negra.
        a.onCommand("¿qué dice acá?", z); id = give(id, screen(Color.BLACK)); until("negra") { "no deja que se vea" in last().text }; back()
        // El permiso de Android apagado.
        a.onCommand("leeme esto", z); id = give(id, null, flags = 0); until("apagado") { "Android no me deja" in last().text }; back()
        // Como herramienta de la IA: con el pedido de la persona, y si no, pregunta.
        m.phone.fresh("¿y esto qué onda?"); var r = ""; val th = Thread { r = m.phone.run("mirar_pantalla", org.json.JSONObject()) }.apply { start() }; id = give(id, screen()); th.join(5000); assertTrue(r, "La imagen es la pantalla" in r); assertTrue(m.phone.pictures().single().look)
        m.phone.fresh("contame un chiste"); m.phone.fresh("contame otro chiste"); m.phone.consent = { q -> assertTrue(q, "¿Miro" in q); "no" }; assertThrows(NoLook::class.java) { m.phone.run("mirar_pantalla", org.json.JSONObject()) }
        // Sin ser la asistente explica qué falta.
        Eyes.service = null; a.onCommand("¿qué hay en la pantalla?", z); until("falta") { "ser la asistente" in last().text }
        // La captura dura un día aunque la charla quede.
        val f = m.photos.file(mine.images[0])!!; m.photos.forgetScreens(); assertTrue(f.exists()); File(f.path + ".txt").setLastModified(1000); m.photos.forgetScreens(); assertFalse(f.exists()); assertNull(m.photos.bitmap("${java.util.UUID.randomUUID()}.jpg", 100))
        a.interrupt()
    }
    /** Compartida, mira cada vez que le hablan, sin preguntar de nuevo; al cortar se apaga sola. Y silenciarse es por esa charla. */
    @Test fun compartida() {
        val (a, _) = service(); assistant(); MainActivity.visible = false; val m = Mind.get(app); Store(app).shareCalls = false
        a.onCalled(); back(); assertFalse(State.now.sharing); assertTrue(a.share(true)); assertTrue(State.now.sharing && State.now.low); assertNull("prenderla no saca fotos", bundle())
        a.onCommand("contame algo de esto", z); var id = give(0, screen()); until("contesta") { !last().mine && "gemini" in last().text }; assertTrue("IMAGENES=1" in log.lines().last { "GEMINI" in it }); assertNull("no vuelve a preguntar", State.now.asking); back()
        // Una app protegida no la traba: contesta igual, sin la foto.
        val n = State.now.messages.size; a.onCommand("contame otra cosa", z); id = give(id, screen(Color.BLACK)); until("contesta igual") { State.now.messages.size >= n + 2 && !last().mine }; assertFalse(last().text, "no deja que se vea" in last().text); back()
        a.onCommand("no mires más mi pantalla", z); until("deja") { last().text == "Listo, ya no miro." }; assertFalse(State.now.sharing); back()
        a.onCommand("compartí siempre la pantalla cuando te llame", z); until("siempre") { Store(app).shareCalls }; a.interrupt(); idle(); assertFalse("al cortar se apaga", State.now.sharing)
        a.onCalled(); until("de entrada") { State.now.sharing }; back(); a.onCommand("mutedo", z); until("muda") { State.now.muted }; assertEquals(Phase.LISTENING, State.now.phase); a.interrupt(); idle(); assertFalse("vuelve a oír al cortar", State.now.muted); Store(app).shareCalls = false
    }
    @Test fun leeSinContrasenas() {
        val c = Robolectric.buildActivity(Activity::class.java).create().get()
        c.setContentView(LinearLayout(c).apply { addView(TextView(c).apply { text = "Total a pagar $ 1200" }); addView(EditText(c).apply { inputType = 0x81; setText("clave-secreta") }); addView(TextView(c).apply { text = "oculto"; visibility = View.GONE }); addView(ImageView(c).apply { contentDescription = "Foto de un perro" }) })
        Shadows.shadowOf(c); val w = c.window.decorView; w.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)); w.layout(0, 0, 1000, 2000)
        val node = Class.forName("android.app.assist.AssistStructure\$ViewNode").getDeclaredConstructor().apply { isAccessible = true }
        assertTrue(Eyes.secret(0x81)); assertTrue(Eyes.secret(0x12)); assertTrue(Eyes.secret(0x91)); assertFalse(Eyes.secret(1)); assertFalse(Eyes.secret(0)); assertNotNull(node.newInstance())
    }
    @Test fun cualquierDespedidaCierra() {
        val (a, _) = service(); MainActivity.visible = false
        for (s in listOf("Chau ADA", "Muchas gracias ADA, nos vemos", "Cerrate ADA", "Hasta luego")) {
            a.onCalled(); until("escucha") { State.now.phase == Phase.LISTENING }; a.onCommand(s, z); until("se despide: $s") { State.now.phase == Phase.SPEAKING }; until("cierra: $s") { State.now.phase == Phase.WAITING }
        }
        // «Buenas noches» al llegar es un saludo; en medio de la charla, cierra.
        a.onCalled(); until("escucha") { State.now.phase == Phase.LISTENING }; a.onCommand("buenas noches", z); until("saluda") { !last().mine && "contesta" in last().text }; back()
        a.onCommand("buenas noches", z); until("cierra") { State.now.phase == Phase.WAITING }
    }
}
