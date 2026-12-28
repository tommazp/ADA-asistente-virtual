package app.ada.movil

import android.content.Context
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.llm.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
import java.security.*
import javax.crypto.*

/** Robolectric no trae el Keystore de Android: este de mentira guarda la clave en memoria. */
class FakeKs : KeyStoreSpi() {
    companion object { val keys = HashMap<String, Key>() }
    override fun engineGetKey(a: String, p: CharArray?) = keys[a]
    override fun engineGetCertificateChain(a: String?) = null; override fun engineGetCertificate(a: String?) = null; override fun engineGetCreationDate(a: String?) = null
    override fun engineSetKeyEntry(a: String, k: Key, p: CharArray?, c: Array<out java.security.cert.Certificate>?) { keys[a] = k }
    override fun engineSetKeyEntry(a: String?, k: ByteArray?, c: Array<out java.security.cert.Certificate>?) {}; override fun engineSetCertificateEntry(a: String?, c: java.security.cert.Certificate?) {}
    override fun engineDeleteEntry(a: String) { keys.remove(a) }; override fun engineAliases() = java.util.Collections.enumeration(keys.keys); override fun engineContainsAlias(a: String) = a in keys
    override fun engineSize() = keys.size; override fun engineIsKeyEntry(a: String) = a in keys; override fun engineIsCertificateEntry(a: String?) = false; override fun engineGetCertificateAlias(c: java.security.cert.Certificate?) = null
    override fun engineStore(s: java.io.OutputStream?, p: CharArray?) {}; override fun engineLoad(s: java.io.InputStream?, p: CharArray?) {}
}
class FakeGen : KeyGeneratorSpi() {
    override fun engineInit(r: SecureRandom?) {}; override fun engineInit(p: java.security.spec.AlgorithmParameterSpec?, r: SecureRandom?) {}; override fun engineInit(k: Int, r: SecureRandom?) {}
    override fun engineGenerateKey(): SecretKey = KeyGenerator.getInstance("AES").run { init(256); generateKey() }.also { FakeKs.keys["ada"] = it }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi")
class UiTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); Mind::class.java.getDeclaredField("one").apply { isAccessible = true }.set(null, null); if (Security.getProvider("AndroidKeyStore") == null) Security.addProvider(object : java.security.Provider("AndroidKeyStore", 1.0, "") { init { put("KeyStore.AndroidKeyStore", FakeKs::class.java.name); put("KeyGenerator.AES", FakeGen::class.java.name) } }) }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun shot(v: View, n: String) { val c = all(v).filterIsInstance<ScrollView>().firstOrNull()?.getChildAt(0) ?: v; val b = Bitmap.createBitmap(c.width, c.height.coerceAtMost(9000), Bitmap.Config.ARGB_8888); val k = Canvas(b); k.drawColor(0xFF14120C.toInt()); c.draw(k); File(System.getProperty("user.dir"), "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun idle() = org.robolectric.shadows.ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS)

    @Test fun baseLocal() {
        val db = HistoryDb(app); val t = System.currentTimeMillis()
        val m = listOf(Msg("user", "hola", t), Msg("assistant", "", t + 1, listOf(Call("c", "volumen", "{}", "{\"g\":1}")), provider = "gemini|x"), Msg("tool", "ok", t + 2, callId = "c"), Msg("assistant", "Listo", t + 3))
        db.add(m); db.insert(m, true); assertEquals(m.map { it.id }, HistoryDb(app).messages().map { it.id }); assertEquals("{\"g\":1}", db.messages()[1].calls[0].extra)
        assertEquals(listOf("hola", "Listo"), db.shown(5).map { it.text }); assertEquals(4, db.toUpload(9).size); db.uploaded(m.take(3).map { it.id }); assertEquals(1, db.toUpload(9).size)
        db.summarize(Summary("r", t + 2)); assertEquals(1, db.messages().size); assertEquals(1, db.summariesToUpload().size); db.summaryUploaded(db.summary()!!); assertTrue(db.summariesToUpload().isEmpty()); assertEquals(2, db.shown(5).size)
        db.uploadAgain(); assertEquals(4, db.toUpload(9).size); db.clear(); assertTrue(db.messages().isEmpty() && db.summary() == null)
    }

    @Test fun ajustes() {
        val s = Store(app); val c = Robolectric.buildActivity(MainActivity::class.java).setup(); val a = c.get(); idle()
        val root = { a.window.decorView }
        fun texts() = all(root()).filterIsInstance<TextView>()
        assertTrue("sin claves abre Ajustes", texts().any { it.text == "Inteligencias artificiales" }); shot(root(), "ajustes1")
        fun tap(label: String) { all(root()).first { it.contentDescription?.startsWith(label) == true && it.hasOnClickListeners() }.performClick(); idle() }
        tap("Groq."); val key = all(root()).filterIsInstance<EditText>().first { it.contentDescription == "Clave de Groq" }; key.setText("clave-de-prueba-123")
        shot(root(), "ajustes2"); tap("Gemini.")
        assertEquals("cerrar la tarjeta guarda la clave", "clave-de-prueba-123", s.providerKey("groq")); assertTrue(Mind.get(app).usable("groq"))
        assertFalse("cifrada en el teléfono", app.getSharedPreferences("ada", 0).all.values.any { "clave-de-prueba" in it.toString() })
        tap("Gemini."); assertEquals(listOf("gemini", "groq", "cloudflare", "nvidia", "openrouter", "claude"), s.order)
        // Arrastra Groq arriba de todo.
        val h = all(root()).first { it.contentDescription?.startsWith("Mover Groq") == true }
        val t = 1000L; fun ev(k: Int, y: Float) = MotionEvent.obtain(t, t, k, 10f, y, 0).also { h.dispatchTouchEvent(it) }
        ev(MotionEvent.ACTION_DOWN, 500f); ev(MotionEvent.ACTION_MOVE, 500f - (h.parent.parent as View).height * 1.1f); ev(MotionEvent.ACTION_UP, 0f); idle()
        assertEquals(listOf("groq", "gemini", "cloudflare", "nvidia", "openrouter", "claude"), s.order)
        all(root()).filterIsInstance<Switch>().first { it.contentDescription == "Evitar proveedores que entrenan con mis datos" }.performClick(); idle(); assertTrue(s.avoidTraining)
        Mind.get(app).cooldowns.block("groq", Kind.AUTH, Cooldowns.FOREVER); assertEquals("Revisar clave.", Mind.get(app).status("groq"))
        all(root()).filterIsInstance<Switch>().first { it.contentDescription == "Guardar una copia en mi Supabase" }.performClick(); idle(); shot(root(), "ajustes3")
        assertTrue(all(root()).filterIsInstance<EditText>().any { it.contentDescription == "Dirección del proyecto" })
        assertEquals("Son las", Mind.get(app).offline("qué hora es")!!.take(7).replace("Es la 1", "Son las"))
    }
}
