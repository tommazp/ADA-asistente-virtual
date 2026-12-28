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
/** El paso entre secciones y el panel del costado. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class PasoTest {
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
    private fun start(): MainActivity { Mind.get(app); clean(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); a.top = 90; val b = fill(); moods(b); return a }
    private fun page(a: MainActivity) = a.slider.now!!
    @Test fun solapas() { val a = start(); val w = a.window.decorView; a.open("dia"); idle(); idle(); val before = IntArray(2).also { Turn.find(page(a), Turn.TABS)!!.getLocationInWindow(it) }
        view(w, "Hábitos").performClick(); assertTrue(Turn.on); film(w, "p0"); assertFalse(Turn.on); assertEquals(emptyList<String>(), still(page(a))); assertEquals("habitos", a.screen)
        val after = IntArray(2).also { Turn.find(page(a), Turn.TABS)!!.getLocationInWindow(it) }; assertArrayEquals(before, after); assertEquals("sin restos", 4, a.slider.childCount); assertTrue(all(page(a)).filterIsInstance<TextView>().none { it.alpha == 0f })
        view(w, "Mi día").performClick(); film(w, "p1"); assertEquals(emptyList<String>(), still(page(a))); assertTrue(Turn.side("habitos", "dia") < 0 && Turn.side("chat", "tareas") > 0 && Turn.side("ajustes", "chat") == 0)
        // Tocar rápido no deja nada a medias.
        for (t in listOf("Números", "Hábitos", "Mi día", "Números")) { view(w, t).performClick(); step(48) }; step(1200); assertFalse(Turn.on); assertEquals("numeros", a.screen); assertEquals(4, a.slider.childCount); assertEquals(emptyList<String>(), still(page(a))) }
    @Test fun barra() { val a = start(); val w = a.window.decorView; a.open("chat"); idle(); idle(); view(w, "Mi día y hábitos").performClick(); film(w, "p2"); view(w, "Chat").performClick(); film(w, "p3"); assertEquals(emptyList<String>(), still(page(a))); view(w, "Tareas").performClick(); step(100); a.onBackPressed(); step(1200); assertEquals("chat", a.screen); assertEquals(4, a.slider.childCount); assertEquals(emptyList<String>(), still(page(a))) }
    @Test fun meses() { val a = start(); val w = a.window.decorView; Span.kind = 1; a.open("numeros"); idle(); idle(); idle(); view(w, "Año").performClick(); film(w, "p4"); view(w, "Mes").performClick(); step(1300); view(w, "Mes anterior").performClick(); assertTrue(Turn.on); film(w, "p5"); assertFalse(Turn.on); assertEquals(1, Span.back); assertEquals(emptyList<String>(), still(page(a))); assertEquals(emptyList<String>(), cut(w)) }
    @Test fun panel() { val a = start(); val w = a.window.decorView; for (t in listOf("Ideas para el cumpleaños", "Receta de ñoquis", "Qué estudiar esta semana")) { Mind.get(app).db.run { val id = chat; Mind.get(app).db.chats().firstOrNull { it.id == id } } }; a.open("dia"); idle(); idle(); view(w, "Chat").performClick(); step(1200); view(w, "Menú").performClick(); film(w, "p6"); assertTrue(a.slider.isOpen); assertEquals(emptyList<String>(), small(a.slider.side)); assertEquals(emptyList<String>(), still(a.slider.side)); assertTrue(a.slider.rise.all { it.alpha == 1f })
        a.slider.close(); step(700); assertEquals(View.GONE, a.slider.side.visibility); assertEquals(0f, page(a).translationX); assertNull(page(a).getTag(R.id.foco).takeIf { it != 0f }) }
    @Test fun saludo() { val a = start(); val w = a.window.decorView; fun said() = a.hello
        a.open("chat"); until("frase") { said().isNotEmpty() }; step(700); val one = said(); val hi = a.hi; assertTrue(hi, texts(w).contains(hi)); assertTrue(texts(w).contains(one)); shot(w, "h0"); assertFalse(texts(w).any { "Che, ADA" in it }); assertEquals(emptyList<String>(), small(w))
        view(w, one).performClick(); until("otra") { said() != one }; step(700); assertTrue(texts(w).contains(said())); val two = said(); view(w, "Tareas").performClick(); step(1300); shot(w, "h1"); view(w, "Mis equipos").performClick(); step(1300); shot(w, "h2"); assertEquals(emptyList<String>(), small(w)); a.open("ajustes"); a.open("notas"); step(1300); shot(w, "h4"); a.open("equipos"); step(1300); view(w, "Chat").performClick(); until("tercera") { said().isNotEmpty() && said() != two }; step(1300)
        assertNotEquals("al volver, otro saludo", hi, a.hi); assertTrue(texts(w).contains(a.hi)); assertEquals(3, Store(app).hellos.split('\n').toSet().size); assertTrue(view(w, "Chat").isSelected); view(w, "Mi día y hábitos").performClick(); film(w, "n0"); view(w, "Mis equipos").performClick(); film(w, "n1") }
    @Test @Config(qualifiers = "es-w320dp-h640dp-xhdpi", fontScale = 1.3f) fun chico() { val a = start(); val w = a.window.decorView; a.open("chat"); until("frase") { a.hello.isNotEmpty() }; step(700); shot(w, "h3"); assertTrue(all(w).filter { it.isShown && it.hasOnClickListeners() && it.contentDescription in listOf("Chat", "Tareas") }.all { it.width >= 88 }) }
    /** Los bloques no llegan todos juntos, terminan en su lugar y no tardan más que antes. */
    @Test fun desparejo() { val a = start(); val w = a.window.decorView; for (s in listOf("dia", "conexiones", "ajustes")) { a.open("chat"); step(1300); a.open(s); step(170); assertTrue(s, Turn.on)
            assertTrue("nada de costado", all(page(a)).filter { it.scaleX < 1f }.all { it.translationX == 0f && it.translationY >= 0f }); fun k(v: View) = Math.round(v.translationY / 6)
            val far = all(page(a)).filter { it.scaleX < 1f }.map(::k).toSet(); assertTrue("$s $far", far.size >= 3); snap(w, "e-$s-0"); step(110); snap(w, "e-$s-1"); step(560); assertFalse(s, Turn.on); assertEquals(emptyList<String>(), still(page(a))); assertTrue(all(page(a)).none { it.scaleX in 0.9f..0.999f }); snap(w, "e-$s-2") } }
}
