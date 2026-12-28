package app.ada.movil
import android.content.*
import android.graphics.*
import android.net.Uri
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import app.ada.movil.core.llm.*
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java); val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance(); listOf(12, 16).forEach { Shadows.shadowOf(caps).addCapability(it) }; Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps) }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(3) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + 9000; while (!f()) { idle(); assertTrue(what, System.currentTimeMillis() < end) } }
    private fun shot(v: View, n: String, whole: Boolean = false) { idle(); val c = (if (whole) all(v).filterIsInstance<ScrollView>().firstOrNull()?.getChildAt(0) else null) ?: v; val b = Bitmap.createBitmap(c.width, c.height.coerceAtMost(9000), Bitmap.Config.ARGB_8888); Canvas(b).run { drawColor(0xFF0C0B0A.toInt()); c.draw(this) }; File(System.getProperty("user.dir"), "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun png(w: Int, h: Int) = java.io.ByteArrayOutputStream().also { o -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).run { drawColor(0xFF335577.toInt()); drawCircle(w / 2f, h / 2f, h / 3f, Paint().apply { color = 0xFFEEBF54.toInt() }) } }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
    private val quiet = object : Stream { override fun onText(delta: String) {}; override fun onStatus(status: String) { println("ESTADO $status") }; override fun cancelled() = false }
    private fun small(v: View) = all(v).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 - 3 || it.height < 46 * 3 - 3) }.map { "${it.contentDescription ?: (it as? TextView)?.text} ${it.width}x${it.height}" }

    @Test fun imagenes() {
        val m = Mind.get(app); val s = Store(app); listOf("gemini", "groq").forEach { s.providerKey(it, "k") }; s.searchKey = "t"; m.reload()
        val n = m.photos.add(png(3000, 2000))!!; val b = BitmapFactory.decodeFile(m.photos.file(n)!!.path); assertEquals(1280, maxOf(b.width, b.height)); assertNull(m.photos.add("no soy".toByteArray())); assertNull(m.photos.file("../x")); assertEquals(0xFF, m.photos.file(n)!!.readBytes()[0].toInt() and 255)
        val r = m.router.ask("¿qué es?", quiet, images = listOf(n)); println("ADA: ${r.text}"); assertEquals(listOf(n), m.db.shown(9)[0].images)
        val g = m.router.ask("mostrame el glaciar", quiet); println("ADA: ${g.text} ${g.images}"); assertEquals(3, g.images.size); assertTrue(m.db.shown(9).last().images == g.images); assertEquals("Glaciar de frente", m.photos.origin(g.images[0]).second)
        m.photos.clean(m.db.photos(), 0); assertNotNull("las de la charla quedan", m.photos.file(g.images[2]))
        // Desde otra app: Compartir → ADA.
        val u = Uri.parse("content://otra.app/foto"); Shadows.shadowOf(app.contentResolver).registerInputStreamSupplier(u) { png(800, 900).inputStream() }
        val c = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u)).setup(); val a = c.get(); val root = { a.window.decorView }
        State.add(Message(true, "¿Qué es esto?", images = listOf(n))); State.add(Message(false, "Un círculo dorado sobre azul. ¿Es el logo de algo tuyo?")); State.add(Message(true, "Mostrame el glaciar Perito Moreno")); State.add(Message(false, "Ahí lo tenés: el frente, las pasarelas y los témpanos.", images = g.images))
        until("vista previa") { all(root()).any { it.contentDescription == "Imagen 1 para mandar" } }; idle(); shot(root(), "m1-charla"); assertEquals(emptyList<String>(), small(root()))
        Shadows.shadowOf(app).clearStartedServices(); all(root()).first { it.contentDescription == "Enviar" }.performClick(); idle(); val i = generateSequence { Shadows.shadowOf(app).nextStartedService }.first { it.action == "say" }; assertEquals(1, i.getStringArrayListExtra("images")!!.size); assertFalse(all(root()).any { it.contentDescription == "Imagen 1 para mandar" })
        all(root()).first { it.contentDescription == "Ver imagen: Glaciar de frente" }.performClick(); idle(); shot(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "m2-visor"); org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss()
        all(root()).first { it.contentDescription == "Archivos, imágenes y atajos" }.performClick(); idle(); shot(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "m3-hoja"); org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss()
        s.voiceKey = "v"; a.open("voces"); idle(); shot(root(), "m4-voces"); shot(root(), "m4-voces-todo", true); assertEquals(emptyList<String>(), small(root()))
        m.forgetChat(); until("borra las fotos") { m.photos.file(n) == null }
    }

    @Test fun personalidad() {
        val m = Mind.get(app); val s = Store(app); s.providerKey("groq", "k"); m.reload(); val t = System.currentTimeMillis() - 100_000
        m.db.add((0..15).map { Msg(if (it % 2 == 0) "user" else "assistant", if (it == 0) "Me voy a Bariloche en marzo" else "charla $it", t + it) })
        m.learn(); println("VINCULO ${s.bond} / ${s.memories}"); assertTrue("irónica" in s.bond); assertEquals(listOf("Toma el café frío."), s.memories); val until = s.bondUntil; m.learn(); assertEquals("no repite sin charla nueva", until, s.bondUntil)
        assertTrue("marzo" in m.phone.run("buscar_en_charlas", JSONObject().put("que", "viaje a Bariloche"))); assertTrue(m.phone.definitions().toString().let { "mostrar_imagenes" in it && "usar_equipo" !in it })
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); a.open("ajustes"); idle(); shot(a.window.decorView, "m5-ajustes", true)
    }

    @Test fun equipos() {
        val m = Mind.get(app); val s = Store(app); s.providerKey("groq", "k"); m.reload(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = { a.window.decorView }
        a.open("equipos"); idle(); shot(root(), "m6-equipos-sin-cuenta", true); all(root()).filterIsInstance<Button>().first { it.text == "Copiar el SQL" }.performClick(); assertTrue("create table" in app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text)
        s.cloudUrl = "https://abcd.supabase.co"; s.cloudKey = "pub"; println(m.sync.login("a@b.c", "clave12345", false)); assertTrue(m.sync.signedIn()); a.open("equipos"); idle(); shot(root(), "m7-equipos-codigo")
        s.deviceCode = "ABCD-EFGH-JKMN-PQRS-TVWX-YZ01"; a.open("equipos"); until("aparece la compu") { all(root()).any { it.contentDescription == "Notebook, conectado" } }; shot(root(), "m8-equipos", true); shot(root(), "m8-equipos-pantalla"); assertEquals(emptyList<String>(), small(root()))
        assertEquals(listOf("Notebook"), s.deviceNames); assertTrue("usar_equipo" in m.phone.definitions().toString())
        println(m.phone.device("estado", "", -1, -1, "compu", true)); println(m.phone.device("buscar", "zzz", -1, -1, "", false)); assertTrue(assertThrows(Exception::class.java) { m.phone.device("pantalla", "", -1, -1, "notebook", true) }.message!!.contains("desactivado"))
        var asked = ""; m.phone.consent = { asked = it; "no" }; assertTrue(assertThrows(Exception::class.java) { m.phone.device("comando", "echo hola", -1, -1, "", false) }.message!!.contains("dijo que no")); assertEquals("¿Ejecuto en Notebook: echo hola?", asked)
        m.phone.consent = { "sí" }; assertEquals("hola", m.phone.device("comando", "echo hola", -1, -1, "", false)); s.devicesFree = true; m.phone.consent = { fail("no tenía que preguntar"); null }; assertEquals("hola", m.phone.device("comando", "echo hola", -1, -1, "Notebook", false))
        assertTrue("No hay ningún equipo" in assertThrows(Exception::class.java) { m.phone.device("estado", "", -1, -1, "heladera", true) }.message!!)
        all(root()).first { it.contentDescription == "Notebook, conectado" }.performClick(); idle(); val d = org.robolectric.shadows.ShadowDialog.getLatestDialog(); all(d.window!!.decorView).filterIsInstance<Button>().first { it.text == "Cómo está" }.performClick(); until("contesta") { all(d.window!!.decorView).filterIsInstance<TextView>().any { it.text.startsWith("Linux.") } }; shot(d.window!!.decorView, "m9-control"); d.dismiss()
        // Este teléfono también se deja manejar, si se activa.
        s.deviceOpen = true; val ag = Agent(app, s, m); ag.check(); until("se anota") { m.remote.devices().any { it.id == s.deviceId } }
        val me = m.remote.devices().first { it.id == s.deviceId }; val r = m.remote.order(me, "volumen", JSONObject().put("dato", "40")); println("TELEFONO ${r.ok} ${r.text}"); assertTrue(r.ok); val x = m.remote.order(me, "comando", JSONObject().put("dato", "x")); assertFalse(x.ok); assertEquals("Este teléfono no acepta eso.", x.text); ag.stop()
        // Lo que manda la compu queda en Descargas.
        println(m.phone.device("traer", "/etc/hostname", -1, -1, "", true))
    }
}
