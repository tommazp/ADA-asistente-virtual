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
/** De la 2.8: el logo, la letra, los números y las hojas. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos8Test {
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
    @Test fun marca() {
        Mind.get(app); clean(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.top = 90
        a.open("chat"); idle(); idle(); shot(w, "a0-chat"); a.slider.open(); idle(); idle(); shot(w, "a1-panel"); val logo = view(w, "ada"); val menu = view(w, "Nuevo chat"); assertTrue(logo.isShown && logo.height > 100 && logo.width > logo.height * 2); assertTrue(menu.height > 100)
        assertSame(Face.plain, (all(w).filterIsInstance<TextView>().first { it.text.toString() == "Chats" }).typeface.let { if (it === Face.bold) Face.plain else it }); assertNotSame(Typeface.DEFAULT, Face.plain); a.slider.close(); idle()
        a.sheet(); idle(); val v = dialog().window!!.decorView; shot(v, "a2-hoja"); assertTrue(dialog().isShowing); dialog().dismiss(); idle(); assertFalse(dialog().isShowing)
        a.open("conexiones"); idle(); idle(); shot(w, "a3-conexiones"); assertEquals("ada", Tint.of(Store(app).tint).id)
        val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); for (n in listOf(R.drawable.fondo_ada, R.drawable.ic_front)) app.getDrawable(n)!!.run { setBounds(0, 0, 432, 432); draw(Canvas(b)) }; File("a4-icono.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
        Popup(a).setTitle("Cambiar el nombre").setMessage("¿Borro todo lo anotado?").setPositiveButton("Borrar", null).setNegativeButton("Cancelar", null).show(); idle(); shot(dialog().window!!.decorView, "a5-dialogo")
    }
    @Test fun numeros() {
        Mind.get(app); clean(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.top = 90
        a.open("numeros"); idle(); idle(); shot(w, "b0-vacio"); val b = fill(); moods(b); a.open("numeros"); idle(); idle(); idle(); shot(w, "b1-mes"); assertEquals(emptyList<String>(), small(w)); assertEquals(emptyList<String>(), cut(w))
        val made = Score.made(b.habits, Score.range(1, day).first, day); val tile = all(w).first { it.isShown && it.contentDescription?.startsWith("$made h") == true }; tile.performClick(); idle(); idle(); idle(); shot(dialog().window!!.decorView, "b2-detalle"); dialog().dismiss(); idle()
        all(w).first { it.isShown && it.contentDescription?.contains("días completos") == true && it.isClickable }.performClick(); idle(); idle(); idle(); shot(dialog().window!!.decorView, "b3-completos"); dialog().dismiss(); idle()
        all(w).first { it.isShown && it.contentDescription?.contains("días seguidos") == true && it.isClickable }.performClick(); idle(); idle(); idle(); shot(dialog().window!!.decorView, "b4-rachas"); dialog().dismiss(); idle()
        press(w, "Mes anterior"); idle(); idle(); shot(w, "b5-anterior"); assertEquals(1, Span.back)
        press(w, "Semana"); idle(); idle(); shot(w, "b6-semana"); assertEquals(emptyList<String>(), small(w)); press(w, "Año"); idle(); idle(); idle(); shot(w, "b7-anio"); assertEquals(emptyList<String>(), small(w))
        all(w).first { it.isShown && it.contentDescription?.contains("días activos") == true }.performClick(); idle(); assertEquals(1, Span.kind)
        all(w).first { it.isShown && it.contentDescription?.endsWith("Ver ese día") == true }.performClick(); idle(); idle(); assertEquals("habitos", a.screen); shot(w, "b8-habitos")
        val m = Bitmap.createBitmap(1040, 520 * 6, Bitmap.Config.ARGB_8888); val k = Canvas(m); listOf(1 to "Enero", 4 to "Abril", 5 to "Mayo", 7 to "Julio", 9 to "Septiembre", 11 to "Noviembre").forEach { (n, t) -> k.save(); k.clipRect(0, 0, 1040, 500); Scene.draw(k, 1040f, 500f, 3f, n, t, "18 días activos", "5 completos"); k.restore(); k.translate(0f, 520f) }; File("b9-meses.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 90, it) }
        a.open("todo"); idle(); idle(); idle(); shot(w, "c1-collage"); all(w).filterIsInstance<ScrollView>().first().scrollTo(0, 700); shot(w, "c2-collage")
    }
    @Config(qualifiers = "es-w360dp-h740dp-xhdpi", fontScale = 1.3f) @Test fun chico() {
        Mind.get(app); clean(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.top = 60; val b = fill(); moods(b)
        for ((i, n) in listOf("Semana", "Mes", "Año").withIndex()) { Span.kind = i; a.open("numeros"); idle(); idle(); idle(); shot(w, "d$i-$n"); assertEquals(emptyList<String>(), cut(w)) }; a.slider.open(); idle(); idle(); shot(w, "d3-panel")
    }
}
