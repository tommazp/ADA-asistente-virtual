package app.ada.movil
import android.content.*
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.llm.*
import app.ada.movil.core.Setup
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConnTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { UiTest().up() }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle(n: Int = 3) { repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); Canvas(b).let { it.drawColor(0xFF0C0B0A.toInt()); v.draw(it) }; File(System.getProperty("user.dir"), "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun until(f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!f() && System.currentTimeMillis() < e) { Thread.sleep(50); idle(1) }; assertTrue(f()) }
    private fun small(v: View) = all(v).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 - 3 || it.height < 46 * 3 - 3) }.map { "${it.contentDescription} ${(it as? TextView)?.text} ${it.width}x${it.height}" }
    @Test fun modelosYConexiones() {
        File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099")
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val s = Store(app); s.providerKey("groq", "clave-groq-123"); s.providerKey("nvidia", "clave-nv-123"); s.providerKey("claude", "clave-cl-123"); val m = Mind.get(app); m.reload()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = { a.window.decorView }; State.update { copy(phase = Phase.WAITING, messages = emptyList()) }; idle()
        fun dlg() = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!
        fun has(v: View, d: String) = all(v).first { it.contentDescription?.toString()?.startsWith(d) == true }
        fun text(v: View, d: String) = all(v).filterIsInstance<TextView>().first { it.text.toString() == d }
        shot(root(), "p1-chat"); assertEquals(emptyList<String>(), small(root()))
        has(root(), "Elegir modelo").performClick(); shot(dlg().window!!.decorView, "p2-modelos"); assertEquals(emptyList<String>(), small(dlg().window!!.decorView))
        has(dlg().window!!.decorView, "Nemotron 3 Ultra").performClick(); idle(); assertEquals("nvidia|nvidia/nemotron-3-ultra-550b-a55b", s.chosen); assertFalse(dlg().isShowing)
        has(root(), "Elegir modelo. Ahora: Nemotron 3 Ultra").performClick(); idle(); has(dlg().window!!.decorView, "Esfuerzo").performClick(); shot(dlg().window!!.decorView, "p3-esfuerzo")
        has(dlg().window!!.decorView, "Alto").performClick(); idle(); assertEquals(Effort.HIGH, s.effort); shot(root(), "p4-elegido"); has(root(), "Elegir modelo. Ahora: Nemotron 3 Ultra  Alto")
        assertEquals("Listo, ahora uso Claude Sonnet 5.6, con esfuerzo medio.", m.setup(Setup.parse("Cambiá el modelo a Sonnet con esfuerzo medio")!!)); assertEquals("claude-sonnet-5-6", s.model)
        assertTrue("falta conectar" in m.setup(Setup.parse("usá Gemini")!!)!!); assertEquals("Listo, ahora elijo yo el modelo, con esfuerzo medio.", m.setup(Setup.parse("usá el automático")!!)); assertNull(m.chosen())
        // Quitar la clave del elegido: vuelve a elegir ella.
        m.choose(m.models().first { it.provider == "groq" }); assertNotNull(m.chosen()); s.off = setOf("groq"); m.reload(); assertNull(m.chosen()); s.off = emptySet(); m.reload(); m.choose(null)

        has(root(), "Conexiones").performClick(); shot(root(), "p5-conexiones"); assertEquals(emptyList<String>(), small(root()))
        val sc = all(root()).filterIsInstance<ScrollView>().first(); sc.scrollTo(0, 99999); shot(root(), "p6-conexiones2"); sc.scrollTo(0, 0)
        has(root(), "Gemini.").performClick(); shot(dlg().window!!.decorView, "p7-gemini")
        val clip = a.getSystemService(ClipboardManager::class.java); val key = "AQ.pruebaPRUEBA1234567890abcdefgh"
        clip.setPrimaryClip(ClipData.newPlainText("x", "nvapi-a1B2c3D4e5F6g7H8i9J0k1L2")); val d = dlg().window!!.decorView; text(d, "Pegar y conectar").performClick(); idle(); assertTrue(all(d).filterIsInstance<TextView>().any { "es de NVIDIA" in it.text }); assertFalse(m.has("gemini"))
        clip.setPrimaryClip(ClipData.newPlainText("x", "Tu clave: $key ")); text(d, "Pegar y conectar").performClick(); until { all(d).filterIsInstance<TextView>().any { it.text.toString() == "Listo, conecté Gemini." } }; shot(d, "p8-listo"); assertEquals(key, s.providerKey("gemini")); dlg().dismiss()

        // Una clave en la charla: se guarda, y no sale a ningún lado.
        has(root(), "Chat").performClick(); idle(); Shadows.shadowOf(app).clearStartedServices()
        fun write(t: String) { all(root()).filterIsInstance<EditText>().single().setText(t); has(root(), "Enviar").performClick(); idle() }
        val k2 = "sk-or-v1-a1B2c3D4e5F6g7H8i9J0k1L2m3N4"; write("mi clave es $k2"); until { State.now.messages.any { it.text == "Listo, conecté OpenRouter." } }
        assertEquals(k2, s.providerKey("openrouter")); assertTrue(State.now.messages.none { "a1B2c3" in it.text }); assertNull(Shadows.shadowOf(app).nextStartedService); assertTrue(m.db.shown(20).none { "a1B2c3" in it.text })
        assertFalse(app.getSharedPreferences("ada", 0).all.values.any { "a1B2c3" in it.toString() || key in it.toString() }); shot(root(), "p9-clave")
        write("sb_secret_a1B2c3D4e5F6"); assertTrue(State.now.messages.last().error)
        // Una clave mala no pisa la buena.
        File(System.getenv("MODO")).writeText("openrouter=401"); val (ok, why) = Connections(app, s, m).connect("openrouter", "sk-or-otra-clave-mala"); File(System.getenv("MODO")).writeText(""); assertFalse(ok); assertTrue(why, "no la guardé" in why); assertEquals(k2, s.providerKey("openrouter")); assertTrue(m.usable("openrouter")); assertNull(m.cooldowns.get("openrouter"))
        write("a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6"); shot(dlg().window!!.decorView, "p10-dequees"); assertNull(Shadows.shadowOf(app).nextStartedService); dlg().dismiss()
        write("conectar YouTube"); shot(dlg().window!!.decorView, "p11-youtube"); dlg().dismiss()
        write("Hola"); assertEquals("say", generateSequence { Shadows.shadowOf(app).nextStartedService }.last().action)
        // Lo que se abre al pedirlo en voz alta.
        Robolectric.buildActivity(MainActivity::class.java, Intent(MainActivity.CONNECT).putExtra("id", "nvidia")).setup(); idle(); assertTrue(all(dlg().window!!.decorView).filterIsInstance<TextView>().any { it.text.toString() == "NVIDIA (Nemotron)" }); shot(dlg().window!!.decorView, "p12-nvidia")
    }
}
