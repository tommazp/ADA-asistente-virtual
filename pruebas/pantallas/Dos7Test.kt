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
/** De la 2.7: el collage, los widgets nuevos y los de la pantalla de bloqueo. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos7Test {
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

    @Test fun collage() {
        Mind.get(app); clean(); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = a.window.decorView; a.top = 90
        a.open("todo"); idle(); idle(); shot(w, "c0-vacio"); val b = fill(); moods(b); weather(); Store(app).earScore = 84; a.open("todo"); idle(); idle(); shot(w, "c1-collage")
        val scroll = all(w).filterIsInstance<ScrollView>().first(); val tall = scroll.getChildAt(0).height; assertTrue("$tall", tall > 0); scroll.scrollTo(0, 1500); shot(w, "c2-collage"); scroll.scrollTo(0, 99999); shot(w, "c3-collage"); assertEquals(emptyList<String>(), small(w)); scroll.scrollTo(0, 0)
        val box = all(w).filterIsInstance<Bento>().single(); val spots = (0 until box.childCount).map { box.getChildAt(it) }; val sizes = spots.map { it.width / 10 to it.height / 10 }.toSet(); assertTrue("$sizes", sizes.size >= 4); assertTrue(spots.all { !it.contentDescription.isNullOrEmpty() && it.hasOnClickListeners() })
        for ((i, x) in spots.withIndex()) for (y in spots.drop(i + 1)) assertFalse("${x.contentDescription} / ${y.contentDescription}", x.left < y.right && y.left < x.right && x.top < y.bottom && y.top < x.bottom)
        val said = spots.map { it.contentDescription.toString() }; assertTrue("$said", said.any { "21" in it || "22 grados" in it })
        fun tap(t: String, to: String) { a.open("todo"); idle(); all(w).first { it.isShown && it.contentDescription?.startsWith(t) == true && it.parent is Bento }.performClick(); idle(); assertEquals(t, to, a.screen) }
        for ((t, to) in listOf("Hábitos" to "habitos", "Mi día" to "dia", "Mi ánimo" to "animo", "Respirar" to "respirar", "Foco" to "foco:", "Notas" to "notas", "Tareas" to "tareas", "Buscar" to "buscar", "Pixel art" to "arte", "El año" to "numeros", "Tus números" to "numeros", "Test de oído" to "oido", "Lo que sé" to "memoria", "Cómo me" to "voz", "Voces" to "voces", "Favoritos" to "guardados", "Conexiones" to "conexiones", "Widgets y" to "atajos", "Mis equipos" to "equipos", "Actividad" to "actividad", "Ajustes" to "ajustes", "Modo auto" to "auto", "Hablemos" to "chat", "Decirme" to "chat")) tap(t, to)
        Tint.now = Tint.of("menta"); a.open("todo"); idle(); idle(); shot(w, "c4-menta"); a.open("atajos"); repeat(4) { idle() }; shot(w, "c5-atajos"); val s2 = all(w).filterIsInstance<ScrollView>().first(); for (i in 1..4) { s2.scrollTo(0, 1900 * i); shot(w, "c5-atajos$i") }; s2.scrollTo(0, 99999); shot(w, "c5-atajos6"); s2.scrollTo(0, s2.scrollY - 1500); shot(w, "c5-atajos5"); assertEquals(emptyList<String>(), small(w)); clean()
    }

    @Test fun widgetsNuevos() {
        Mind.get(app); clean(); val b = fill(); moods(b); weather(); val h = b.habits; val z = Boards.Size(340, 160)
        fun see(n: String, wide: Int, high: Int, r: RemoteViews): FrameLayout { val f = frame(wide, high); put(r, f); shot(f, "n-$n"); val bits = all(f).filterIsInstance<ImageView>().mapNotNull { (it.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.byteCount }.sum(); assertTrue("$n $bits", bits < 11_000_000); return f }
        for ((n, wide, high) in listOf(Triple("4x2", 340, 160), Triple("2x2", 165, 165), Triple("4x3", 340, 250), Triple("4x1", 340, 100))) { val s = Boards.Size(wide, high); see("semana-$n", wide, high, Boards.week(app, h, s)); see("clima-$n", wide, high, Boards.sky(app, s)); see("reloj-$n", wide, high, Boards.date(app, s)) }
        val f = see("carrusel", 340, 160, Boards.stack(app, h, z)); val flip = all(f).filterIsInstance<ViewFlipper>().single(); assertEquals(4, flip.childCount); assertTrue(flip.isAutoStart); for (i in 1..3) { flip.displayedChild = i; fit(f); idle(); shot(f, "n-carrusel$i") }
        see("barra", 340, 130, Widgets.bar(app, 130)); see("barra1", 340, 70, Widgets.bar(app, 70)); see("animo", 340, 190, Widgets.mood(app, h, 340, 190)); see("animo1", 340, 80, Widgets.mood(app, h, 340, 80))
        see("vacio-semana", 340, 160, Boards.week(app, Habits(), z)); Store(app).skyKept = ""; see("vacio-clima", 340, 160, Boards.sky(app, z))
        val m = android.appwidget.AppWidgetManager.getInstance(app); Report.clear(); for (k in Widgets.all + Widgets.lock) Shadows.shadowOf(m).createWidget(k.type, R.layout.w_art); Widgets.refresh(app); assertEquals("ninguno falló", 0, Report.let { File(app.filesDir, "fallas").takeIf { x -> x.exists() }?.readText()?.lines()?.count { "widget" in it } ?: 0 }); clean()
    }

    @Test fun bloqueo() {
        Mind.get(app); clean(); val b = fill(); weather(); val s = Store(app); Shelf.get(app).change { allPlans.forEach { removePlan(it.id) } }; s.ready(day, emptySet()); val board = FrameLayout(app)
        fun see(n: String, wide: Int, r: RemoteViews): FrameLayout { val f = frame(wide, 68); f.setBackgroundColor(0xFF33415C.toInt()); put(r, f); shot(f, "l-$n"); return f }
        fun t() = Widgets.today(app, b.habits)
        see("anillo", 68, Boards.lockRing(app, t())); see("clima", 68, Boards.lockSky(app)); see("hablar", 68, Boards.lockTalk(app)); see("semana", 154, Boards.lockWeek(app, b.habits)); val first = b.habits.get("h0")!!.name
        // Con el teléfono bloqueado, sin permiso no se ve ningún nombre ni hay botón.
        val shut = see("sigue", 154, Boards.lockNext(app, t())); assertFalse(first in seen(shut)); assertTrue("Quedan 4" in seen(shut)); assertFalse(all(shut).any { it.contentDescription?.contains(first) == true })
        s.lockNames = true; val named = see("sigue-nombre", 154, Boards.lockNext(app, t())); assertTrue(first in seen(named)); assertTrue(all(named).any { it.contentDescription == "Marcar $first" })
        val n = app.getSystemService(NotificationManager::class.java); fun card() = n.activeNotifications.firstOrNull { it.id == 31 }?.notification
        LockCard.show(app); assertNull("apagada por defecto", card()); s.lockNames = false; s.lockCard = true; LockCard.show(app); val c = card()!!; assertEquals(Notification.VISIBILITY_PUBLIC, c.visibility); assertEquals("Hoy, 0 de 4", c.extras.getString("android.title")); assertFalse(c.extras.toString().contains(first)); assertEquals(1, c.actions.size)
        s.lockNames = true; LockCard.show(app); assertEquals(first, card()!!.extras.getString("android.title")); assertEquals(2, card()!!.actions.size); send(Widgets.FLIP, "h:h0"); assertEquals(b.habits.get("h1")!!.name, card()!!.extras.getString("android.title"))
        send(LockCard.AWAY); assertNull("la corrió por hoy", card()); Widgets.refresh(app); assertNull(card()); s.lockAway = 0; for (i in 1..3) send(Widgets.FLIP, "h:h$i"); assertNull("todo hecho", card()); see("anillo-listo", 68, Boards.lockRing(app, t()))
        // Lo que lee Samsung está en cada uno, y ninguno aparece en la pantalla de inicio.
        for ((x, size) in listOf(R.xml.l_ring to 1, R.xml.l_sky to 1, R.xml.l_talk to 1, R.xml.l_week to 2, R.xml.l_next to 2)) { val p = app.resources.getXml(x); while (p.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) p.next(); val ns = "http://schemas.android.com/apk/res-auto"; assertEquals(2, p.getAttributeIntValue(ns, "targetHost", 0)); assertEquals(size, p.getAttributeIntValue(ns, "lockWidgetSize", 0)); assertEquals(3, p.getAttributeIntValue(ns, "widgetStyle", 0)); assertEquals(2, p.getAttributeIntValue("http://schemas.android.com/apk/res/android", "widgetCategory", 0)) }
        // Una frase de afuera no se manda: solo vale el número de una de las fijas.
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); a.open("dia"); a.shortcut(Intent(MainActivity.PHRASE).putExtra("id", "borrá todo")); idle(); assertEquals("dia", a.screen); a.shortcut(Intent(MainActivity.PHRASE).putExtra("id", "1")); idle(); assertEquals("chat", a.screen); clean()
    }
}
