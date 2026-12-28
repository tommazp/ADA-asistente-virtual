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
class Voz19Test {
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


    @Test fun corteYRetomada() {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; Mind.get(app).reload(); val m = Mind.get(app); m.db.clear(); m.db.chat = ""
        // La base: lo que oyó y lo que quedó escrito.
        m.note("hola", "Primera parte. Segunda parte."); m.db.cut("", "Primera… [acá me interrumpió]"); assertEquals("Primera… [acá me interrumpió]", m.db.messages().last().text); assertEquals("Primera parte. Segunda parte.", m.db.shown(5).last().text); m.db.cut("", null); assertEquals("Primera parte. Segunda parte.", m.db.messages().last().text)
        // La voz dice hasta dónde llegó.
        val v = Voice(app, s) { println("PROBLEMA $it") }; val id = v.open(); val lines = listOf("Esta es la primera frase de todas.", "Esta es la segunda y es un poco más larga.", "Y esta es la tercera."); lines.forEach(v::say); Thread.sleep(30); v.stop(); v.awaitSilence()
        val c = v.cut(id)!!; println("OIDO «${c.said}» QUEDA ${c.left}"); assertTrue(c.left.isNotEmpty() && lines.containsAll(c.left)); assertTrue(lines.joinToString(" ").startsWith(c.said))
        val again = v.open(); v.say("Una sola."); v.awaitSilence(); v.stop(); assertTrue(v.cut(again)!!.left.isEmpty()); assertEquals("Una sola.", v.cut(again)!!.said)
        // La del teléfono, sin nada instalado, no se cuelga.
        s.voice = "tel:"; v.say("Con la del teléfono."); val t0 = System.currentTimeMillis(); val done = Thread { v.awaitSilence() }.apply { start() }; while (done.isAlive && System.currentTimeMillis() - t0 < 30_000) idle(); assertFalse(done.isAlive); println("TELEFONO ${System.currentTimeMillis() - t0} ms"); v.close(); s.voice = "v1"
    }
    @Test fun siNoEraNadieSigue() {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; Mind.get(app).reload(); val m = Mind.get(app)
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase == Phase.OFF }
        val free = (AdaService::class.java.getDeclaredField("brain").run { isAccessible = true; get(a) } as java.util.concurrent.ExecutorService).submit { }; var w = 0; while (!free.isDone && w++ < 400) idle()
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }; val l = Listener(seg, { "" }, { VoicePrint() }, a)
        fun set(n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
        set("listener", l); set("ready", true); set("running", true); set("left", listOf("Esto quedó sin decir.", "Y esto también."))
        a.onFalseBarge(); a.onSilence(); assertEquals(Phase.SPEAKING, State.now.phase); assertEquals("Esto quedó sin decir. Y esto también.", l.speaking.trim()); until("sigue escuchando") { State.now.phase == Phase.LISTENING }; assertEquals("", l.speaking)
        a.onSilence(); assertEquals("la segunda vez descansa", Phase.WAITING, State.now.phase); a.interrupt()
    }
    @Test fun baseVieja() {
        app.deleteDatabase("charla.db"); val d = app.openOrCreateDatabase("charla.db", 0, null)
        d.execSQL("create table mensajes (id text primary key, at integer not null, role text not null, text text not null, calls text, call_id text, failed integer not null default 0, provider text, subido integer not null default 0, fotos text, charla text not null default '')"); d.execSQL("create table charlas (id text primary key, titulo text not null, creada integer not null, usada integer not null)"); d.execSQL("create table resumenes (charla text primary key, texto text not null, hasta integer not null, subido integer not null default 0)")
        d.execSQL("insert into mensajes (id,at,role,text) values ('a',1,'user','hola'),('b',2,'assistant','qué tal')"); d.execSQL("insert into charlas values ('','Vieja',1,2)"); d.version = 3; d.close()
        val h = HistoryDb(app); assertEquals(listOf("hola", "qué tal"), h.messages().map { it.text }); h.cut("", "qué…"); assertEquals("qué…", h.messages().last().text); assertEquals("Vieja", h.chats().single().title); h.close()
    }
    @Test fun pantallas() {
        Gauge.clear(); listOf(900L, 1300, 2100).forEach { Gauge.time(Gauge.SOUND, it); Gauge.time(Gauge.WAIT, it / 2) }; Gauge.count(Gauge.BARGES); val s = Store(app); s.diagnose = true; Mind.get(app); Report.start(app); Report.trace("espera 700 ms, primer sonido 900 ms")
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(); fun root() = a.window.decorView
        s.providerKey("groq", "x"); Mind.get(app).reload(); a.open("chat"); idle(); shot(root(), "n1-inicio"); all(root()).first { it.contentDescription == "Menú" }.performClick(); idle(); Thread.sleep(400); idle(); shot(root(), "n3-menu"); a.open("ajustes"); idle(); shot(root(), "n2-ajustes", true); assertEquals(emptyList<String>(), small(root())); assertTrue(all(root()).any { (it as? TextView)?.text?.contains("habitual") == true }); assertTrue(all(root()).none { (it as? TextView)?.text?.contains("Solar") == true })
        val d = Report.document(app, Mind.get(app)); assertTrue("Diagnóstico de voz" in d && "primer sonido 900 ms" in d && "Interrupciones" in d)
        all(root()).first { it.contentDescription == "Cerrar" || it.contentDescription == "Cerrar el menú" }.performClick(); idle(); Thread.sleep(400); idle(); val sc = all(root()).filterIsInstance<ScrollView>().first(); val h = sc.getChildAt(0).height
        fun at(t: String): Int { val r = Rect(); val v = all(root()).first { (it as? TextView)?.text == t }; v.getDrawingRect(r); (sc.getChildAt(0) as ViewGroup).offsetDescendantRectToMyCoords(v, r); return r.top }
        sc.scrollTo(0, at("Interrumpirme hablando") - 900); shot(root(), "n4-voz"); sc.scrollTo(0, at("Diagnóstico de voz") - 900); shot(root(), "n5-diag"); s.diagnose = false; Report.clear()
    }
}
