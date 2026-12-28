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
/** De la 3.2: el rectángulo que sale del logo, la llamada, tocar rápido, el cartel que se mueve y los símbolos. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Tres2Test {
    @After fun out() { Turn.finish(); Fog.reset(); Was.nav = -1; Was.tab = -1; Was.span = -1; Span.kind = 1; Span.back = 0; Span.day = 0; Book.reset(); File(app.filesDir, "habitos.json").delete(); Tint.now = Tint.all[0] }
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
    private fun put(r: RemoteViews, f: FrameLayout) { if (f.childCount == 0) f.addView(r.apply(app, f)) else r.reapply(app, f.getChildAt(0)); fit(f) }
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
    private fun step(ms: Int) { var t = 0; while (t < ms) { org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS); t += 16 } }
    private fun snap(v: View, n: String) { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun film(w: View, n: String) { for (i in 0..5) { step(listOf(48, 64, 80, 128, 160, 480)[i]); snap(w, "$n-$i") } }
    private fun still(w: View) = all(w).filter { it !is Drawn && generateSequence(it.parent) { p -> p.parent }.none { p -> p is Belts } && it.visibility == View.VISIBLE && (it.translationX != 0f || it.translationY != 0f) }.map { "${it.javaClass.simpleName} ${it.contentDescription ?: (it as? TextView)?.text}" }
    private var here: MainActivity? = null
    private fun start(): MainActivity { Mind.get(app); clean(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); a.top = 90; val b = fill(); moods(b); here = a; return a }
    private fun page(a: MainActivity) = a.slider.now!!
    private fun touch(w: View, v: View) { val s = IntArray(2); v.getLocationInWindow(s); var o: View? = v; while (o != null) { s[0] -= o.translationX.toInt(); s[1] -= o.translationY.toInt(); o = o.parent as? View }; val x = s[0] + v.width / 2f; val y = s[1] + v.height / 2f; val t0 = android.os.SystemClock.uptimeMillis(); val act = MainActivity::class.java.cast(generateSequence(w.context) { (it as? ContextWrapper)?.baseContext }.firstOrNull { it is MainActivity } ?: here); for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) MotionEvent.obtain(t0, t0 + 5, a, x, y, 0).let { act!!.dispatchTouchEvent(it); it.recycle() }; step(16) }
    private fun iris(a: MainActivity) = (0 until a.slider.childCount).map { a.slider.getChildAt(it) }.filterIsInstance<Iris>()
    private fun reel(w: View, n: String, each: Int) { for (i in 0..5) { step(each); snap(w, "$n-$i") } }
    private fun calm(a: MainActivity) { assertFalse(Turn.on); assertEquals(4, a.slider.childCount); assertEquals(emptyList<Iris>(), iris(a)); assertEquals(emptyList<String>(), still(page(a))) }

    @Test fun logo() { val a = start(); val w = a.window.decorView; weather(); a.open("chat"); until("frase") { a.hello.isNotEmpty() }; step(900)
        touch(w, view(w, "Todo a mano")); assertEquals("todo", a.screen); assertTrue(iris(a).single().open); reel(w, "u0", 112); step(400); calm(a); shot(w, "u0-9")
        a.onBackPressed(); assertEquals("chat", a.screen); assertFalse(iris(a).single().open); val orb = Turn.find(page(a), Turn.ORB)!!; reel(w, "u1", 96); step(200); calm(a); assertEquals(View.VISIBLE, orb.visibility)
        // El botón Chat también cierra; los demás corren la pantalla para el costado.
        view(w, "Todo a mano").performClick(); step(900); calm(a); touch(w, view(w, "Chat")); assertFalse(iris(a).single().open); step(800); calm(a)
        view(w, "Todo a mano").performClick(); step(900); touch(w, view(w, "Tareas")); assertEquals("tareas", a.screen); assertTrue(iris(a).isEmpty() && Turn.on); film(w, "u2"); calm(a); assertEquals(1, Turn.side("todo", "dia")); assertEquals(0, Turn.side("todo", "notas"))
        // Arrepentirse a mitad de camino: vuelve desde donde estaba.
        a.open("chat"); step(900); view(w, "Todo a mano").performClick(); step(260); val half = Turn.half!!; assertTrue("$half", half in 0.05f..0.95f); a.onBackPressed(); step(16); assertTrue("${Turn.half} de $half", Turn.half!! <= half); step(900); calm(a); assertEquals("chat", a.screen) }

    @Test fun rapido() { val a = start(); val w = a.window.decorView; a.open("chat"); idle(); idle()
        // Con el dedo de verdad y sin esperar: cada toque manda.
        for ((t, s) in listOf("Mi día y hábitos" to "dia", "Tareas" to "tareas", "Mis equipos" to "equipos", "Chat" to "chat", "Todo a mano" to "todo", "Tareas" to "tareas", "Mi día y hábitos" to "dia", "Hábitos" to "habitos", "Números" to "numeros")) { touch(w, all(page(a)).filterIsInstance<NavBar>().flatMap { all(it) }.firstOrNull { it.contentDescription == t } ?: view(w, t)); assertEquals(t, s, a.screen); assertTrue(t, Turn.on); step(48) }
        val t0 = android.os.SystemClock.uptimeMillis(); while (Turn.on) step(16); val took = android.os.SystemClock.uptimeMillis() - t0; println("RAPIDO $took"); assertTrue("$took", took < 420); calm(a) }

    @Test fun cartel() { val a = start(); val w = a.window.decorView; weather(); a.open("chat"); step(900); touch(w, view(w, "Mi día y hábitos")); val card = all(page(a)).first { it.background is Mesh }; assertTrue(texts(w).any { "Hace 22°" in it && "19°" !in it || "°" in it }); assertFalse(texts(w).any { "grados" in it })
        // El clima no rearma el cartel a mitad de la animación.
        for (i in 0..5) { step(80); Thread.sleep(60); assertTrue("sigue siendo el mismo", all(page(a)).any { it === card }); snap(w, "u3-$i") }; step(1000); idle(); calm(a)
        fun pic(): Bitmap { val c = all(page(a)).first { it.background is Mesh }; return Bitmap.createBitmap(c.width, c.height, Bitmap.Config.ARGB_8888).also { c.background.draw(Canvas(it)) } }
        val one = pic(); step(1500); assertFalse("se mueve", one.sameAs(pic())); shot(w, "u4")
        val box = android.widget.LinearLayout(a).apply { orientation = 1 }; val d = a.resources.displayMetrics.density; val m = Bitmap.createBitmap(1100, 2000, Bitmap.Config.ARGB_8888); val k = Canvas(m); listOf(0 to false, 0 to true, 3 to false, 61 to true, 73 to false, 95 to true).forEachIndexed { i, (c, n) -> Mesh(28 * d, live = true, over = { q, f, s -> Photo.drift(k, f, Photo.sky(c, false), s) }).run { setBounds(20, 10 + i * 330, 1080, 320 + i * 330); draw(k) } }; File("u5.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 90, it) } }

    private fun say(f: State.() -> State) { State.update(f); step(32) }
    private fun shown(v: View): Boolean { var o: View? = v; var a = 1f; while (o != null) { if (o.visibility != View.VISIBLE) return false; a *= o.alpha; o = o.parent as? View }; return a > 0.5f }
    private fun can(w: View, d: String) = all(w).any { (it.contentDescription?.toString() == d || (it as? TextView)?.text?.toString() == d) && shown(it) }

    @Test fun llamada() { val a = start(); val w = a.window.decorView; a.open("chat"); step(900); val c = all(page(a)).filterIsInstance<Call>().single(); assertEquals(View.GONE, c.visibility); assertTrue(can(w, "Mensaje") && can(w, "Hablar"))
        say { copy(phase = Phase.LISTENING, aloud = true, line = "Te escucho…") }; reel(w, "v0", 128); assertEquals(1f, c.form); assertEquals(1f, c.stage); assertTrue(can(w, "Escribir") && can(w, "Silenciarme") && can(w, "Terminar la llamada")); assertFalse(can(w, "Mensaje") || can(w, "Hola, Tomi")); assertEquals(emptyList<String>(), small(w))
        // Los botones de verdad quedan donde se ven.
        val mic = view(w, "Silenciarme"); assertEquals(0f, mic.translationX); assertEquals(1f, mic.scaleX)
        var h = Hearing(); h = h.next("Contame algo sobre"); say { copy(hearing = h, talking = true) }; step(500); h = h.next("Contame algo sobre los ñoquis del veintinueve"); say { copy(hearing = h) }; step(80); snap(w, "v1-0"); step(500); snap(w, "v1-1"); assertTrue("${texts(w)}", can(w, "Contame algo sobre los ñoquis del veintinueve"))
        val old = listOf(Message(true, "Contame algo sobre los ñoquis del veintinueve")); say { copy(phase = Phase.THINKING, hearing = Hearing(), talking = false, line = "Pensando…", said = old[0].text, messages = old) }; step(500); snap(w, "v1-2"); assertEquals("el anillo sigue", 1f, c.stage); assertTrue(can(w, old[0].text)); assertFalse("nada obvio", can(w, "Pensando…"))
        val r = Message(false, "Se comen cada 29 con un billete debajo del plato. Cuesta 2 por ciento más."); say { copy(phase = Phase.SPEAKING, partial = r.text.take(40)) }; step(300); snap(w, "v1-3"); assertFalse(can(w, "Mensaje"))
        // El anillo siempre está: bajándolo se ve la charla y subiéndolo se tapa.
        val list = all(page(a)).filterIsInstance<ScrollView>().first(); say { copy(phase = Phase.LISTENING, partial = "", messages = old + r) }; step(700); assertEquals(1f, c.stage); assertEquals(0f, c.pos); assertEquals(0f, list.alpha); snap(w, "v1-4")
        fun pull(dy: Float) { val t0 = android.os.SystemClock.uptimeMillis(); val y = c.height * 0.35f + (if (dy < 0) -dy else 0f); fun go(k: Int, e: Int, d: Float) { val m = MotionEvent.obtain(t0, t0 + k, e, c.width / 2f, y + d, 0); c.dispatchTouchEvent(m); m.recycle() }; go(0, MotionEvent.ACTION_DOWN, 0f); for (i in 1..8) { go(i * 40, MotionEvent.ACTION_MOVE, dy * i / 8) }; go(330, MotionEvent.ACTION_UP, dy); step(600) }
        val far = c.height * 0.65f - a.dp(68 + 104).toFloat(); pull(far); assertEquals(1f, c.pos); assertTrue(State.now.low); assertEquals(1f, list.alpha); snap(w, "v1-5"); assertEquals(1f, c.stage); pull(-far); assertEquals(0f, c.pos); assertFalse(State.now.low); assertEquals(0f, list.alpha)
        assertEquals(emptyList<String>(), small(w)); say { copy(low = true) }; step(600); assertEquals(1f, c.pos); say { copy(low = false) }; step(600); assertEquals(0f, c.pos)
        say { copy(muted = true) }; step(100); assertTrue(can(w, "Volver a escucharme")); step(500); snap(w, "v1-6"); say { copy(muted = false) }
        // Teclado: vuelve el cuadro aunque la llamada siga.
        view(w, "Escribir").performClick(); step(600); assertEquals(0f, c.form); assertEquals(View.GONE, c.visibility); assertTrue(can(w, "Mensaje")); say { copy(phase = Phase.THINKING) }; step(500); assertEquals(0f, c.form)
        say { copy(phase = Phase.WAITING, aloud = false) }; say { copy(phase = Phase.LISTENING, aloud = true) }; step(900); assertEquals("la próxima llamada se ve de nuevo", 1f, c.form)
        say { copy(phase = Phase.WAITING, aloud = false) }; reel(w, "v2", 80); step(200); assertEquals(0f, c.form); assertTrue(can(w, "Mensaje")); assertTrue(page(a).let { p -> all(p).filterIsInstance<ScrollView>().first().alpha == 1f })
        // Escribiendo no se arma la llamada; y si se entra con una en curso, ya está armada.
        say { copy(phase = Phase.THINKING, aloud = false) }; step(300); assertEquals(0f, c.form); say { copy(phase = Phase.LISTENING, aloud = true) }; a.open("dia"); step(900); assertFalse(MainActivity.inChat); a.open("chat"); step(32); assertTrue(MainActivity.inChat); assertEquals(1f, all(page(a)).filterIsInstance<Call>().single().form); step(900); State.update { State() } }

    @Test fun afuera() { val a = start(); val w = a.window.decorView; val f = FrameLayout(a).apply { setBackgroundColor(0xFF6E8FB5.toInt()) }; a.setContentView(f); step(32)
        fun one(n: String, bare: Boolean, words: Boolean) { val v = HaloView(a); f.removeAllViews(); f.addView(v); v.bare = bare; v.call = !bare; State.update { copy(low = words) }; State.level = 0.2f; v.show(true); for (i in 0..90) { step(16); Thread.sleep(6) }; snap(w, n); val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); assertEquals("arriba no se toca", 0xFF6E8FB5.toInt(), b.getPixel(w.width / 2, w.height / 12)); assertEquals(0xFF6E8FB5.toInt(), b.getPixel(f.left + 2, w.height / 3)); assertNotEquals(0xFF6E8FB5.toInt(), b.getPixel(w.width / 2, w.height - 5)) }
        State.update { copy(phase = Phase.LISTENING, aloud = true, hearing = Hearing().next("Poné música tranquila y avisame a las ocho")) }; one("v3-0", true, false); one("v3-1", false, false); one("v3-2", false, true); State.update { State() } }

    @Test fun simbolos() { val a = start(); val w = a.window.decorView; State.update { copy(messages = listOf(Message(true, "cuánto es 2 más 2"), Message(false, "2 más 2 es 4. Hace 23 grados y hay **96 por ciento** de lluvia."))) }; a.open("chat"); idle(); idle()
        assertTrue("${texts(w)}", "2 + 2 = 4. Hace 23° y hay 96% de lluvia." in texts(w) && "cuánto es 2 + 2" in texts(w)); assertEquals("la voz lee lo de siempre", "2 más 2 es 4. Hace 23 grados y hay **96 por ciento** de lluvia.", State.now.messages.last().text); shot(w, "u6"); State.update { State() } }

    /** Las doce fotos de los meses y las de cada cielo: todas abren y ninguna se repite. */
    @Test fun fotos() {
        Photo.load(org.robolectric.RuntimeEnvironment.getApplication())
        val names = listOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"); val u = 2f; val w = 660; val h = 380
        val b = android.graphics.Bitmap.createBitmap(w * 4, h * 5, android.graphics.Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(b)
        names.forEachIndexed { i, n -> k.save(); k.translate((i % 4 * w).toFloat(), (i / 4 * h).toFloat()); Scene.draw(k, w - 8f, h - 8f, u, i + 1, n, "12 días activos", "3 completos"); k.restore() }
        val codes = listOf(0 to false, 1 to false, 0 to true, 3 to false, 61 to false, 95 to false, 73 to false, 45 to false)
        assertEquals(8, codes.map { Photo.sky(it.first, it.second) }.toSet().size); assertEquals(12, (1..12).map(Photo::month).toSet().size)
        codes.forEachIndexed { i, (c, night) -> k.save(); k.translate((i % 4 * w).toFloat(), ((3 + i / 4) * h).toFloat()); val f = android.graphics.RectF(0f, 0f, w - 8f, h - 8f); Photo.drift(k, f, Photo.sky(c, night), 3f); Photo.shade(k, f, 0x7A0C0A11, 0xB80C0A11.toInt()); Charts.text(k, "$c", 20f, 60f, 40f, -1); k.restore() }
        for (y in 0 until 5) for (x in 0 until 4) { val s = (0 until 40).map { b.getPixel(x * w + 20 + it * 15, y * h + 150) }.toSet(); assertTrue("$x $y", s.size > 8) }
        java.io.File("fotos.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
