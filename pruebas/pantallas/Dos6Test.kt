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
/** De la 2.6: menú, todo a mano, widgets que pasan solos, pixel art y el test de transcripción. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos6Test {
    @After fun out() { Book.reset(); File(app.filesDir, "habitos.json").delete(); Tint.now = Tint.all[0] }
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText(""); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(2) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!try { f() } catch (e: NoSuchElementException) { false }) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase}") } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun texts(v: View) = all(v).filter { it.isShown }.mapNotNull { (it as? TextView)?.text?.toString() }
    private fun view(w: View, d: String) = all(w).firstOrNull { it.isShown && it.contentDescription?.toString() == d } ?: all(w).firstOrNull { it.isShown && (it as? TextView)?.text?.toString() == d } ?: throw AssertionError("no está «$d» en ${texts(w)}")
    private fun press(w: View, t: String) { view(w, t).performClick(); idle() }
    private fun small(v: View) = all(v).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 135 || it.height < 135) }.map { "${it.contentDescription} ${it.width}x${it.height}" }
    private val day = java.time.LocalDate.now().toEpochDay()
    private fun fill(): Book { val b = Book.get(app); b.change { Habits.STARTERS.take(4).forEachIndexed { i, h -> put(h.copy(id = "h$i", born = day - 60, goal = 1, week = 0, days = (1..7).toSet(), at = 480 + i * 60)); for (d in 1..60) if ((d + i) % 5 != 0) check("h$i", day - d, 500) } }; return b }

    @Test fun menuYTodoAMano() {
        val m = Mind.get(app); fill(); m.db.clear(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.open("chat"); a.top = 90; State.update { copy(phase = Phase.WAITING) }; idle()
        val bar = listOf("Chat", "Mi día y hábitos", "Tareas", "Mis equipos"); for (x in bar) view(w, x); assertFalse(all(w).any { it.contentDescription in listOf("Atajos y apps", "Hábitos") })
        a.top = 90; a.slider.open(); idle(); shot(w, "s1-menu"); val title = all(a.slider.side).first { it.contentDescription == "ada" }; val at = IntArray(2); title.getLocationInWindow(at); assertTrue("título en ${at[1]}", at[1] >= 90 + 50); assertEquals(emptyList<String>(), small(a.slider.side)); a.slider.close(); idle()
        press(w, "Todo a mano"); assertEquals("todo", a.screen); shot(w, "s2-todo"); assertFalse(texts(w).any { "dashboard" in it.lowercase() }); assertEquals(emptyList<String>(), small(w)); all(w).filterIsInstance<ScrollView>().first().scrollTo(0, 99999); shot(w, "s3-todo")
        for (x in listOf("dia", "habitos", "tareas", "notas", "animo", "respirar", "arte", "atajos", "buscar", "guardados", "voz", "oido", "voces", "memoria", "conexiones", "equipos", "actividad", "ajustes")) { a.open("todo"); a.open(x); idle(); assertEquals(x, a.screen); a.onBackPressed(); assertEquals("vuelve de $x", "todo", a.screen) }
        Store(app).dayTab = "dia"; a.open("chat"); press(w, "Mi día y hábitos"); assertEquals("dia", a.screen); shot(w, "s4-dia"); press(w, "Hábitos"); assertEquals("habitos", a.screen); shot(w, "s5-habitos"); press(w, "Chat"); press(w, "Mi día y hábitos"); assertEquals("vuelve al último", "habitos", a.screen); Store(app).dayTab = "dia"
        a.say("test_transcript"); assertEquals("oido", a.screen); idle(); shot(w, "s6-test")
    }

    private fun frame(w: Int, h: Int): FrameLayout { val d = app.resources.displayMetrics.density; return FrameLayout(app).apply { measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), 1 shl 30), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), 1 shl 30)); layout(0, 0, measuredWidth, measuredHeight) } }
    private fun fit(f: FrameLayout) { f.measure(View.MeasureSpec.makeMeasureSpec(f.width, 1 shl 30), View.MeasureSpec.makeMeasureSpec(f.height, 1 shl 30)); f.layout(0, 0, f.measuredWidth, f.measuredHeight) }
    private fun put(r: RemoteViews, f: FrameLayout) { if (f.childCount == 0) f.addView(r.apply(app, f)) else r.reapply(app, f.getChildAt(0)); fit(f) }
    private fun send(a: String, id: String = "") = HabitReceiver().onReceive(app, Intent(a).putExtra("id", id))
    private fun seen(v: View): List<String> = if (v.visibility != View.VISIBLE) emptyList() else listOfNotNull((v as? TextView)?.text?.toString()) + if (v is ViewGroup) (0 until v.childCount).flatMap { seen(v.getChildAt(it)) } else emptyList()
    private fun front(f: View) = all(f).filterIsInstance<ViewFlipper>().first().let { x -> seen(x.currentView) to x.displayedChild }

    @Test fun pasaSoloAlSiguiente() {
        Mind.get(app); val b = fill(); val s = Store(app); s.ready(day, emptySet()); s.marked(day, ""); Shelf.get(app).change { allPlans.forEach { removePlan(it.id) } }
        val r = Shelf.get(app).change { put(Plan("", "Llamar al banco", 1439, date = day)) }
        val f = frame(165, 180); val g = frame(340, 260); fun draw() { put(Widgets.one(app, b.habits, s.widget(7), 7), f); put(Widgets.habits(app, b.habits, 2, 8), g) }; draw()
        shot(f, "g1-uno"); shot(g, "g2-hoy"); val first = b.habits.get("h0")!!.name; assertTrue(first in front(f).first); assertEquals(0, front(f).second); draw(); assertEquals("redibujar no la mueve", 0, front(f).second)
        send(Widgets.FLIP, "h:h0"); assertTrue(b.habits.done(b.habits.get("h0")!!)); draw(); assertTrue("${front(f)}", b.habits.get("h1")!!.name in front(f).first); assertEquals("se corrió al otro lugar", 1, front(f).second); assertTrue(first !in front(f).first); shot(f, "g3-uno"); shot(g, "g4-hoy")
        // Saltar deja el pendiente para después; deshacer trae lo marcado.
        Widgets.skip(app, 7); assertEquals("1;h:h1;h:h1", s.step(7)); put(Widgets.one(app, b.habits, "", 7), f); assertTrue(b.habits.get("h2")!!.name in front(f).first)
        send(Widgets.UNDO); assertFalse(b.habits.done(b.habits.get("h0")!!)); assertEquals("", s.marked(day))
        for (i in 0..3) send(Widgets.FLIP, "h:h$i"); draw(); assertTrue("${front(g)}", "Llamar al banco" in front(g).first); shot(g, "g5-hoy")
        send(Widgets.FLIP, "r:${r.id}"); assertEquals(setOf(r.id), s.ready(day)); assertTrue(Widgets.today(app, b.habits).left.isEmpty()); draw(); assertTrue("Listo por hoy" in front(f).first); shot(f, "g6-uno"); shot(g, "g7-hoy")
        s.widget(9, Widgets.FIXED + "h2"); val x = frame(165, 180); put(Widgets.one(app, b.habits, s.widget(9), 9), x); assertTrue("fijo", b.habits.get("h2")!!.name in front(x).first && "✓ Hecho" in front(x).first); send(Widgets.FLIP, "h2"); assertFalse(b.habits.done(b.habits.get("h2")!!))
        b.change { put(b.habits.get("h2")!!.copy(name = "Ordenar el escritorio y la mesa")) }; val q = frame(165, 165); s.widget(9, Widgets.FIXED + "h2"); put(Widgets.one(app, b.habits, s.widget(9), 9), q); shot(q, "g10-largo")
        // En otro color y sin nada.
        Tint.now = Tint.of("menta"); val y = frame(340, 150); put(Widgets.habits(app, b.habits, 0), y); shot(y, "g8-menta"); val z = frame(165, 180); put(Widgets.one(app, Habits(), "", 0, Widgets.Today(emptyList(), emptyList())), z); assertTrue("Sumar" in seen(z)); shot(z, "g9-nada")
        val n = android.appwidget.AppWidgetManager.getInstance(app); for ((k, l) in listOf(HabitsWidget::class.java to R.layout.w_habits, OneWidget::class.java to R.layout.w_flow, PixelWidget::class.java to R.layout.w_pixel)) Shadows.shadowOf(n).createWidget(k, l); Report.clear(); Widgets.refresh(app); send(Widgets.SKIP, "999"); send(Widgets.FLIP, "r:no")
    }

    @Test fun pixelArt() {
        val m = Mind.get(app); val g = Gallery(app); g.mine().forEach(g::remove); val s = Store(app); fun run(n: String, vararg p: Pair<String, Any>) = m.phone.run(n, JSONObject().apply { p.forEach { put(it.first, it.second) } })
        println(run("pixel_art", "nombre" to "Gatito", "paleta" to "n=#2B2440 r=rosa b=blanco", "filas" to "..n....n..\n.nnn..nnn.\n.nnnnnnnn.\n.nbnnnnbn.\n.nnnrrnnn.\n..nnnnnn..\n...nnnn...", "widget" to true)); val pic = m.phone.pictures().single(); assertNotNull(m.photos.file(pic.name)); val id = g.mine().single(); assertEquals(id, s.artShown); assertEquals("Gatito", g.get(id)!!.name)
        println(run("grafico_pixel", "titulo" to "Pasos de la semana", "datos" to "lun=3, mar=5, mié=2, jue=8, vie=6")); println(run("arte_ascii", "nombre" to "Conejo", "texto" to "(\\_/)\n( •.•)\n/ >♥")); println(run("pixel_art", "nombre" to "Luna", "listo" to "luna")); assertEquals(3, g.mine().size); assertEquals(3, m.phone.pictures().size)
        assertThrows(Exception::class.java) { run("pixel_art", "nombre" to "x", "paleta" to "", "filas" to "aa") }; assertThrows(Exception::class.java) { run("pixel_art", "nombre" to "x", "listo" to "nada") }; assertNull(g.get("mio:../../x"))
        fill(); val sheet = Bitmap.createBitmap(1300, 1000, Bitmap.Config.ARGB_8888); val k = Canvas(sheet); k.drawColor(0xFF333333.toInt()); (Pixel.READY.map { it.id } + Gallery.LIVE + g.mine()).forEachIndexed { i, x -> k.drawBitmap(Pixels.draw(g.get(x)!!, 300, 3), 10f + i % 4 * 320, 10f + i / 4 * 330, null) }; File("p1-arte.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 90, it) }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); a.open("arte"); idle(); shot(a.window.decorView, "p2-galeria"); assertEquals(emptyList<String>(), small(a.window.decorView))
        val f = frame(165, 165); put(Widgets.pixel(app, "latido"), f); shot(f, "p3-latido"); put(Widgets.pixel(app, id), f); shot(f, "p4-gato"); put(Widgets.pixel(app, "mio:no-existe"), f)
        State.update { copy(phase = Phase.WAITING, messages = listOf(Message(true, "haceme un gato"), Message(false, "Acá va:\n```\n /\\_/\\\n( o.o )\n > ^ <\n```\n¿Te gusta?"))) }; a.open("chat"); idle(); shot(a.window.decorView, "p5-ascii"); assertTrue(texts(a.window.decorView).any { "( o.o )" in it && "`" !in it })
        g.mine().forEach(g::remove); s.artShown = "latido"; m.db.clear()
    }

    @Test fun testDeTranscripcion() {
        val s = Store(app); s.earFixes = listOf(Ear.Fix("viejo", "nuevo")); s.earPace = 100; s.earScore = -1; Mind.get(app)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.open("oido"); idle(); shot(w, "o1-inicio"); assertTrue(texts(w).any { "Cuando oigo «viejo»" in it }); press(w, "Quitar la corrección de viejo"); assertTrue(s.earFixes.isEmpty())
        press(w, "Empezar"); assertTrue(texts(w).any { "Todavía me estoy despertando" in it || "permiso" in it })
    }
}
