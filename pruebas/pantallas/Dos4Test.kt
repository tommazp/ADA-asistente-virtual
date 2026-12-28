package app.ada.movil
import android.app.*
import android.content.*
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
/** De la 2.4: hábitos, ánimo, colores y widgets. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos4Test {
    @After fun out() { Book.reset(); File(app.filesDir, "habitos.json").delete() }
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText(""); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(2) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!try { f() } catch (e: NoSuchElementException) { false }) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}") } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun set(a: AdaService, n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
    private fun get(a: AdaService, n: String) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(a)
    private fun service(): Pair<AdaService, Listener> {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; Mind.get(app).reload(); Mind.get(app).db.clear()
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        val l = Listener(seg, { "" }, { VoicePrint() }, a); set(a, "listener", l); set(a, "ready", true); set(a, "running", true); return a to l
    }
    private val z = FloatArray(1600)
    private fun tone(hz: Double, seed: Int) = FloatArray(17600) { i -> if (i in 1600..15000) (0.3 * Math.sin(i * hz * (1 + 0.4 * Math.sin(i / 2300.0 + seed * 0.05)) * 6.283 / 16000) + 0.1 * Math.sin(i * hz * 3.1 * 6.283 / 16000)).toFloat() else 0f }
    private fun texts(v: View) = all(v).filter { it.isShown }.mapNotNull { (it as? TextView)?.text?.toString() }
    private fun last() = State.now.messages.last()

    private val today = java.time.LocalDate.now().toEpochDay()
    private fun fill(): Book { val b = Book.get(app); b.change { Habits.STARTERS.take(5).forEachIndexed { i, h -> put(h.copy(id = "h$i", born = today - 90, at = if (i == 1) 1290 else -1, why = if (i == 1) "Dormir mejor y despejarme" else "")); for (d in 0..90) if ((d * 7 + i * 3) % 6 != 0 && !(d == 0 && i > 1)) check("h$i", today - d, 500 + d % 40, h.goal) }
        for (d in 1..40) if (d % 7 != 3) feel(1 + (d * 5 + d / 3) % 5, if (d % 4 == 0) "Trabajo" else "", today - d, 1200) }; return b }
    private fun press(w: View, t: String) { val v = all(w).firstOrNull { it.isShown && it.contentDescription?.toString() == t } ?: all(w).firstOrNull { it.isShown && (it as? TextView)?.text?.toString() == t } ?: throw AssertionError("no está «$t» en ${texts(w)}"); v.performClick(); idle() }

    @Test fun pantallas() {
        Mind.get(app); val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; c.open("habitos"); idle(); shot(w, "m1-vacio")
        press(w, "Leer 10 minutos, antes de apagar la luz"); shot(w, "m2-nuevo"); assertTrue(texts(w).any { it == "Leer 10 minutos" }); press(w, "Guardar"); assertEquals("habitos", c.screen)
        val b = Book.get(app); assertEquals("Leer 10 minutos", b.habits.all.single().name); press(w, "Marcar Leer 10 minutos"); assertTrue(b.habits.done(b.habits.all[0])); press(w, "Desmarcar Leer 10 minutos"); assertFalse(b.habits.done(b.habits.all[0]))
        b.change { remove(all[0].id) }; fill(); idle(); shot(w, "m3-habitos"); c.open("habito:h1"); idle(); shot(w, "m4-detalle"); press(w, "Más atrás"); press(w, "Más acá"); press(w, "Cambiar"); assertEquals("editar:h1", c.screen); shot(w, "m5-cambiar")
        c.onBackPressed(); idle(); assertEquals("habito:h1", c.screen); c.onBackPressed(); idle(); assertEquals("habitos", c.screen)
        c.open("animo"); idle(); shot(w, "m6-animo"); b.change { feel(5, "", today, 600) }; idle(); assertTrue("Hoy: muy bien" in texts(w))
        c.open("atajos"); idle(); shot(w, "m7-atajos"); Folded.open += "Color y letra"; c.open("ajustes"); idle(); shot(w, "m8-ajustes"); press(w, "Cielo"); assertEquals("cielo", Store(app).tint); assertEquals("cielo", Tint.now.id); c.open("chat"); idle(); shot(w, "m9-cielo"); Store(app).tint = "rosa"; c.open("chat"); idle(); shot(w, "m10-chat")
        b.change { remove("h1") }; c.open("habito:h1"); idle(); assertEquals("habitos", c.screen)
    }

    @Test fun widgets() {
        Mind.get(app); val b = fill(); fun draw(r: RemoteViews, w: Int, h: Int, n: String): View { val d = app.resources.displayMetrics.density; val f = FrameLayout(app); val v = r.apply(app, f); f.addView(v); f.measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), 1 shl 30), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), 1 shl 30)); f.layout(0, 0, f.measuredWidth, f.measuredHeight); shot(f, n); return v }
        draw(Widgets.bar(app), 340, 76, "w1-atajos"); val v = draw(Widgets.habits(app, b.habits, 2), 340, 250, "w2-habitos"); draw(Widgets.one(app, b.habits, "h1"), 165, 200, "w3-uno"); draw(Widgets.mood(app, b.habits), 340, 86, "w4-animo"); draw(Widgets.orb(app), 80, 80, "w5-hablar"); draw(Widgets.one(app, Habits(), ""), 165, 200, "w6-sin")
        assertNotNull(v); assertEquals(1, Widgets.rows(250)); assertEquals(2, Widgets.rows(260)); assertEquals(0, Widgets.rows(150)); val m = android.appwidget.AppWidgetManager.getInstance(app); val id = org.robolectric.Shadows.shadowOf(m).createWidget(HabitsWidget::class.java, R.layout.w_habits); Widgets.refresh(app); assertTrue(id > 0)
        fun send(a: String, x: Intent.() -> Unit = {}) = HabitReceiver().onReceive(app, Intent(a).apply(x))
        val h = b.habits.get("h3")!!; assertFalse(b.habits.done(h)); send(Widgets.FLIP) { putExtra("id", "h3") }; assertTrue(b.habits.done(h)); send(Widgets.FLIP) { putExtra("id", "h3") }; assertFalse(b.habits.done(h)); send(Widgets.FEEL) { putExtra("level", 4) }; assertEquals(4, b.habits.feelings.last().level)
        send(Widgets.FLIP) { putExtra("id", "no-existe") }; send(Intent.ACTION_BOOT_COMPLETED)
        // Se guarda y se vuelve a leer.
        val was = b.habits.json(); Book.reset(); println("ARCHIVO " + app.filesDir.list()!!.toList() + File(app.filesDir, "habitos.json").let { if (it.exists()) it.length() else -1 }); runCatching { Habits(android.util.AtomicFile(File(app.filesDir, "habitos.json")).readFully().decodeToString()) }.onFailure { it.printStackTrace(System.out) }; assertEquals(was, Book.get(app).habits.json())
        // Un archivo roto no se pisa.
        File(app.filesDir, "habitos.json").writeText("{roto"); Book.reset(); assertEquals(0, Book.get(app).habits.all.size); assertEquals("{roto", File(app.filesDir, "habitos-dañado.json").readText())
    }

    @Test fun avisos() {
        Mind.get(app); val b = Book.get(app); val n = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; Assume.assumeTrue(n in 5..1430)
        val nm = app.getSystemService(NotificationManager::class.java); val s = org.robolectric.Shadows.shadowOf(nm); val st = Store(app); st.nightAt = -1
        b.change { put(Habit("a", "Leer", "libro", 3, cue = "antes de dormir", born = today - 5, at = n)) }; st.tickAt = System.currentTimeMillis() - 5 * 60_000; Reminders.tick(app)
        val x = s.allNotifications.single(); assertEquals("Leer", x.extras.getString("android.title")); assertEquals("Antes de dormir.", x.extras.getCharSequence("android.text").toString()); assertEquals(2, x.actions.size)
        Reminders.tick(app); assertEquals("no repite", 1, s.allNotifications.size)
        HabitReceiver().onReceive(app, Intent(Reminders.LATER).putExtra("id", "a")); assertEquals(0, s.allNotifications.size); HabitReceiver().onReceive(app, Intent(Reminders.AGAIN).putExtra("id", "a")); assertEquals(1, s.allNotifications.size)
        HabitReceiver().onReceive(app, Intent(Reminders.DONE).putExtra("id", "a")); assertEquals(0, s.allNotifications.size); assertTrue(b.habits.done(b.habits.all[0])); HabitReceiver().onReceive(app, Intent(Reminders.AGAIN).putExtra("id", "a")); assertEquals(0, s.allNotifications.size)
        // Apagado mucho rato: lo viejo no se avisa.
        b.change { undo("a"); put(get("a")!!.copy(at = (n - 200).coerceAtLeast(0))) }; if (n > 210) { st.tickAt = System.currentTimeMillis() - 10 * 3_600_000; Reminders.tick(app); assertEquals(0, s.allNotifications.size) }
        st.nightAt = n; st.tickAt = System.currentTimeMillis() - 5 * 60_000; Reminders.tick(app); assertEquals(1, s.allNotifications.size); assertTrue(org.robolectric.Shadows.shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.isNotEmpty())
    }

    @Test fun hablando() {
        val (a, _) = service(); State.update { copy(phase = Phase.LISTENING) }; val b = Book.get(app); b.change { put(Habit("a", "Tomar agua", "agua", goal = 3, born = today - 3)); put(Habit("m", "Meditar", born = today - 3)) }
        fun say(t: String, r: String) { a.onHearing(); a.onCommand(t, z); until(t) { State.now.messages.isNotEmpty() && last().text == r && !last().mine } ; until("vuelve") { State.now.phase == Phase.LISTENING } }
        say("ya tomé agua", "Anotado: Tomar agua, 1 de 3."); assertEquals(1, b.habits.times("a")); say("marcá meditar", "Primera vez de Meditar. Arrancaste."); say("cómo voy con mis hábitos", "Te falta Tomar agua."); say("desmarcá meditar", "Listo, saqué Meditar.")
        val p = Mind.get(app).phone; fun run(n: String, vararg d: Pair<String, Any>) = p.run(n, org.json.JSONObject().apply { d.forEach { put(it.first, it.second) } })
        assertTrue(run("guardar_habito", "nombre" to "Leer 10 minutos", "despues_de" to "después de cenar", "aviso" to "21:15").contains("Quedó creado")); val h = b.habits.find("leer")!!; assertEquals(1275, h.at); assertEquals("libro", h.icon)
        run("guardar_habito", "nombre" to "leer 10 minutos", "veces_por_semana" to 4); assertEquals(4, b.habits.get(h.id)!!.week); assertEquals("después de cenar", b.habits.get(h.id)!!.cue); assertEquals(3, b.habits.all.size)
        run("marcar_habito", "nombre" to "Leer 10 minutos", "ayer" to true); assertTrue(b.habits.done(h, today - 1)); run("anotar_animo", "nivel" to 2, "nota" to "cansancio"); assertTrue(run("ver_habitos").contains("medio bajón (cansancio)"))
        assertThrows(IllegalArgumentException::class.java) { run("guardar_habito", "nombre" to "X", "aviso" to "a la tarde") }; assertThrows(IllegalArgumentException::class.java) { run("marcar_habito", "nombre" to "Volar") }
    }
}
