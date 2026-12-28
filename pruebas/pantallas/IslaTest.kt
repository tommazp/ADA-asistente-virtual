package app.ada.movil
import android.content.*
import android.graphics.*
import android.provider.Settings
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.*
import org.robolectric.Shadows.shadowOf
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class IslaTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val did = ArrayList<String>()
    private val acts = object : Bubble.Acts { override fun talk() { did += "hablar" }; override fun stop() { did += "parar" }; override fun pause(on: Boolean) { did += "pausa $on"; State.update { copy(muted = on) } }
        override fun answer(text: String) { did += "contesta $text" }; override fun again(text: String) { did += "otra vez $text" }; override fun later() { did += "después" } }
    private lateinit var s: Store; private lateinit var m: Mind; private lateinit var b: Bubble; private lateinit var n: Island
    @Before fun up() { ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); ShadowSettings.setCanDrawOverlays(true); s = Store(app); s.name = "Tomi"; s.tint = "ada"; s.islandStays = false; Focus.stop(app); m = Mind.get(app); MainActivity.visible = false; State.update { State() }; idle(); b = Bubble(app, s, m, acts); n = Island(app, s, acts, b); b.cede = { n.talks() }; State.floating = { b.show(it); n.show(it) } }
    @After fun down() { State.floating = null; Focus.stop(app); n.close(); b.close(); MainActivity.visible = false; idle(); State.update { State() }; idle() }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle(ms: Long = 400) { repeat(3) { Thread.sleep(30); ShadowLooper.idleMainLooper(ms / 3, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun set(f: State.() -> State) { State.update(f); idle() }
    private fun talk(f: State.() -> State = { this }) = set { copy(aloud = true, phase = Phase.LISTENING).f() }
    private val root get() = n.frame!!
    private fun seen(v: View) = generateSequence(v) { it.parent as? View }.all { it.visibility == View.VISIBLE }
    private fun name(v: View) = (v.contentDescription ?: (v as? TextView)?.text)?.toString()
    private fun by(t: String): View = both().filter { name(it) == t && seen(it) }.let { l -> l.lastOrNull { it.hasOnClickListeners() } ?: l.lastOrNull() } ?: throw AssertionError("no está «$t» en ${all(root).mapNotNull(::name)}")
    private fun tap(t: String) { by(t).performClick(); idle(900) }
    private fun both() = all(root) + (n.raft?.let { all(it) } ?: emptyList())
    private fun has(t: String) = both().any { seen(it) && name(it)?.contains(t) == true }
    private fun small() = both().filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 || it.height < 46 * 3) }.map { "${name(it)} ${it.width}x${it.height}" }
    private fun lay() { val f = root; val p = n.params; f.measure(View.MeasureSpec.makeMeasureSpec(p.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(p.height, View.MeasureSpec.EXACTLY)); f.layout(0, 0, f.measuredWidth, f.measuredHeight)
        n.raft?.let { b -> b.measure(View.MeasureSpec.makeMeasureSpec(b.spot.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(b.spot.height, View.MeasureSpec.EXACTLY)); b.layout(0, 0, b.measuredWidth, b.measuredHeight); val g = n.frame!!.r; val o = b.spot; assertTrue("suelta de la pestaña: $g ${o.x},${o.y} ${o.width}x${o.height}", o.x >= g.right + 24 || o.x + o.width <= g.left - 24 || o.y >= g.bottom + 24 || o.y + o.height <= g.top - 24); if (o.y >= g.bottom || o.y + o.height <= g.top) assertEquals("mismo ancho", minOf(g.width(), n.room.wide - 72f), o.width.toFloat(), 2f) else assertEquals("mismo alto", g.height(), o.height.toFloat(), 2f); assertNull(all(b).firstOrNull { name(it) == "Mostrarte mi pantalla" }); assertTrue("suelta de los bordes", o.x >= 24 && o.x + o.width <= n.room.wide - 24 && o.y >= n.room.bar && o.y + o.height <= n.room.tall - 24) } }
    /** La pestaña sobre una pantalla de mentira, con la barra de estado y una pastilla de música como la de Samsung. */
    private fun shot(name: String) { idle(900); lay(); idle(); val w = app.resources.displayMetrics.widthPixels; val d = app.resources.displayMetrics.density; val h = app.resources.displayMetrics.heightPixels; val f = root
        val m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(m); val q = Paint(1); q.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF2A5D8F.toInt(), 0xFF9FB4C4.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), q); q.shader = null
        q.color = 0xFF0B5A4A.toInt(); c.drawRoundRect(62 * d, 4 * d, 150 * d, 24 * d, 10 * d, 10 * d, q); q.color = -1; q.textSize = 14 * d; c.drawText("22:03", 16 * d, 19 * d, q); c.drawText("Carnavalito", 72 * d, 19 * d, q); q.color = Color.BLACK; c.drawCircle(w / 2f, 12 * d, 11 * d, q)
        val r = n.frame!!.r; assertTrue("adentro $r", r.left >= 0 && r.top >= 0 && r.right <= n.room.wide && r.bottom <= n.room.whole); if (n.dock == Dock.LEFT && !n.loose) { assertEquals("pegada al borde", 0, n.params.x); if (!s.islandThin) assertTrue("debajo de la barra: ${n.params.y}", n.params.y >= n.room.bar); assertTrue("entra", r.bottom <= n.room.tall) }
        val z = c.save(); c.translate(n.params.x.toFloat(), n.params.y.toFloat()); f.draw(c); c.restoreToCount(z); n.raft?.let { b -> val k = c.save(); c.translate(b.spot.x.toFloat(), b.spot.y.toFloat()); b.draw(c); c.restoreToCount(k) }
        File(System.getProperty("user.dir"), "$name.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun talk() = set { copy(phase = Phase.LISTENING, aloud = true) }

    @Test fun charla() {
        s.islandStays = true; set { copy(phase = Phase.WAITING) }; assertEquals(Island.Kind.IDLE, n.kind); talk(); idle(900); assertNull("hablando se hunde", n.frame); assertNull("la burbuja no sale con la isla", b.frame)
        set { copy(phase = Phase.SPEAKING, said = "¿Qué tengo mañana?", reply = Message(false, "Mañana tenés dentista a las 10.")) }; assertNull(n.frame)
        set { copy(phase = Phase.WAITING) }; idle(900); assertNotNull("al terminar vuelve", n.frame); assertEquals(Island.Kind.IDLE, n.kind); assertFalse(n.open)
        // Si quedó algo para mirar, vuelve abierta.
        talk(); idle(900); assertNull(n.frame); set { copy(phase = Phase.SPEAKING, reply = Message(false, "Mirá esto.", listOf("Nota" to "https://x.y"))) }; set { copy(phase = Phase.WAITING) }; idle(900); assertEquals(Island.Kind.TALK, n.kind); assertTrue(n.open); shot("i1-queda"); assertEquals(emptyList<String>(), small()); tap("Ver en grande"); assertNotNull(b.frame); b.dismiss(); idle(900); n.fold(); idle(900); assertEquals(Island.Kind.IDLE, n.kind)
        // En la charla de la app no hace falta: ahí está la llamada.
        MainActivity.visible = true; talk(); idle(900); assertNull(n.frame)
    }
    @Test fun pregunta() { talk(); set { copy(phase = Phase.LISTENING, asking = "¿Le mando a Duet «comprá pan»?") }; assertEquals(Island.Kind.ASK, n.kind); shot("i3-pregunta"); assertEquals(emptyList<String>(), small()); n.fold(); idle(); assertEquals("una pregunta no se esconde", Island.Kind.ASK, n.kind)
        val a = all(root).filterIsInstance<Button>().first(); a.performClick(); assertEquals("contesta ${a.text}", did.last()) }
    @Test fun avisos() {
        set { copy(phase = Phase.WAITING) }; assertNull(n.frame); val man = app.getSystemService(android.app.NotificationManager::class.java); val h = Habit("a", "Tomar agua", "agua", goal = 2, cue = "después de almorzar", born = java.time.LocalDate.now().toEpochDay() - 3); Book.reset(); Book.get(app).change { put(h) }
        Reminders.remind(app, h); idle(900); assertEquals(Island.Kind.NEWS, n.kind); shot("i4-aviso"); assertEquals(emptyList<String>(), small()); assertTrue(has("Tomar agua") && has("Sumar una"))
        val x = shadowOf(man).allNotifications.last(); assertEquals("el del sistema no suena ni la tapa", android.app.Notification.GROUP_ALERT_SUMMARY, x.groupAlertBehavior)
        tap("Sumar una"); assertNull(n.frame); assertEquals(1, shadowOf(app).broadcastIntents.count { it.action == Reminders.DONE })
        // Apagados, o con el teléfono bloqueado, va el aviso de siempre.
        s.islandNews = false; Reminders.remind(app, h); idle(); assertNull(n.frame); assertEquals(android.app.Notification.GROUP_ALERT_ALL, shadowOf(man).allNotifications.last().groupAlertBehavior); s.islandNews = true
        shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(true); Reminders.remind(app, h); idle(); assertNull(n.frame); assertEquals(android.app.Notification.GROUP_ALERT_ALL, shadowOf(man).allNotifications.last().groupAlertBehavior)
        shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(false); assertEquals("Ahí la tenés", Island.demo(app)); idle(900); shot("i5-prueba"); idle(8000); idle(900); assertNull(n.frame)
    }
    @Test fun foco() {
        set { copy(phase = Phase.WAITING) }; Shelf.get(app).change { put(Plan("p", "Informe semanal", 23 * 60 + 58, days = (1..7).toSet())) }; Focus.pick("", "Trabajar en el proyecto", 25); Focus.start(app); idle(900); assertEquals(Island.Kind.FOCUS, n.kind); assertFalse(n.open); shot("i6-foco"); assertTrue(all(root).mapNotNull(::name).any { it.startsWith("24:") || it == "25:00" })
        n.unfold(); idle(900); Thread.sleep(150); idle(); shot("i7-foco"); assertEquals(emptyList<String>(), small()); assertTrue(has("Informe semanal")); tap("Pausar"); assertTrue(Focus.paused); assertTrue(has("En pausa")); tap("Seguir"); assertFalse(Focus.paused); assertTrue(Focus.on)
        // Los avisos pasan por encima y después vuelve.
        Island.demo(app); idle(900); assertEquals(Island.Kind.NEWS, n.kind); n.fold(); idle(900); assertEquals(Island.Kind.FOCUS, n.kind); n.unfold(); idle(900); tap("Ya terminé"); assertFalse(Focus.on); assertNull(n.frame)
        assertEquals(0, shadowOf(app.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.count { it.operation != null && shadowOf(it.operation).savedIntent.action == Bell.TIMER })
    }
    @Test fun demas() {
        set { copy(phase = Phase.WAITING) }; s.islandStays = true; Island.refresh(); idle(900); assertEquals(Island.Kind.IDLE, n.kind); shot("i8-quieta"); tap("ADA. Tocá para abrir"); Thread.sleep(150); idle(900); shot("i9-panel"); assertEquals(emptyList<String>(), small()); tap("Hablar"); assertEquals("hablar", did.last())
        s.islandStays = false; idle(10_000); Island.refresh(); idle(900); assertNull(n.frame); app.sendBroadcast(Intent(Intent.ACTION_POWER_CONNECTED)); idle(900); assertEquals(Island.Kind.POWER, n.kind); shot("i10-carga"); idle(5000); idle(900); assertNull(n.frame)
        // Música: con el dato puesto a mano, porque acá no suena nada.
        Island::class.java.getDeclaredField("playing").apply { isAccessible = true }.setBoolean(n, true); Island.refresh(); idle(900); assertEquals(Island.Kind.MUSIC, n.kind); shot("i11-musica"); tap("Sonando. Tocá para los controles"); shot("i12-musica"); assertEquals(emptyList<String>(), small()); tap("Pausar"); by("Siguiente"); by("Anterior")
        Island::class.java.getDeclaredField("playing").apply { isAccessible = true }.setBoolean(n, false); Island.refresh(); idle(900); assertTrue("pausada desde acá, sigue abierta", n.open); n.fold(); idle(900); assertEquals("y queda para seguir", Island.Kind.MUSIC, n.kind); idle(310_000); assertNull(n.frame)
        s.island = false; talk(); assertNull(n.frame); assertNotNull("sin isla vuelve la burbuja", b.frame)
    }
    private fun drag(x: Float, y: Float, ms: Int = 120) { val f = root; val t = android.os.SystemClock.uptimeMillis(); val x0 = n.params.x + n.params.width / 2f; val y0 = n.params.y + n.params.height / 2f
        fun go(a: Int, dx: Float, dy: Float, k: Int) { val e = MotionEvent.obtain(t, t + k, a, x0 + dx, y0 + dy, 0).apply { offsetLocation(-n.params.x.toFloat(), -n.params.y.toFloat()) }; f.dispatchTouchEvent(e); e.recycle() }; go(MotionEvent.ACTION_DOWN, 0f, 0f, 0); for (i in 1..6) go(MotionEvent.ACTION_MOVE, x * i / 6, y * i / 6, i * 16); go(MotionEvent.ACTION_UP, x, y, ms); idle(900) }
    /** Se abre y se guarda deslizando, se lleva a otra altura y trae atajos y menú. */
    @Test fun costado() {
        set { copy(phase = Phase.WAITING) }; s.islandStays = true; Island.refresh(); idle(900); lay(); val at = n.params.y; val mid = (at + n.params.height / 2f) / n.room.tall; assertTrue("a un cuarto: $mid", mid in 0.18f..0.3f)
        drag(200f, 5f); assertTrue(n.open); assertEquals("crece hacia abajo", at, n.params.y); lay(); drag(-200f, 5f); assertFalse(n.open)
        lay(); drag(4f, 600f, 500); assertFalse("arrastrar no abre", n.open); assertEquals(at + 600, n.params.y); assertTrue(s.islandAt > 0.4f); n.unfold(); shot("k0-abajo"); n.fold(); idle(900); assertEquals("vuelve ahí", (at + 600).toFloat(), n.params.y.toFloat(), 2f)
        s.islandAt = 0.25f; n.fold(); idle(900); n.unfold(); idle(900); shot("k1-corto"); assertFalse(has("Linterna")); assertFalse("lo de cada tanto va en Más", has("Apagar ADA")); by("Hablar"); val low = n.frame!!.r.height(); tap("Más opciones"); shot("k2-mas"); assertNotNull(n.raft); assertEquals("el panel no cambia", low, n.frame!!.r.height(), 2f); for (x in listOf("Hablar", "Concentrarme", "Abrir ADA", "Dejar solo la barrita", "Apagar ADA") + Widgets.chosen(app).map { it.about }) by(x); tap("Menos opciones"); assertNull(n.raft); assertEquals(low, n.frame!!.r.height(), 2f); tap("Más opciones"); assertEquals(emptyList<String>(), small())
        tap("Abrir ADA"); assertEquals(MainActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className); assertFalse(n.open); n.unfold(); idle(900); tap("Más opciones"); tap("Dejar solo la barrita"); idle(900); barrita()
        
        talk(); idle(900); assertNull(n.frame)
    }
    /** Escondida queda una rayita gris angosta que abre el menú, en cualquier borde, y se vuelve a mostrar desde ahí. */
    private fun barrita() { val d = 3; assertNotNull(n.frame); assertTrue(s.islandThin); val f = n.frame!!; fun check(k: String) { assertEquals(k, 1f, f.thin, 0f); assertTrue("$k ${f.r}", (Dock.corner(n.dock) || minOf(f.r.width(), f.r.height()) <= 6 * d) && maxOf(f.r.width(), f.r.height()) <= 91 * d && f.r.left >= 0 && f.r.top >= 0 && f.r.right <= n.room.wide && f.r.bottom <= n.room.whole) }
        check("izquierda"); assertTrue("deja libre lo de atrás ${n.params.width}", n.params.width <= 36 * d); shot("w0-barrita"); lay(); n.unfold(); idle(900); assertTrue(n.open); assertEquals(0f, f.thin, 0f); shot("w1-menu"); n.fold(); idle(900); check("vuelve")
        val w = n.room.wide.toFloat(); val h = n.room.whole.toFloat()
        for ((k, p) in listOf(Dock.RIGHT to (w to h * 0.4f), Dock.TOP to (w / 2 to 0f), Dock.BOTTOM to (w / 2 to h), Dock.FREE to (w / 2 to h * 0.45f), (Dock.TOP or Dock.LEFT) to (0f to 0f), Dock.LEFT to (0f to h * 0.3f))) { lay(); to(p.first, p.second); assertEquals(k, n.dock); assertFalse(n.open); check("borde $k"); shot("w2-$k") }
        riel(); lay(); to(0f, h * 0.3f); lay(); val e = n.frame!!; for (a in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) e.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 30, a, 2f, e.height / 2f, 0)); idle(900); assertTrue("tocar el borde la abre", n.open)
        tap("Más opciones"); tap("Dejar la pestaña a la vista"); idle(900); assertFalse(s.islandThin); assertFalse(n.open); assertEquals(0f, n.frame!!.thin, 0f)
    }
    /** Dobla en las esquinas y rodea la cámara, y al arrastrarla se va doblando de a poco. */
    private fun riel() { fun room(top: Rect, low: Int, eye: Rect = Rect()) { val r = n.room; Island::class.java.getDeclaredField("room").apply { isAccessible = true }.set(n, Island.Room(84, r.wide, r.whole - low, 0, eye, 0, Rect(), r.whole, top, Rect(), FloatArray(4) { 100f })) }
        val r0 = n.room; val w = r0.wide.toFloat(); val h = r0.whole.toFloat(); room(Rect((w / 2 - 47).toInt(), 0, (w / 2 + 47).toInt(), 80), 45)
        lay(); to(0f, 0f); assertEquals(Dock.LEFT or Dock.TOP, n.dock); var f = n.frame!!; assertTrue("en L ${f.r}", f.r.width() > 90 && f.r.height() > 90); assertTrue("se agarra debajo de la barra de estado", n.params.y + n.params.height > 84 + 40); shot("w3-L")
        lay(); to(w / 2, 0f); assertEquals(Dock.TOP, n.dock); f = n.frame!!; assertTrue("en U ${f.r}", f.r.bottom > 80 && f.r.bottom < 80 + 30 && f.r.top < 20); assertEquals(w / 2, f.r.centerX(), 6f); shot("w3-U"); n.unfold(); idle(900); assertTrue(n.open); n.fold(); idle(900); assertTrue("vuelve a la cámara", f.r.bottom > 80)
        lay(); to(w, h); assertEquals(Dock.RIGHT or Dock.BOTTOM, n.dock); shot("w3-abajo"); lay(); to(w / 2, h); f = n.frame!!; assertTrue("por arriba de la rayita de Android ${f.r}", f.r.bottom <= h - 45 + 10); shot("w3-medio")
        // A media esquina, un brazo más largo que el otro.
        lay(); to(0f, h * 0.3f); lay(); to(0f, 150f); f = n.frame!!; assertEquals(Dock.LEFT, n.dock); assertTrue("${f.r}", f.r.width() in 18f..80f && f.r.height() > 150); shot("w3-apenas")
        Island::class.java.getDeclaredField("room").apply { isAccessible = true }.set(n, r0) }
    private fun to(x: Float, y: Float) { val f = n.frame!!; val r = f.r; val c = if (f.thin == 1f) f.mid() else android.graphics.PointF(r.centerX(), r.centerY()); drag(x - c.x, y - c.y, 600); idle(900) }
    /** Se lleva a los cuatro bordes, a las cuatro esquinas y suelta, cerrada y abierta, y queda guardado dónde. */
    @Test fun lados() {
        set { copy(phase = Phase.WAITING) }; s.islandStays = true; Island.refresh(); idle(900); lay(); val w = n.room.wide.toFloat(); val h = n.room.whole.toFloat(); val x = w * 0.5f; val y = h * 0.45f
        val all = listOf(Triple("der", Dock.RIGHT, w to y), Triple("arriba", Dock.TOP, x to 0f), Triple("abajo", Dock.BOTTOM, x to h), Triple("suelta", Dock.FREE, x to y), Triple("ai", Dock.TOP or Dock.LEFT, 0f to 0f), Triple("ad", Dock.TOP or Dock.RIGHT, w to 0f), Triple("bd", Dock.BOTTOM or Dock.RIGHT, w to h), Triple("bi", Dock.BOTTOM or Dock.LEFT, 0f to h), Triple("izq", Dock.LEFT, 0f to y))
        for ((name, dock, p) in all) { to(p.first, p.second); assertEquals(name, dock, n.dock); assertEquals(name, dock, s.islandDock); assertFalse("$name: arrastrar no abre", n.open); assertFalse(n.loose); assertTrue("$name: la ventana queda chica ${n.params.width}x${n.params.height}", n.params.width < w * 0.7f && n.params.height < h * 0.3f); assertTrue(name, n.params.width >= 47 * 3 && n.params.height >= 47 * 3)
            val r = n.frame!!.r; if (Dock.has(dock, Dock.LEFT)) assertEquals(0f, r.left, 1f); if (Dock.has(dock, Dock.RIGHT)) assertEquals(w, r.right, 1f); if (Dock.has(dock, Dock.TOP)) assertEquals(0f, r.top, 1f); if (Dock.has(dock, Dock.BOTTOM)) assertEquals(h, r.bottom, 1f)
            shot("q-$name-0"); n.unfold(); idle(900); lay(); assertEquals("$name: abierta sigue ahí", dock, n.dock); assertEquals(name, emptyList<String>(), small()); shot("q-$name-1"); n.fold(); idle(900) }
        // Abierta también se mueve, y sigue abierta.
        n.unfold(); idle(900); lay(); to(w, y); assertTrue(n.open); assertEquals(Dock.RIGHT, n.dock); drag(200f, 5f); assertFalse("un gesto hacia el borde la guarda", n.open)
        // Al sacarla y volverla a poner, vuelve ahí.
        app.onConfigurationChanged(app.resources.configuration); idle(900); assertEquals(Dock.RIGHT, n.dock); assertEquals(w, n.frame!!.r.right, 1f)
    }
    /** El hilo que la une al borde mientras se despega. */
    @Test fun despega() {
        set { copy(phase = Phase.WAITING) }; s.islandStays = true; Island.refresh(); idle(900); lay(); val t = android.os.SystemClock.uptimeMillis(); val x = 20f; val y = n.params.y + 100f
        fun go(a: Int, dx: Float, k: Int) { val e = MotionEvent.obtain(t, t + k, a, x + dx, y, 0).apply { offsetLocation(-n.params.x.toFloat(), -n.params.y.toFloat()) }; root.dispatchTouchEvent(e); e.recycle(); idle(300); lay() }
        go(MotionEvent.ACTION_DOWN, 0f, 0); for ((i, dx) in listOf(60f, 110f, 150f, 190f, 240f).withIndex()) { go(MotionEvent.ACTION_MOVE, dx, 100 * (i + 1)); shot("p$i") }; assertTrue(n.loose); go(MotionEvent.ACTION_UP, 240f, 900); idle(900); assertFalse(n.loose)
    }
    /** Con tapa, el panel toma sus colores. */
    @Test fun tapa() {
        set { copy(phase = Phase.WAITING) }; val a = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); Canvas(a).apply { drawColor(0xFFE2552B.toInt()); drawCircle(220f, 90f, 70f, Paint().apply { color = 0xFF1F6FB2.toInt() }) }
        Songs.last = Songs.Playing(Song("Carnavalito", "Los de Jujuy"), a); Island::class.java.getDeclaredField("playing").apply { isAccessible = true }.setBoolean(n, true); Island.refresh(); Island.tune(); idle(900); shot("t0-tapa"); assertTrue(n.track!!.tint != null); n.unfold(); idle(900); lay(); shot("t1-tapa"); assertTrue(has("Carnavalito")); assertEquals(emptyList<String>(), small()); assertFalse(has("YouTube"))
        // De dónde sale, con su nombre, y los auriculares con su batería debajo de los botones.
        val am = shadowOf(app.getSystemService(android.media.AudioManager::class.java)); am.setOutputDevices(listOf(org.robolectric.shadows.AudioDeviceInfoBuilder.newBuilder().setType(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build())); val name = Auris.now(app)!!.name; assertTrue("sin permiso, solo el nombre", Auris.now(app)!!.asks)
        Songs.from = Phone.MUSIC to android.os.SystemClock.elapsedRealtime(); Island.tune(); idle(900); lay(); shot("t2-tapa"); assertTrue(has("En YouTube Music")); assertTrue(has("Tocá para ver la batería")); assertEquals(emptyList<String>(), small())
        all(root).first { it.hasOnClickListeners() && name(it)?.contains("batería") == true }.performClick(); idle(900); assertEquals(MainActivity.BUDS, shadowOf(app).nextStartedActivity.action)
        shadowOf(app).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT); val ad = app.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter; val dev = org.robolectric.shadows.ShadowBluetoothDevice.newInstance("00:11:22:33:44:55"); shadowOf(dev).apply { setName(name); setConnected(true); setBatteryLevel(80) }; shadowOf(ad).setBondedDevices(setOf(dev)); assertEquals(80, Auris.now(app)!!.all); assertFalse(Auris.now(app)!!.sides)
        for ((k, v) in listOf(10 to "75", 11 to "82")) android.bluetooth.BluetoothDevice::class.java.getMethod("setMetadata", Int::class.javaPrimitiveType, ByteArray::class.java).invoke(dev, k, v.toByteArray()); assertEquals(75 to 82, Auris.now(app)!!.run { left to right }); Songs.from = Phone.YOUTUBE to android.os.SystemClock.elapsedRealtime(); Island.tune(); idle(900); n.unfold(); idle(900); lay(); shot("t3-tapa"); assertTrue(has("En YouTube.")); assertTrue(has("Izquierdo 75 por ciento, derecho 82")); by("L 75% - R 82%")
        am.setOutputDevices(emptyList()); assertNull(Auris.now(app)); Songs.last = null; Songs.from = null
        Island::class.java.getDeclaredField("playing").apply { isAccessible = true }.setBoolean(n, false)
    }
    /** Música que no puso ADA: sin el acceso lo ofrece, con él muestra tema y tapa, y cambia sola con el tema. */
    @Test fun queSuena() {
        set { copy(phase = Phase.WAITING) }; Songs.last = null; val f = Island::class.java.getDeclaredField("playing").apply { isAccessible = true }; f.setBoolean(n, true); val ses = android.media.session.MediaSession(app, "x")
        fun song(t: String, c: Int) = android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, t).putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Alguien").putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }).build()
        val m = android.media.session.MediaController(app, ses.sessionToken); val sm = shadowOf(m); sm.setPackageName(Phone.MUSIC); sm.setMetadata(song("Phobia", 0xFF2255CC.toInt())); sm.setPlaybackState(android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f).build()); shadowOf(app.getSystemService(android.media.session.MediaSessionManager::class.java)).addController(m)
        shadowOf(app.packageManager).addServiceIfNotPresent(android.content.ComponentName(app, Tunes::class.java))
        Island.tune(); idle(900); n.unfold(); idle(900); lay(); assertTrue(has("Sonando ahora")); assertFalse(has("Phobia")); shot("s0-pide"); assertEquals(emptyList<String>(), small()); tap("Ver canción y tapa"); assertEquals(MainActivity.TUNES, shadowOf(app).nextStartedActivity.action)
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", android.content.ComponentName(app, Tunes::class.java).flattenToString()); Island.tune(); idle(900); n.unfold(); idle(900); lay(); shot("s1-phobia"); by("Phobia"); assertTrue(has("En YouTube Music")); assertTrue(n.track!!.tint != null); assertFalse(has("Ver canción y tapa"))
        sm.setMetadata(song("Otro tema", 0xFFCC4422.toInt())); sm.executeOnMetadataChanged(m.metadata!!); idle(900); lay(); by("Otro tema"); assertFalse(has("Phobia"))
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", ""); f.setBoolean(n, false); ses.release()
    }
    /** El reproductor: la tapa de fondo, la barra, me gusta y descargar. No se cierra al usarlo ni parpadea al cambiar. */
    @Test fun reproductor() {
        set { copy(phase = Phase.WAITING) }; Songs.last = null; val f = Island::class.java.getDeclaredField("playing").apply { isAccessible = true }; f.setBoolean(n, true); val ses = android.media.session.MediaSession(app, "x")
        fun art(c1: Int, c2: Int) = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(c1); val p = Paint(1); p.color = c2; for (i in 0..5) drawCircle(40f + i * 50, 60f + (i * 83) % 200, 34f, p); p.color = -1; drawCircle(230f, 80f, 26f, p) } }
        fun song(t: String, b: Bitmap?) = android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, t).putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "natori").putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, 194_000).apply { if (b != null) putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, b) }.build()
        fun play(st: Int, at: Long, like: String) = android.media.session.PlaybackState.Builder().setState(st, at, 1f).setActions(android.media.session.PlaybackState.ACTION_SEEK_TO).addCustomAction(like, like, R.drawable.ic_heart).build()
        val on = android.media.session.PlaybackState.STATE_PLAYING; val m = android.media.session.MediaController(app, ses.sessionToken); val sm = shadowOf(m); sm.setPackageName(Phone.SPOTIFY); sm.setSessionActivity(android.app.PendingIntent.getActivity(app, 0, Intent("abrir.spotify"), android.app.PendingIntent.FLAG_IMMUTABLE)); sm.setMetadata(song("Overdose", art(0xFF8A2A14.toInt(), 0xFFD9793A.toInt()))); sm.setPlaybackState(play(on, 38_000, "Like")); shadowOf(app.getSystemService(android.media.session.MediaSessionManager::class.java)).addController(m)
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", android.content.ComponentName(app, Tunes::class.java).flattenToString()); Island.tune(); idle(900); shot("r0-cerrada"); n.unfold(); idle(900); lay(); shot("r1-overdose"); by("Overdose"); assertTrue(has("En Spotify")); assertTrue(has("3:14")); assertEquals(emptyList<String>(), small()); by("Me gusta"); by("Descargar")
        fun light(): Float { lay(); val r = root; val b = Bitmap.createBitmap(r.width, r.height, Bitmap.Config.ARGB_8888); r.draw(Canvas(b)); val q = n.frame!!.r; var s = 0f; for (i in 1..20) s += Color.luminance(b.getPixel((q.right - n.params.x - 12 - i).toInt(), (q.top - n.params.y + 80 + i * 9).toInt())); return s / 20 }
        val player = all(root).first { it is Island.Player }; val base = light(); assertTrue("se ve la tapa $base", base > 0.02f)
        // Siguiente: primero llega el nombre y después la tapa. En ningún cuadro se apaga, y el panel es el mismo.
        by("Siguiente").performClick(); f.setBoolean(n, false); set { copy(line = "x") }; assertTrue("sigue abierto entre temas", n.open); f.setBoolean(n, true); assertTrue(n.open); sm.setMetadata(song("Phobia", null)); sm.executeOnMetadataChanged(m.metadata!!); val seen = ArrayList<Float>(); repeat(6) { ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); seen += light() }
        sm.setMetadata(song("Phobia", art(0xFF1C4FA8.toInt(), 0xFF5FB3E8.toInt()))); sm.executeOnMetadataChanged(m.metadata!!); repeat(16) { ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); seen += light() }; println("LUZ $base $seen"); assertTrue("$seen", seen.all { it > base * 0.45f }); idle(900); by("Phobia"); assertSame(player, all(root).first { it is Island.Player }); shot("r2-phobia")
        // Más opciones: se estira sin fundirse.
        by("Más opciones").performClick(); val more = ArrayList<Float>(); repeat(12) { ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); more += light() }; println("LUZ mas $more"); assertTrue("$more", more.all { it > 0.01f }); assertEquals(1f, player.alpha); idle(900); shot("r3-mas"); assertSame(player, all(root).first { it is Island.Player }); assertEquals(emptyList<String>(), small()); tap("Menos opciones")
        // Lo que se toca adentro no la cierra, ni con el tiempo.
        tap("Pausar"); sm.setPlaybackState(play(android.media.session.PlaybackState.STATE_PAUSED, 40_000, "Undo like")); f.setBoolean(n, false); Island.refresh(); Island::class.java.getDeclaredMethod("buds").apply { isAccessible = true }.invoke(n); idle(20_000); lay(); assertTrue("en pausa sigue abierta", n.open); assertEquals(Island.Kind.MUSIC, n.kind); by("Reproducir"); by("Sacar el me gusta"); shot("r4-pausa")
        tap("Descargar"); assertTrue(n.open); assertTrue(has("Tocá otra vez")); idle(5000); assertFalse(has("Tocá otra vez"))
        // La barra: arrastrarla no mueve la pestaña.
        val seek = by("Por dónde va"); val at = IntArray(2); lay(); var x = 0f; var y = 0f; var v: View = seek; while (v !== root) { x += v.left + v.translationX; y += v.top + v.translationY; v = v.parent as View }; at[0] = x.toInt(); val t0 = android.os.SystemClock.uptimeMillis(); val was = RectF(n.frame!!.r)
        for ((i, z) in listOf(0 to 0.2f, 1 to 0.4f, 2 to 0.6f, 3 to 0.75f, 4 to 0.75f).withIndex().map { (i, q) -> i to q.second }) { val e = MotionEvent.obtain(t0, t0 + i * 40, if (i == 0) MotionEvent.ACTION_DOWN else if (i == 4) MotionEvent.ACTION_UP else MotionEvent.ACTION_MOVE, x + seek.width * z, y + seek.height / 2f, 0); val ok = root.dispatchTouchEvent(e); if (i == 3) assertTrue("muestra a dónde va", has("2:2")); e.recycle() }; idle(900); assertEquals(was, n.frame!!.r); assertTrue(n.open)
        for (d in listOf(Dock.RIGHT, Dock.TOP, Dock.BOTTOM, Dock.FREE)) { s.islandDock = d; n.close(); n = Island(app, s, acts, b); f.setBoolean(n, true); Island.tune(); idle(900); n.unfold(); idle(900); lay(); shot("r5-lado$d") }
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", ""); f.setBoolean(n, false); ses.release()
    }
    /** Apagar y prender la pantalla: vuelve, aunque Android tarde en decir que está libre o no haya bloqueo. */
    @Test fun vuelveAlDesbloquear() {
        set { copy(phase = Phase.WAITING) }; s.islandStays = true; Island.refresh(); idle(900); assertNotNull(n.frame); val g = shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)); val p = shadowOf(app.getSystemService(android.os.PowerManager::class.java))
        p.turnScreenOn(false); g.setKeyguardLocked(true); app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); idle(900); assertNotNull("queda puesta debajo del bloqueo", n.frame); assertFalse(n.open)
        p.turnScreenOn(true); app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON)); idle(5000); assertNotNull(n.frame); val old = n.frame
        app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT)); idle(200); assertNotNull(n.frame); assertNotSame("al desbloquear se pone de nuevo", old, n.frame); g.setKeyguardLocked(false); idle(2500); assertNotNull(n.frame)
        // Si Android la saca sin avisar, vuelve sola.
        app.getSystemService(WindowManager::class.java).removeViewImmediate(n.frame); idle(5000); assertTrue(n.frame!!.isAttachedToWindow)
        p.turnScreenOn(false); app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); idle(900); p.turnScreenOn(true); idle(5000); assertNotNull("sin ningún aviso también", n.frame)
    }
    /** Acostado se acomoda solo en el borde izquierdo, y lo de adentro esquiva la cámara. */
    @Test fun acostado() {
        fun turn(q: String) { RuntimeEnvironment.setQualifiers(q); app.onConfigurationChanged(app.resources.configuration); idle(900); lay() }
        set { copy(phase = Phase.WAITING) }; s.islandStays = true; Island.refresh(); idle(900); lay(); turn("+land"); assertNotNull(n.frame); assertTrue(n.room.flat); shot("j0-quieta")
        fun eye() { val r = n.room; Island::class.java.getDeclaredField("room").apply { isAccessible = true }.set(n, Island.Room(r.bar, r.wide, r.tall, 0, Rect(0, r.tall / 2 - 40, 90, r.tall / 2 + 40))); Island::class.java.getDeclaredField("made").apply { isAccessible = true }.set(n, null); Island.refresh(); idle(900) }
        eye(); n.unfold(); idle(900); tap("Más opciones"); lay(); for (x in listOf("Hablar", "Abrir ADA", "Dejar solo la barrita") + Widgets.chosen(app).map { it.about }) by(x); assertEquals(emptyList<String>(), small()); shot("j1-panel")
        val at = IntArray(2); by("Hablar").getLocationInWindow(at); assertTrue("esquiva la cámara: ${at[0]}", at[0] >= 90)
        n.fold(); idle(900); s.islandAt = 0.5f; eye(); shot("j2-camara"); s.islandAt = 0.25f
        talk(); idle(900); assertNull(n.frame); set { copy(asking = "¿Le mando a Duet «comprá pan»?") }; shot("j5-pregunta"); by("No")
        set { copy(phase = Phase.WAITING, aloud = false, asking = null) }; idle(70_000); turn("+port"); assertNotNull(n.frame); assertFalse(n.room.flat); shot("j6-parado")
    }
    @Test @Config(qualifiers = "es-w360dp-h740dp-xhdpi", fontScale = 1.3f) fun chico() { set { copy(phase = Phase.WAITING) }; Focus.pick("", "Trabajar en el proyecto largo", 25); Focus.start(app); idle(900); shot("j0-foco"); n.unfold(); idle(900); shot("j1-foco"); Focus.stop(app) }
    /** La llamada por encima de otra app: el anillo que sube y baja, el globo, los tres botones y la luz. */
    @Test fun globo() {
        Assume.assumeTrue(true); val did = ArrayList<String>(); val h = Halo(app, { did += "colgar" }, { did += "chat" }, { did += "mic" }, { did += if (it) "abajo" else "arriba"; set { copy(low = it) } }, { did += "cortar" }); val w = shadowOf(app.getSystemService(WindowManager::class.java)) as ShadowWindowManagerImpl
        fun picture(name: String) { repeat(80) { ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS); if (it % 8 == 0) Thread.sleep(10) }; val m0 = app.resources.displayMetrics; val b = Bitmap.createBitmap(m0.widthPixels, m0.heightPixels, Bitmap.Config.ARGB_8888); val c = Canvas(b); val q = Paint(1); q.shader = LinearGradient(0f, 0f, 0f, b.height.toFloat(), 0xFF2A5D8F.toInt(), 0xFFF2F4F6.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), q)
            for (v in w.views) { val p = v.layoutParams as WindowManager.LayoutParams; val pw = if (p.width < 0) b.width else p.width; val ph = if (p.height < 0) b.height else p.height
                v.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); v.layout(0, 0, pw, ph)
                val x = if (p.gravity and Gravity.BOTTOM == Gravity.BOTTOM) (b.width - pw) / 2f + p.x else p.x.toFloat(); val y = if (p.gravity and Gravity.BOTTOM == Gravity.BOTTOM) (b.height - ph - p.y - 24 * m0.density) else p.y.toFloat()
                val z = c.saveLayerAlpha(x, y, x + pw, y + ph, (p.alpha.coerceIn(0f, 1f) * v.alpha * 255).toInt()); c.translate(x, y); v.draw(c); c.restoreToCount(z) }
            File(System.getProperty("user.dir"), "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        fun at(t: String) = w.views.first { it.contentDescription == t }
        talk(); h.show(true, Shine.CALL); idle(); (w.views.first { it is HaloView } as HaloView).dock = app.resources.displayMetrics.run { heightPixels - 92 * density }; set { copy(hearing = Hearing("Che, fijate si mañana tengo algo a la tarde y recordame", "comprar pan y leche cuando salga del trabajo")) }; picture("g1-digo")
        val grip = { w.views.first { it.contentDescription?.startsWith("Anillo") == true } }; val big = w.views.filter { it is android.widget.ImageView }; assertEquals(3, big.size); for (v in big) { val p = v.layoutParams; assertTrue(p.width >= 48 * 3 && p.height >= 48 * 3) }
        at("Terminar la llamada").performClick(); at("Escribir").performClick(); at("Silenciarme").performClick(); assertEquals(listOf("colgar", "chat", "mic"), did)
        // El anillo baja con el dedo, se queda abajo y ahí se ve el globo; para arriba, vuelve al medio.
        val halo = w.views.first { it is HaloView } as HaloView; fun pull(dy: Float) { val g = grip(); val t0 = android.os.SystemClock.uptimeMillis(); fun go(a: Int, y: Float, k: Int) { val e = MotionEvent.obtain(t0, t0 + k, a, 300f, 900f + y, 0); g.dispatchTouchEvent(e); e.recycle() }; go(MotionEvent.ACTION_DOWN, 0f, 0); for (i in 1..8) go(MotionEvent.ACTION_MOVE, dy * i / 8, i * 40); go(MotionEvent.ACTION_UP, dy, 330) }
        assertEquals(0f, halo.pos, 0.01f); val y0 = (grip().layoutParams as WindowManager.LayoutParams).y; pull(1100f); h.show(true, Shine.CALL); picture("g2-bajo"); assertEquals(1f, halo.pos, 0.01f); assertEquals("abajo", did.last()); assertTrue((grip().layoutParams as WindowManager.LayoutParams).run { y > y0 + 500 && width < 80 * 3 })
        set { copy(phase = Phase.SPEAKING, hearing = Hearing(), saying = "Mañana tenés dentista a las 4 de la tarde.") }; h.show(true, Shine.CALL); picture("g2-dice"); grip().performClick(); assertEquals("cortar", did.last())
        set { copy(phase = Phase.LISTENING, saying = "", muted = true, sharing = true) }; h.show(true, Shine.CALL); picture("g3-mudo"); at("Volver a escucharme"); set { copy(muted = false) }; h.show(true, Shine.CALL); picture("g3-pantalla")
        pull(-1100f); h.show(true, Shine.CALL); picture("g3-arriba"); assertEquals("arriba", did.last()); assertEquals(0f, halo.pos, 0.01f); grip().performClick(); assertEquals("tocarlo también lo baja", "abajo", did.last())
        h.show(false); picture("g4-nada"); assertTrue("no queda nada puesto", w.views.none { it is HaloView || it.contentDescription == "Terminar la llamada" }); h.close(); idle()
    }
}
