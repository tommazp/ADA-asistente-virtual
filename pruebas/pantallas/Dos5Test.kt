package app.ada.movil
import android.app.*
import android.content.*
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import app.ada.movil.core.llm.Msg
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
/** De la 2.5: el puente con Duet, el día, las listas y la copia. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos5Test {
    @After fun out() { Book.reset(); Shelf.reset(); app.filesDir.listFiles()?.filter { it.name.endsWith(".json") }?.forEach { it.delete() } }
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

    private fun press(w: View, t: String) { val v = all(w).firstOrNull { it.isShown && it.contentDescription?.toString() == t } ?: all(w).firstOrNull { it.isShown && (it as? TextView)?.text?.toString() == t } ?: throw AssertionError("no está «$t» en ${texts(w)} / ${all(w).filter { it.isShown }.mapNotNull { it.contentDescription }}"); v.performClick(); idle() }
    private val rest = "http://127.0.0.1:8099/supabase/rest/v1/"
    private fun http(m: String, u: String, b: String? = null): String { val c = java.net.URL(rest + u).openConnection(java.net.Proxy.NO_PROXY) as java.net.HttpURLConnection; c.requestMethod = m; if (b != null) { c.doOutput = true; c.outputStream.use { it.write(b.toByteArray()) } }; return c.inputStream.use { it.readBytes().decodeToString() } }
    private fun row(id: String, t: String, x: String, vararg f: Pair<String, Any?>) { val j = org.json.JSONObject().put("id", id).put("clave", id).put("titulo", t).put("texto", x).put("tipo", "pendiente").put("prioridad", 1); f.forEach { j.put(it.first, it.second) }; http("POST", "avisos_duet", j.toString()) }
    private fun sent() = org.json.JSONArray(http("GET", "para_duet")).let { a -> List(a.length()) { a.getJSONObject(it) } }
    private fun far(id: String) = org.json.JSONArray(http("GET", "avisos_duet?id=eq.$id")).getJSONObject(0)
    private fun cloud() { http("DELETE", "avisos_duet"); http("DELETE", "para_duet"); val s = Store(app); s.cloudUrl = "http://127.0.0.1:8099/supabase"; s.cloudKey = "sb_publishable_x"; s.cloudOn = true; s.duet = true; s.silent = false; s.duetOwner = ""; s.duetWarned = false; val m = Mind.get(app); println(m.sync.login("a@b.c", "clave12345", false)); assertTrue(m.sync.signedIn()); m.post.retry(); until("primera lectura") { s.duetOwner.isNotEmpty() || m.post.trouble.isNotEmpty() } }
    private fun notes() = org.robolectric.Shadows.shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.map { it.extras.getString("android.title") }
    private fun waits() { until("vuelve") { State.now.phase == Phase.LISTENING } }
    private fun hear(a: AdaService, t: String) { a.onHearing(); a.onCommand(t, z) }
    /** Contesta una pregunta: el micrófono ya estaba abierto, no la vuelve a llamar. */
    private fun reply(a: AdaService, t: String) { a.onCommand(t, z); idle() }
    private fun draft(a: AdaService, t: String) { hear(a, t); until("pregunta") { State.now.draft != null && State.now.asking != null && State.now.phase == Phase.LISTENING } }
    private fun fillTasks() { val st = listOf("listo_responder", "listo_revisar", "frenada", "trabajando", "esperando", "proxima", "resuelta"); val t = listOf("Hotel en Mendoza", "Presupuesto del viaje", "Turno del auto", "Vuelos de enero", "Factura del gimnasio", "Regalo de cumpleaños", "Cable del monitor")
        st.forEachIndexed { i, e -> row("t$i", t[i], listOf("Encontré dos que te sirven. ¿Reservo el del centro?", "Ya está armado, falta que lo mires.", "Falta el número de la patente.", "Estoy comparando precios.", "Contestan mañana a la mañana.", "Lo empiezo el lunes.", "Llegó y anda bien.")[i], "tipo" to "tarea", "estado" to e, "creado" to "2026-06-0${i + 1}T10:00:00+00:00", *(if (i == 0) arrayOf("opciones" to org.json.JSONArray(listOf("El del centro", "El de la ruta")), "motivo" to "El del centro cuesta 10 mil más, pero vas a pie a todo.", "proximo_paso" to "Reservar el que elijas", "pasos" to org.json.JSONArray("""[{"texto":"Buscar hoteles","estado":"hecho"},{"texto":"Elegir uno","estado":"en_curso"},{"texto":"Reservar","estado":"pendiente"}]""")) else emptyArray())) } }

    @Test fun tareas() {
        val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; c.open("tareas"); idle(); shot(w, "n1-sin-puente"); assertTrue("Falta armar el puente" in texts(w))
        cloud(); fillTasks(); Mind.get(app).post.retry(); until("tareas") { Mind.get(app).post.tasks().size == 7 }; c.open("tareas"); idle(); shot(w, "n2-tareas"); val t = texts(w); assertTrue(t.toString(), "Hotel en Mendoza" in t); assertFalse("Cable del monitor" in t)
        all(w).filterIsInstance<ScrollView>().firstOrNull()?.let { it.scrollTo(0, 99999); shot(w, "n3-tareas-abajo") }; all(w).first { it.contentDescription?.startsWith("Resueltas") == true }.performClick(); idle(); assertTrue("Cable del monitor" in texts(w))
        c.open("tarea:t0"); idle(); shot(w, "n4-detalle"); assertTrue("Buscar hoteles" in texts(w).joinToString()); assertTrue(all(w).any { (it as? TextView)?.text == "El del centro" }); c.onBackPressed(); idle(); assertEquals("tareas", c.screen); assertTrue(sent().isEmpty())
    }
    @Test fun mandarConfirma() {
        cloud(); val (a, _) = service(); val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; State.update { copy(phase = Phase.LISTENING) }
        draft(a, "decile a Duet que reserve el hotel"); assertTrue(State.now.asking!!.startsWith("Le escribo a Duet: «")); c.open("chat"); idle(); shot(w, "n5-borrador"); assertTrue("Mandar" in texts(w)); assertTrue(sent().isEmpty())
        reply(a, "dale"); until("mandado") { sent().size == 1 }; assertEquals("Reservá el hotel, por favor.", sent()[0].getString("texto")); until("lo dice") { last().text.startsWith("Listo, se lo dejé") }; idle(); shot(w, "n6-mandado"); waits(); assertNull(State.now.draft)
        draft(a, "decile a Duet que reserve el hotel"); reply(a, "mejor no"); until("no") { last().text == "Ok, no lo mando." }; waits(); assertEquals(1, sent().size)
        draft(a, "decile a Duet que reserve el hotel"); reply(a, "agregale que es para el martes"); until("cambia") { State.now.draft == "Reservá el hotel para el martes." && State.now.asking?.contains("martes") == true && State.now.phase == Phase.LISTENING }; assertEquals(1, sent().size); reply(a, "sí"); until("mandado") { sent().size == 2 }; waits()
        // El botón Mandar también vale.
        draft(a, "pedile a Duet que reserve el hotel"); c.open("chat"); idle(); press(w, "Mandar"); until("botón") { sent().size == 3 }; waits()
    }
    @Test fun elSilencioNoManda() {
        cloud(); val (a, _) = service(); State.update { copy(phase = Phase.LISTENING) }; draft(a, "decile a Duet que reserve el hotel"); a.onSilence()
        until("queda") { last().text.startsWith("No lo mandé") }; assertTrue(sent().isEmpty()); val d = Shelf.get(app).desk.allDrafts; assertEquals("Reservá el hotel, por favor.", d.single().text)
        val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; idle(); shot(w, "n7-sin-mandar"); c.open("tareas"); idle(); shot(w, "n8-borradores"); press(w, "Mandar"); until("desde borradores") { sent().size == 1 }; until("se va") { Shelf.get(app).desk.allDrafts.isEmpty() }
    }
    @Test fun colgarNoManda() {
        cloud(); val (a, _) = service(); State.update { copy(phase = Phase.LISTENING) }; draft(a, "decile a Duet que reserve el hotel"); a.interrupt(); until("corta") { State.now.draft == null }; repeat(5) { idle() }; assertTrue(sent().isEmpty()); until("guardado") { Shelf.get(app).desk.allDrafts.size == 1 }
    }
    @Test fun avisosDeDuet() {
        cloud(); val (a, _) = service(); State.update { copy(phase = Phase.LISTENING) }; row("i1", "Vence la patente", "La patente vence mañana.", "tipo" to "importante", "prioridad" to 2); row("s1", "Película", "Hoy dan una película que te va a gustar.", "tipo" to "sugerencia", "prioridad" to 0, "opciones" to org.json.JSONArray(listOf("Sacar entrada", "Otro día")))
        val m = Mind.get(app); m.post.retry(); until("lee") { m.post.all.size == 2 }; m.post.check(); until("avisa") { "Vence la patente" in notes() }; until("marca") { !far("i1").isNull("anunciado") }; assertTrue(far("s1").isNull("anunciado")); val n = notes().size; m.post.check(); repeat(4) { idle() }; assertEquals("una sola vez", n, notes().size); waits()
        hear(a, "¿qué hay de Duet?"); until("cuenta") { last().text.startsWith("Hoy dan una película") }; until("marca") { !far("s1").isNull("anunciado") }; waits(); assertEquals(listOf("Sacar entrada", "Otro día"), last().options)
        val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; idle(); shot(w, "n9-opciones"); assertTrue("Sacar entrada" in texts(w)); assertTrue(sent().isEmpty())
        hear(a, "la primera"); until("borrador") { State.now.draft != null && State.now.phase == Phase.LISTENING }; reply(a, "sí"); until("va") { sent().size == 1 }; assertEquals("s1", sent()[0].getString("en_respuesta_a"))
    }
    @Test fun sinTablasAvisaUnaVez() {
        http("DELETE", "avisos_duet"); File(System.getenv("MODO")!!).writeText("duet=404"); cloud2(); val m = Mind.get(app); until("avisa") { "Falta un paso para hablar con Duet" in notes() }; val n = notes().size; repeat(5) { m.post.check(); idle() }; assertEquals(n, notes().size)
        val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); c.open("tareas"); idle(); shot(c.window.decorView, "n10-sin-tablas"); File(System.getenv("MODO")!!).writeText("duet=401"); m.post.retry(); until("sesión") { "Entrá de nuevo" in m.post.trouble }; File(System.getenv("MODO")!!).writeText("")
    }
    private fun cloud2() { val s = Store(app); s.cloudUrl = "http://127.0.0.1:8099/supabase"; s.cloudKey = "sb_publishable_x"; s.cloudOn = true; s.duet = true; s.duetOwner = ""; s.duetWarned = false; val m = Mind.get(app); m.sync.login("a@b.c", "clave12345", false); m.post.retry() }
    @Test fun miDia() {
        val s = Store(app); s.city = "Rosario|-32.9|-60.6"; Mind.get(app); val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; val d = Shelf.get(app); c.open("dia"); idle(); shot(w, "p1-dia-vacio")
        d.change { put(Plan("", "Tomar la pastilla", 1290, Habit.ALL)); put(Plan("", "Buenas noches", -1, steps = listOf("apagá la linterna", "contame el clima"))); add("Compras", listOf("Leche", "Pan", "Yerba")); strike("Compras", "pan"); note("El portón es 4512"); put(Goal("", "Rendir el final", listOf(Item("Leer", true), Item("Practicar")), java.time.LocalDate.now().toEpochDay() + 20)); did("Prendí la linterna") }
        c.open("dia"); idle(); shot(w, "p2-dia"); all(w).filterIsInstance<ScrollView>().firstOrNull()?.let { it.scrollTo(0, 99999); shot(w, "p3-dia-abajo") }; c.open("lista:Compras"); idle(); shot(w, "p4-lista"); c.onBackPressed(); idle(); assertEquals("dia", c.screen)
        c.open("notas"); idle(); shot(w, "p5-notas"); assertTrue("El portón es 4512" in texts(w)); c.open("respirar"); idle(); shot(w, "p6-respirar"); c.open("foco:"); idle(); shot(w, "p7-foco"); c.open("auto"); idle(); shot(w, "p8-auto"); c.onBackPressed(); idle(); assertEquals("chat", c.screen)
        s.memories = listOf("Su hermana se llama Ana", "Es alérgico al maní", "Trabaja en una ferretería", "Le gusta Boca"); c.open("memoria"); idle(); shot(w, "p9-memoria"); c.open("buscar"); idle(); shot(w, "p10-buscar"); c.open("actividad"); idle(); shot(w, "p11-actividad"); assertTrue(texts(w).any { "Prendí la linterna" in it })
        val m = Mind.get(app).butler.morning(); println("MAÑANA $m"); assertTrue(m, "22 grados" in m)
    }
    @Test fun ajustesPlegadosYCopia() {
        val s = Store(app); Mind.get(app); val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; Folded.open.clear(); c.open("ajustes"); idle(); shot(w, "q1-ajustes"); assertFalse("Horas de silencio" in texts(w).joinToString())
        press(w, "Mi día y el silencio. Desplegar"); shot(w, "q2-abierto"); assertTrue("Horas de silencio" in texts(w).joinToString()); val f = all(w).first { it.contentDescription == "Buscar un ajuste" } as EditText; f.setText("letra"); idle(); shot(w, "q3-buscar"); assertTrue(texts(w).toString(), "Muy grande" in texts(w)); f.setText("zzz"); idle(); assertTrue("No encontré ningún ajuste con eso." in texts(w)); Folded.find = ""
        s.providerKey("groq", "gsk_NOVA"); val db = Mind.get(app).db; db.clear(); db.insert(listOf(Msg("user", "hola secreta", 1000, id = "m1", chat = "c1")), false); s.memories = listOf("Le gusta Boca"); Shelf.get(app).change { note("Una nota") }; Book.get(app).change { put(Habit("a", "Leer", born = 1)) }
        val j = Copy.make(c); assertFalse("claves no", "gsk_NOVA" in j); db.clear(); s.memories = emptyList(); Shelf.get(app).change { removeNote(allNotes[0].id) }; Book.get(app).change { remove("a") }
        Copy.put(c, org.json.JSONObject(j)); assertEquals("hola secreta", db.of("c1").single().text); assertEquals(listOf("Le gusta Boca"), s.memories); assertEquals("Una nota", Shelf.get(app).desk.allNotes.single().text); assertEquals("Leer", Book.get(app).habits.all.single().name); assertEquals("c1", db.find("SECRETA").single().chat)
        assertThrows(Exception::class.java) { Copy.put(c, org.json.JSONObject("{}")) }; assertEquals(1, Book.get(app).habits.all.size)
    }
    @Test fun reaccionesHabitosYGuia() {
        val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; Mind.get(app).db.clear(); State.update { copy(messages = listOf(Message(true, "Hola"), Message(false, "Hola, ¿cómo va?"))) }; c.open("chat"); idle()
        c.react(State.now.messages[1], "+"); idle(); assertEquals("+", State.now.messages[1].mark); c.react(State.now.messages[1], "★"); idle(); assertEquals("+★", State.now.messages[1].mark); shot(w, "r1-reaccion"); c.react(State.now.messages[1], "+"); idle(); assertEquals("★", State.now.messages[1].mark)
        c.open("editar:"); idle(); press(w, "Es algo que quiero dejar"); Book.get(app).change { put(Habit("a", "Leer", "libro", mins = 10, born = 1)) }; c.open("habito:a"); idle(); shot(w, "r2-habito"); press(w, "Empezar 10 minutos"); assertEquals("foco:a", c.screen); shot(w, "r3-foco")
        c.monthImage(); c.tour(); idle(); org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView.let { v -> assertTrue(texts(v).toString(), texts(v).isNotEmpty()) }
        c.shortcut(Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT, "texto elegido")); assertEquals("chat", c.screen)
    }
    @Test fun rutinasYRecordatorios() {
        val (a, _) = service(); State.update { copy(phase = Phase.LISTENING) }; val d = Shelf.get(app)
        fun say(t: String, r: String) { hear(a, t); until(t) { !last().mine && r in last().text }; waits() }
        say("recordame mañana a las 9 llamar al banco", "banco"); assertEquals(540, d.desk.allPlans.single().minute); say("agregá leche y pan a la lista de compras", "compras"); say("qué hay en la lista de compras", "leche"); say("estacioné en Belgrano al 300", ""); say("dónde estacioné", "Belgrano"); say("repetí más despacio", "Belgrano")
        assertTrue(org.robolectric.Shadows.shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.isNotEmpty())
    }
}
