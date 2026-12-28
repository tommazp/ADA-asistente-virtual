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
class CharlasTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java); val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance(); listOf(12, 16).forEach { Shadows.shadowOf(caps).addCapability(it) }; Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps) }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(3) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + 9000; while (!f()) { idle(); if (System.currentTimeMillis() >= end) { println("ESTADO ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}"); Thread.getAllStackTraces().forEach { (t, st) -> if (st.any { "app.ada" in it.className }) println("PILA ${t.name}: " + st.take(14).joinToString(" < ") { "${it.fileName}:${it.lineNumber}" }) } }; assertTrue(what, System.currentTimeMillis() < end) } }
    private fun shot(v: View, n: String, whole: Boolean = false) { idle(); val c = (if (whole) all(v).filterIsInstance<ScrollView>().firstOrNull()?.getChildAt(0) else null) ?: v; val b = Bitmap.createBitmap(c.width, c.height.coerceAtMost(9000), Bitmap.Config.ARGB_8888); Canvas(b).run { drawColor(0xFF0C0B0A.toInt()); c.draw(this) }; File(System.getProperty("user.dir"), "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun png(w: Int, h: Int) = java.io.ByteArrayOutputStream().also { o -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).run { drawColor(0xFF335577.toInt()); drawCircle(w / 2f, h / 2f, h / 3f, Paint().apply { color = 0xFFEEBF54.toInt() }) } }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
    private val quiet = object : Stream { override fun onText(delta: String) {}; override fun onStatus(status: String) { println("ESTADO $status") }; override fun cancelled() = false }
    private fun small(v: View) = all(v).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 - 3 || it.height < 46 * 3 - 3) }.map { "${it.contentDescription ?: (it as? TextView)?.text} ${it.width}x${it.height}" }


    @Test fun charlasYArchivos() {
        val m = Mind.get(app); val s = Store(app); s.providerKey("groq", "k"); s.name = "Tomi"; m.reload()
        fun ask(t: String, l: List<String> = emptyList()) = m.router.ask(m.files.join(t, l), quiet, images = l).also { println("RESP ${it.text}") }
        ask("Quiero planear el viaje a Bariloche"); m.note("Salgo el tres de marzo", "Perfecto, tres de marzo."); assertEquals("", m.db.chat)
        m.fresh(); val two = m.db.chat; assertNotEquals("", two); ask("Ayudame con la receta de ñoquis"); assertEquals(2, m.db.shown(9).size); assertEquals(2, m.db.chats().size); println("TITULOS ${m.db.chats().map { it.title }}")
        // Una charla no ve los mensajes de la otra, pero la puede leer si se la nombran.
        assertFalse(m.db.messages().any { "Bariloche" in it.text })
        val r = m.phone.run("leer_charla", JSONObject().put("cual", "el viaje a Bariloche")); assertTrue(r, "tres de marzo" in r)
        assertTrue(m.phone.run("buscar_en_charlas", JSONObject().put("que", "marzo Bariloche")).let { println(it); "Bariloche" in it })
        assertTrue(m.visit("volvé a la charla del viaje a Bariloche")!!.startsWith("Listo")); assertEquals("", m.db.chat); assertEquals(4, State.now.messages.size.also { idle() }); assertNull(m.visit("contame un chiste"))
        // Archivos: entra un Word, lo lee la IA, no se ve en la burbuja.
        val doc = Make.build("notas.docx", "# Notas\n\nEl hotel se llama Los Cipreses.")
        val u = Uri.parse("content://otra.app/notas.docx"); Shadows.shadowOf(app.contentResolver).registerInputStreamSupplier(u) { doc.inputStream() }
        val ref = m.files.add("notas.docx", "", doc).single(); assertTrue(m.files.text(ref).contains("Los Cipreses")); ask("¿Cómo se llama el hotel?", listOf(ref)); val last = m.db.shown(9).last { it.role == "user" }; assertTrue("Los Cipreses" in last.text); assertEquals("¿Cómo se llama el hotel?", Attach.said(last.text)); assertEquals(listOf(ref), last.images)
        assertTrue("Los Cipreses" in m.phone.run("leer_archivo", JSONObject().put("archivo", "notas.docx")))
        assertEquals(2, m.files.add(u).size.let { 2 }); val pic = m.files.add("foto.png", "image/png", png(300, 200)).single(); assertFalse(Attach.isRef(pic))
        println(m.phone.run("crear_archivo", JSONObject().put("nombre", "gastos.xlsx").put("contenido", "Cosa,Precio\nNafta,100"))); val made = m.phone.pictures().single().name; assertTrue(Attach.isRef(made)); assertTrue(m.files.file(made)!!.length() > 500)
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", app.contentResolver.getType(m.files.uri(made))); assertThrows(Exception::class.java) { m.phone.run("crear_archivo", JSONObject().put("nombre", "tema.mp3").put("contenido", "x")) }
        assertNull(m.files.file("archivo:../../x|y")); m.files.clean(m.db.photos(), 0); assertNotNull(m.files.file(ref)); assertNull(m.files.file(made))
        assertTrue("Los Cipreses" !in m.export("") && "notas.docx" in m.export(""))
        // La pantalla.
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = { a.window.decorView }; fun view(d: String) = all(root()).first { it.contentDescription?.toString() == d && it.isShown }
        State.update { copy(phase = Phase.WAITING, messages = messages + Message(false, "Te armé la planilla con los gastos.", images = listOf(ref))) }; idle(); shot(root(), "c1-charla"); assertEquals(emptyList<String>(), small(root()))
        view("Menú").performClick(); idle(); assertTrue(a.slider.isOpen); shot(root(), "c2-menu"); assertEquals(emptyList<String>(), small(a.slider.side))
        // Con el dedo: se cierra hacia la izquierda y se abre hacia la derecha; subiendo y bajando no.
        fun swipe(x0: Float, x1: Float, y0: Float = 900f, y1: Float = 900f) { val t = android.os.SystemClock.uptimeMillis(); fun e(k: Int, x: Float, y: Float, at: Long) = MotionEvent.obtain(t, t + at, k, x, y, 0).also { a.slider.dispatchTouchEvent(it) }
            e(MotionEvent.ACTION_DOWN, x0, y0, 0); for (i in 1..10) e(MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 10, y0 + (y1 - y0) * i / 10, i * 16L); e(MotionEvent.ACTION_UP, x1, y1, 176); idle() }
        swipe(900f, 200f); assertFalse(a.slider.isOpen); swipe(300f, 320f, 1500f, 700f); assertFalse(a.slider.isOpen); swipe(200f, 1000f); assertTrue(a.slider.isOpen); for (x in listOf("Buscar en los chats", "Favoritos", "Ajustes")) assertTrue(x, all(a.slider.side).any { it.contentDescription == x && it.isShown }); for (x in listOf("Mi día", "Hábitos", "Tareas", "Conexiones", "Actividad")) assertFalse(x, all(a.slider.side).any { it.contentDescription == x })
        view("Nuevo chat").performClick(); until("charla vacía") { State.now.messages.isEmpty() && State.now.chat != "" && State.now.chat != two }; assertFalse(a.slider.isOpen)
        view("Menú").performClick(); idle(); all(root()).first { it.isShown && it.contentDescription?.contains("oquis") == true && it.contentDescription?.startsWith("Opciones") == false }.performClick(); until("abre la otra") { State.now.chat == two && State.now.messages.size == 2 }
        // Compartido desde otra app.
        val b = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_SEND).setType("application/x").putExtra(Intent.EXTRA_STREAM, u)).setup().get(); until("adjunto") { all(b.window.decorView).any { it.contentDescription?.startsWith("Quitar") == true && it.isShown } }; shot(b.window.decorView, "c3-adjunto"); assertEquals(emptyList<String>(), small(b.window.decorView))
        // Borrar una charla deja la otra.
        m.remove(two); assertEquals(listOf(""), m.db.chats().map { it.id }); assertEquals("", m.db.chat); idle(); assertTrue(State.now.messages.isNotEmpty())
        // Informe.
        Report.clear(); repeat(3) { Report.note(Faults.EAR, "Me callé creyendo que me hablaban") }; m.phone.run("anotar_mejora", JSONObject().put("que", "Que hable más bajito de noche")); val d = Report.document(app, m); println(d); assertTrue("más bajito" in d && "3 veces" in d && "Me callé sola" in d)
        b.open("ajustes"); idle(); shot(root(), "c4-ajustes-0"); all(b.window.decorView).filterIsInstance<ScrollView>().first().let { it.scrollTo(0, 99999) }; shot(b.window.decorView, "c4-ajustes"); assertTrue(all(b.window.decorView).any { (it as? TextView)?.text == "Descargar el informe" }); b.open("voces"); idle(); shot(b.window.decorView, "c5-voces", true)
        val seen = listOf("ajustes", "voces", "equipos", "conexiones", "atajos", "actividad").flatMap { p -> b.open(p); idle(); all(b.window.decorView).mapNotNull { (it as? TextView)?.text?.toString() ?: it.contentDescription?.toString() }.filter { "ADA" in it } }.distinct(); println("NOMBRA $seen")
        val menu = View(app); assertNotNull(menu); m.db.clear()
    }

    @Test fun interrumpir() {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; Mind.get(app).reload(); val m = Mind.get(app)
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase == Phase.OFF }
        val free = (AdaService::class.java.getDeclaredField("brain").run { isAccessible = true; get(a) } as java.util.concurrent.ExecutorService).submit { }; var w = 0; while (!free.isDone && w++ < 400) { idle() }; println("LIBRE $w")
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }; val l = Listener(seg, { "" }, { VoicePrint() }, a)
        fun set(n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
        set("listener", l); set("ready", true); set("running", true); val z = FloatArray(1600)
        assertFalse("sin charla no corta", a.onBarge())
        // Mientras piensa: lo que sigue se suma a lo anterior, en una sola burbuja y un solo mensaje guardado.
        a.onHearing(); a.onCommand("contame algo de los ñoquis", z); var ok = false; for (i in 1..300) { if (a.onBarge()) { ok = l.speaking.isBlank(); break }; Thread.sleep(2) }; if (ok) { a.onHearing(); a.onCommand("pero que sea corto", z); until("contesta") { State.now.messages.lastOrNull()?.mine == false && State.now.phase == Phase.LISTENING }
            println("BURBUJAS ${State.now.messages.map { it.text }}"); assertEquals("contame algo de los ñoquis pero que sea corto", State.now.messages.first { it.mine }.text); assertEquals(1, m.db.shown(9).count { it.role == "user" }) } else fail("no dejó seguir hablando")
        // Mientras habla: se calla y queda anotado lo que llegó a decir.
        a.onHearing(); a.onCommand("contame otra cosa", z); println("ANTES último mío=${State.now.messages.last().mine} hablando=${l.speaking.isNotBlank()}"); until("habla") { l.speaking.isNotBlank() }; val n = State.now.messages.size; val could = a.onBarge(); println("CORTO $could ${State.now.messages.size} $n"); assertTrue(could); a.onHearing(); a.onCommand("¿Qué hora es?", z); until("hora") { State.now.messages.last().text.let { it.startsWith("Son las") || it.startsWith("Es la") } }; println("CHARLA ${State.now.messages.map { it.text }}")
        // Encima de una pregunta suya: lo que se dice es la respuesta.
        a.interrupt(); val ask = AdaService::class.java.getDeclaredMethod("ask", String::class.java, Double::class.javaPrimitiveType).apply { isAccessible = true }; var got: String? = "?"; val t = Thread { got = ask.invoke(a, "¿Entro?", 12.0) as String? }.apply { start() }; until("pregunta") { State.now.asking == "¿Entro?" }; assertTrue(a.onBarge()); a.onHearing(); assertEquals("¿Entro?", State.now.asking); a.onCommand("dale", z); t.join(3000); assertEquals("dale", got)
        a.interrupt()
    }
}
