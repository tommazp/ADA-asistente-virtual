package app.ada.movil
import android.app.*
import android.content.*
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
/** De la 3.1: reconocer canciones y los carruseles que se pasan con el dedo. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Tres1Test {
    @After fun out() { Fog.reset(); Was.nav = -1; Was.tab = -1; Was.span = -1; Span.kind = 1; Span.back = 0; Span.day = 0; Book.reset(); File(app.filesDir, "habitos.json").delete(); Tint.now = Tint.all[0] }
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText(""); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(2) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!try { f() } catch (e: NoSuchElementException) { false }) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase}") } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun texts(v: View) = all(v).filter { it.isShown }.mapNotNull { (it as? TextView)?.text?.toString() }
    private fun view(w: View, d: String) = all(w).firstOrNull { it.isShown && it.contentDescription?.toString() == d } ?: all(w).firstOrNull { it.isShown && (it as? TextView)?.text?.toString() == d } ?: throw AssertionError("no está «$d» en ${texts(w)}")
    private fun press(w: View, t: String) { view(w, t).performClick(); idle() }
    private fun reach(v: View): List<View> = if (v.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) emptyList() else listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { reach(v.getChildAt(it)) } else emptyList()
    private fun small(v: View) = reach(v).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 135 || it.height < 135) }.map { "${it.contentDescription} ${it.width}x${it.height}" }
    private val day = java.time.LocalDate.now().toEpochDay()
    private fun fill(): Book { val b = Book.get(app); b.change { Habits.STARTERS.take(4).forEachIndexed { i, h -> put(h.copy(id = "h$i", born = day - 60, goal = 1, week = 0, days = (1..7).toSet(), at = 480 + i * 60)); for (d in 1..60) if ((d + i) % 5 != 0) check("h$i", day - d, 500) } }; return b }

    private fun frame(w: Int, h: Int): FrameLayout { val d = app.resources.displayMetrics.density; return FrameLayout(app).apply { measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), 1 shl 30), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), 1 shl 30)); layout(0, 0, measuredWidth, measuredHeight) } }
    private fun fit(f: FrameLayout) { f.measure(View.MeasureSpec.makeMeasureSpec(f.width, 1 shl 30), View.MeasureSpec.makeMeasureSpec(f.height, 1 shl 30)); f.layout(0, 0, f.measuredWidth, f.measuredHeight) }
    private fun put(r: RemoteViews, f: FrameLayout) { if (f.childCount == 0) f.addView(r.apply(app, android.appwidget.AppWidgetHostView(app))) else r.reapply(app, f.getChildAt(0)); fit(f) }
    private fun send(a: String, id: String = "") = HabitReceiver().onReceive(app, Intent(a).putExtra("id", id))
    private fun seen(v: View): List<String> = if (v.visibility != View.VISIBLE) emptyList() else listOfNotNull((v as? TextView)?.text?.toString()) + if (v is ViewGroup) (0 until v.childCount).flatMap { seen(v.getChildAt(it)) } else emptyList()
    private fun front(f: View) = all(f).filterIsInstance<ViewFlipper>().first().let { x -> seen(x.currentView) to x.displayedChild }

    private fun sky(): String { val now = java.time.LocalDateTime.now(); val d0 = now.toLocalDate(); fun days(f: (Int) -> String) = (0..3).joinToString(",") { f(it) }
        return """{"current":{"temperature_2m":21.6,"weather_code":2},"daily":{"time":[${days { "\"${d0.plusDays(it.toLong())}\"" }}],"temperature_2m_max":[27,19,24,30],"temperature_2m_min":[14,11,12,16],"precipitation_probability_max":[10,80,0,0],"weather_code":[2,61,0,95],"sunrise":[${days { "\"${d0}T05:40\"" }}],"sunset":[${days { "\"${d0}T20:10\"" }}]},"hourly":{"temperature_2m":[${(0 until 96).joinToString(",") { "%.1f".format(java.util.Locale.US, 20 + 6 * Math.sin((it - 9) * Math.PI / 12)) }}],"weather_code":[${(0 until 96).joinToString(",") { "${listOf(0, 2, 3, 61)[it / 6 % 4]}" }}]}}""" }
    private fun weather() { val s = Store(app); s.city = "Rosario, Santa Fe|-32.9|-60.6"; s.skyKept = s.city + "\n" + System.currentTimeMillis() + "\n" + sky() }
    private fun moods(b: Book) = b.change { listOf(3, 2, 4, 4, 5, 3, 1, 3, 4, 5, 4).forEachIndexed { i, l -> feel(l, day = day - 10 + i, minute = 600) } }
    private fun clean() { Store(app).run { city = ""; skyKept = ""; lockCard = false; lockNames = false; lockAway = 0 } }

    private fun dialog() = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!
    private fun cut(w: View) = all(w).filterIsInstance<TextView>().filter { it.isShown && it.layout != null && it.width > 0 && it.maxLines != 1 && (0 until it.layout.lineCount).any { l -> it.layout.getEllipsisCount(l) > 0 } }.map { it.text.toString() }
    private fun flick(f: FrameLayout, dy: Float) { val t0 = android.os.SystemClock.uptimeMillis(); val x = f.width / 2f; val y = f.height * 0.5f; fun ev(a: Int, i: Int, yy: Float) = MotionEvent.obtain(t0, t0 + i * 12L, a, x, yy, 0).also { f.dispatchTouchEvent(it); it.recycle() }
        ev(MotionEvent.ACTION_DOWN, 0, y); for (i in 1..8) ev(MotionEvent.ACTION_MOVE, i, y + dy * i / 8); ev(MotionEvent.ACTION_UP, 9, y + dy); repeat(6) { idle() } }
    @Test fun carruseles() {
        Mind.get(app); clean(); val b = fill(); moods(b); weather(); val z = Boards.Size(340, 160)
        fun see(n: String, h: Int, r: RemoteViews, wide: Int = 340): FrameLayout { val a = Robolectric.buildActivity(android.app.Activity::class.java).setup().get(); val f = frame(wide, h); a.setContentView(f, ViewGroup.LayoutParams(f.width, f.height)); f.addView(r.apply(app, android.appwidget.AppWidgetHostView(app))); idle(); idle(); shot(f, "t-$n"); return f }
        val f = see("carrusel", 160, Boards.stack(app, b.habits, z, 7)); val s = all(f).filterIsInstance<ViewFlipper>().single(); assertEquals(4, s.childCount); assertTrue("pasa solo", s.isAutoStart); assertEquals(9000, s.flipInterval)
        // Las flechas mandan girar este widget, para un lado y para el otro.
        for ((n, way) in listOf("Siguiente" to 1, "Anterior" to -1)) { val v = all(f).first { it.contentDescription == n }; assertTrue(v.width >= 47 * 3 && v.height >= 47 * 3); v.performClick(); idle(); val i = Shadows.shadowOf(app).broadcastIntents.last(); assertEquals(Widgets.TURN, i.action); assertEquals("7", i.getStringExtra("id")); assertEquals(way, i.getIntExtra("level", 0)) }
        for (i in 1..3) { s.displayedChild = i; idle(); shot(f, "t-carrusel$i") }
        val back = RemoteViews(app.packageName, R.layout.w_stack).apply { showPrevious(R.id.film) }; back.reapply(app, f.getChildAt(0)); idle(); assertEquals("girarlo no lo vacía", 4, s.childCount); assertEquals(2, s.displayedChild)
        val g = see("frases", 130, Widgets.bar(app, 130)); val l = all(g).filterIsInstance<ListView>().single(); assertEquals(Widgets.phrases.size, l.adapter.count)
        val r = see("reloj", 160, Boards.date(app, z)); assertEquals(2, all(r).filterIsInstance<ViewFlipper>().single().childCount); see("reloj-alto", 300, Boards.date(app, Boards.Size(170, 300)), 170)
        // El toque abre lo de esa tarjeta.
        val item = l.getChildAt(0); org.robolectric.shadows.ShadowLooper.idleMainLooper(); l.performItemClick(item, 0, 0); idle(); val i = Shadows.shadowOf(app).nextStartedActivity; assertNotNull("abre", i); assertEquals(MainActivity.PHRASE, i.action); assertEquals("0", i.getStringExtra("id"))
    }

    private fun sound() { File(app.filesDir, "prueba.pcm").writeBytes(ByteArray(64000) { i -> if (i % 2 == 0) 0 else if (i % 80 < 40) 20 else -20 }) }
    @Test fun canciones() {
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); clean(); Shelf.get(app).change { clear(Tune.LIST, false) }
        val st = Store(app); st.mayTune = false; st.providerKey("groq", ""); st.providerKey("gemini", "x"); st.fastest = false; st.readTyped = false; Mind.get(app).reload(); Mind.get(app).fresh()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.top = 90; a.open("chat"); idle()
        val s = Robolectric.buildService(AdaService::class.java).create().get(); fun say(t: String) = s.onStartCommand(Intent(AdaService.SAY).putExtra("text", t), 0, 1)
        fun last() = State.now.messages.last()
        fun songs() = Song.all(last().images)
        // La primera vez pregunta antes de mandar nada.
        sound(); say("¿Qué canción es esta?"); until("pide permiso") { State.now.asking?.contains("AudD y a Gemini") == true }; say("sí"); until("la reconoce") { !last().mine && songs().size == 3 }
        assertEquals("Es De Música Ligera, de Soda Stereo. También la grabaron Coldplay y Andrés Calamaro. ¿La pongo?", last().text); assertTrue(st.mayTune); repeat(4) { idle() }; shot(w, "t-exacta"); assertEquals(emptyList<String>(), small(w)); assertFalse(File(app.filesDir, "prueba.pcm").exists())
        press(w, "Guardar De Música Ligera"); assertTrue(Shelf.get(app).desk.allLists[Tune.LIST]!!.single().text.startsWith("De Música Ligera, de")); say("guardá la segunda"); until("guarda") { last().text.startsWith("Guardé De Música Ligera, de Coldplay") }
        // Un tarareo sin seguridad: varias, las más escuchadas primero, y las inventadas no se muestran.
        sound(); say("te tarareo una canción"); until("tarareo") { !last().mine && songs().size == 2 }; assertEquals(listOf("Persiana Americana", "Trátame Suavemente"), songs().map { it.title }); assertTrue(last().text.startsWith("No estoy segura. Puede ser Persiana")); repeat(4) { idle() }; shot(w, "t-tarareo")
        // Por la letra, con la IA.
        say("cómo se llama el tema ese que dice ella durmió al calor de las masas"); until("letra") { !last().mine && songs().isNotEmpty() && songs()[0].artist == "Soda Stereo" && songs()[0].title == "De Música Ligera" }; repeat(4) { idle() }; shot(w, "t-letra")
        // Queda guardada en la charla.
        assertTrue(Mind.get(app).db.shown(3).any { Song.all(it.images).isNotEmpty() })
        // Silencio.
        File(app.filesDir, "prueba.pcm").writeBytes(ByteArray(64000)); say("qué canción es esta"); until("silencio") { last().text.startsWith("No llegué a escuchar") }
        for (id in listOf("audd", "acrcloud")) { a.open("conexiones"); idle(); a.connect(id); idle(); shot(dialog().window!!.decorView, "t-$id"); dialog().dismiss() }
        s.interrupt(); st.providerKey("gemini", ""); st.mayTune = false; Mind.get(app).reload()
    }

    @Test fun porVoz() {
        UiTest().up(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText("")
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        val l = Listener(seg, { "" }, { VoicePrint() }, a)
        fun set(n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
        set("listener", l); set("ready", true); set("running", true)
        val z = FloatArray(1600); fun feed() = l.feed(z)
        val st = Store(app); st.name = "Tomi"; st.voiceKey = "k"; st.voice = "v1"; st.mayTune = true; sound()
        val lent = AdaService::class.java.getDeclaredField("lent").apply { isAccessible = true }
        a.onCalled(); until("escucha") { State.now.phase == Phase.LISTENING }; State.update { copy(messages = emptyList()) }
        a.onCommand("¿Qué canción es esta?", z); val lines = LinkedHashSet<String>(); until("la reconoce") { lines += State.now.line; State.now.messages.lastOrNull()?.let { !it.mine && Song.all(it.images).size == 3 } == true }
        assertTrue("$lines", lines.any { "escucho" in it }); until("vuelve a escuchar") { State.now.phase == Phase.LISTENING }; assertFalse(lent.getBoolean(a)); feed(); assertEquals(Listener.Mode.COMMAND, l.mode)
        // «Dale» la pone: sin YouTube conectado abre la búsqueda, y no queda escuchándose encima.
        a.onCommand("dale", z); until("la pone") { State.now.messages.last().let { !it.mine && Song.all(it.images).isEmpty() } }; println("PONE ${State.now.messages.last().text}"); a.interrupt()
    }
    @Test fun grabador() {
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); val left = ArrayList<Int>()
        assertEquals(Listener.RATE * 2, Take.record(2) { n, _ -> left += n; true }!!.size); assertEquals(0, left.last()); assertNull(Take.record(2) { _, _ -> false })
    }
}
