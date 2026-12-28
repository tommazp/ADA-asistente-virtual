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
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class BubbleTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val did = ArrayList<String>()
    private val acts = object : Bubble.Acts { override fun talk() { did += "hablar" }; override fun stop() { did += "parar" }; override fun pause(on: Boolean) { did += "pausa $on"; State.update { copy(muted = on) } }
        override fun answer(text: String) { did += "contesta $text" }; override fun again(text: String) { did += "otra vez $text" }; override fun later() { did += "después" } }
    private lateinit var s: Store; private lateinit var m: Mind; private lateinit var b: Bubble
    @Before fun up() { ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); ShadowSettings.setCanDrawOverlays(true); s = Store(app); s.name = "Tomi"; m = Mind.get(app); MainActivity.visible = false; State.update { State() }; idle(); b = Bubble(app, s, m, acts); State.floating = b::show }
    @After fun down() { State.floating = null; b.close(); idle(); State.update { State() }; idle() }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle(ms: Long = 400) { repeat(3) { Thread.sleep(30); ShadowLooper.idleMainLooper(ms / 3, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun set(f: State.() -> State) { State.update(f); idle() }
    private fun talk(f: State.() -> State = { this }) = set { copy(aloud = true, phase = Phase.LISTENING).f() }
    private val root get() = b.frame!!
    private fun texts() = all(root).filter { it.isShown || it.visibility == View.VISIBLE }.filterIsInstance<TextView>().map { it.text.toString() }
    private fun name(v: View) = (v.contentDescription ?: (v as? TextView)?.text)?.toString()
    private fun seen(v: View) = generateSequence(v) { it.parent as? View }.all { it.visibility == View.VISIBLE }
    private fun by(t: String): View = all(root).firstOrNull { name(it) == t && seen(it) } ?: throw AssertionError("no está «$t» en ${all(root).mapNotNull(::name)}")
    private fun tap(t: String) { by(t).performClick(); idle() }
    private fun drag(v: View, dx: Float, dy: Float, end: Int = MotionEvent.ACTION_UP) {
        val t = android.os.SystemClock.uptimeMillis()
        val go = { a: Int, x: Float, y: Float -> v.dispatchTouchEvent(MotionEvent.obtain(t, t, a, 500 + x, 1500 + y, 0)); Unit }
        go(MotionEvent.ACTION_DOWN, 0f, 0f)
        for (i in 1..5) go(MotionEvent.ACTION_MOVE, dx * i / 5, dy * i / 5)
        go(end, dx, dy); idle(900)
    }
    private fun head() = by("Agrandar", true).parent as View
    private fun by(t: String, button: Boolean) = all(root).first { it is ImageButton && it.contentDescription == t }
    private fun windows() = Class.forName("android.view.WindowManagerGlobal").run { getDeclaredField("mViews").apply { isAccessible = true }.get(getMethod("getInstance").invoke(null)) as List<*> }
    private fun small() = all(root).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 - 3 || it.height < 46 * 3 - 3) && it.contentDescription !in listOf("Agrandar", "Achicar") }.map { "${it.contentDescription ?: (it as? TextView)?.text} ${it.width}x${it.height}" }
    /** La ventana dibujada sobre una pantalla de mentira, en su lugar. */
    private fun shot(n: String) { idle(); val w = 1233; val h = 2673; val f = root; val p = b.params
        f.measure(View.MeasureSpec.makeMeasureSpec(p.width, View.MeasureSpec.EXACTLY), if (p.height > 0) View.MeasureSpec.makeMeasureSpec(p.height, View.MeasureSpec.EXACTLY) else View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)); f.layout(0, 0, f.measuredWidth, f.measuredHeight); all(f).forEach { it.animate().cancel() }; idle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.drawColor(0xFFF1F3F6.toInt()); val q = Paint(1)
        q.color = 0xFF2F6F62.toInt(); c.drawRect(0f, 0f, w.toFloat(), 300f, q); q.color = -1; q.textSize = 56f; c.drawText("Otra aplicación", 60f, 220f, q)
        for (i in 0..12) { q.color = -1; c.drawRoundRect(40f, 340f + i * 180, w - 40f, 490f + i * 180, 30f, 30f, q); q.color = 0xFFC9D2DA.toInt(); c.drawCircle(120f, 415f + i * 180, 45f, q); c.drawRoundRect(200f, 385f + i * 180, 700f + i * 31 % 300, 410f + i * 180, 12f, 12f, q); c.drawRoundRect(200f, 430f + i * 180, 950f, 450f + i * 180, 10f, 10f, q) }
        if (p.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) c.drawColor(Color.argb((255 * p.dimAmount).toInt(), 0, 0, 0))
        c.translate(p.x.toFloat(), (h - p.y - f.height).toFloat()); f.draw(c); File(System.getProperty("user.dir"), "$n.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun aparecerYDejarPasar() {
        assertNull(b.frame); set { copy(phase = Phase.LISTENING, aloud = false) }; assertNull("escribiendo no aparece", b.frame)
        talk(); assertNotNull(b.frame); assertEquals(Bubble.Mode.TALK, b.mode); assertEquals(1, windows().count { it === root }); val f = b.params.flags
        assertTrue("lo de afuera se puede tocar", f and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL != 0 && f and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0 && f and WindowManager.LayoutParams.FLAG_DIM_BEHIND == 0)
        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, b.params.type); assertTrue("no ocupa toda la pantalla", b.params.width <= 1233 && b.params.height == -2)
        // Adentro de la app no está; al salir vuelve.
        MainActivity.visible = true; set { copy() }; assertNull(b.frame); MainActivity.visible = false; set { copy() }; assertNotNull(b.frame)
        s.bubble = false; set { copy() }; assertNull(b.frame); s.bubble = true; set { copy() }; assertNotNull(b.frame)
        // Con la pantalla bloqueada o sin permiso, no.
        b.close(); idle(); Shadows.shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(true); set { copy() }; assertNull(b.frame); Shadows.shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(false)
        ShadowSettings.setCanDrawOverlays(false); set { copy() }; assertNull(b.frame)
    }
    @Test fun charla() {
        talk(); assertTrue("Escuchando" in texts()); shot("b1-escucha")
        set { copy(talking = true, hearing = Hearing().next("Buscame un lugar")) }; set { copy(hearing = hearing.next("Buscame un lugar para comer cerca")) }; assertTrue("Te oigo" in texts()); assertEquals(1, texts().count { "Buscame" in it }); assertTrue("Buscame un lugar para comer cerca" in texts()); assertEquals(emptyList<String>(), small()); shot("b2-hablando")
        set { copy(phase = Phase.THINKING, line = "Pensando", talking = false, hearing = Hearing(), said = "Buscame un lugar para comer cerca de casa") }; assertTrue(texts().toString(), "Procesando" in texts() && "Buscame un lugar para comer cerca de casa" in texts()); shot("b3-pensando")
        set { copy(partial = "Hay tres que") }; set { copy(phase = Phase.SPEAKING, partial = "Hay tres que te pueden gustar.", line = "Hay tres que te pueden gustar.") }; assertEquals(1, texts().count { it.startsWith("Hay tres") }); assertTrue("Hablando" in texts())
        val r = Message(false, "Hay tres que te pueden gustar. **La Esquina** es la más cercana, a dos cuadras.\n- Abre a las 12\n- Tiene mesas afuera\n¿Querés que te muestre cómo llegar?", links = listOf("La Esquina" to "https://laesquina.example/carta", "Mapa" to "https://mapa.example"))
        set { copy(partial = "", reply = r, saying = "Hay tres que te pueden gustar.") }; assertEquals(1, texts().count { it.startsWith("Hay tres") }); assertTrue("Ver 2 enlaces" in texts()); shot("b4-respuesta")
        // La interrumpe: queda lo que se oyó, marcado, y arriba de lo nuevo.
        set { copy(phase = Phase.LISTENING, reply = r.with("Hay tres que te pueden gustar…", true), said = "", saying = "", hearing = Hearing().next("No, mejor pizza"), talking = true) }; val t = texts(); assertTrue("$t", "Interrumpida" in t && t.indexOf("Hay tres que te pueden gustar…") < t.indexOf("No, mejor pizza")); shot("b5-interrumpida")
        tap("Interrumpir".takeIf { x -> texts().contains(x) } ?: "Terminar"); assertEquals("parar", did.last())
        // Un texto se va solo un rato después; la próxima charla la trae de nuevo.
        set { copy(phase = Phase.WAITING, talking = false, hearing = Hearing(), said = "Hola", reply = Message(false, "Buenas.")) }; assertNotNull(b.frame); idle(9000); assertNull(b.frame); talk(); assertNotNull(b.frame)
    }
    @Test fun moverYCambiarDeForma() {
        talk(); val x = b.params.x; val y = b.params.y; drag(head(), -30f, -600f); assertEquals("sigue al dedo", y + 600, b.params.y); drag(head(), -5000f, -9000f); assertEquals(24, b.params.x); assertTrue("no se va de la pantalla", b.params.y + root.height <= 2673); drag(head(), 0f, 9000f); assertTrue(b.params.y in 24..200)
        assertNotEquals(-1, x); val hand = all(root).first { it.contentDescription == "Agrandar" && it is FrameLayout }
        drag(hand, 0f, -300f); assertEquals(Bubble.Mode.FULL, b.mode); assertTrue(b.params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0 && b.params.dimAmount < .5f && b.params.height < 2000); drag(all(root).first { it.contentDescription == "Achicar" && it is FrameLayout }, 0f, 300f); assertEquals(Bubble.Mode.TALK, b.mode)
        // Chica: un toque la abre, arrastrarla la mueve y descansa a un costado.
        tap("Dejar solo el círculo"); assertEquals(Bubble.Mode.SMALL, b.mode); assertEquals(216, b.params.width); drag(root, 3f, 2f); assertEquals("un temblor es un toque", Bubble.Mode.TALK, b.mode); tap("Dejar solo el círculo")
        drag(root, -700f, -200f); assertEquals(Bubble.Mode.SMALL, b.mode); assertEquals("pegada a la izquierda", 24, b.params.x); val at = b.params.y; shot("b6-chica"); assertEquals(1, windows().count { it === root })
        // Se acuerda de dónde quedó y de que estaba chica.
        set { copy(phase = Phase.WAITING) }; idle(9000); assertNull(b.frame); talk(); assertEquals(Bubble.Mode.SMALL, b.mode); assertEquals(24, b.params.x); assertEquals(at.toFloat(), b.params.y.toFloat(), 2f)
        // Al girar sigue pegada al mismo costado y entera.
        RuntimeEnvironment.setQualifiers("+land"); root.dispatchConfigurationChanged(app.resources.configuration); idle(); assertEquals(24, b.params.x); assertTrue("${b.params.y}", b.params.y >= 0 && b.params.y + 216 <= 1233); RuntimeEnvironment.setQualifiers("+port"); root.dispatchConfigurationChanged(app.resources.configuration); idle(); assertEquals(at.toFloat(), b.params.y.toFloat(), 3f)
        s.bubbleHome(); assertNull(s.bubbleAt("small"))
    }
    @Test fun cerrarNoCortaLaCharla() {
        talk(); tap("Cerrar la ventana. La charla sigue"); assertNull(b.frame); assertTrue("no le avisa a nadie: la charla sigue", did.isEmpty()); assertEquals(Phase.LISTENING, State.now.phase)
        set { copy(phase = Phase.THINKING) }; set { copy(phase = Phase.SPEAKING) }; assertNull("no vuelve sola en la misma charla", b.frame); set { copy(phase = Phase.WAITING) }; talk(); assertNotNull(b.frame)
        // Con la X, arrastrando la chica: arriba y al medio.
        tap("Dejar solo el círculo"); val p = b.params; val h = 2673; val cx = 1233 / 2; drag(root, (cx - p.x - 108).toFloat(), (p.y + 108 - 24 - 120 - 96 - 60).toFloat()); assertNull("soltada sobre la X", b.frame); assertTrue(h > 0); assertTrue(did.isEmpty()); s.bubbleSmall = false
        assertTrue("no queda ninguna ventana suelta", windows().isEmpty())
    }
    @Test fun microfonoEnPausa() {
        talk(); tap("Silenciarme"); assertEquals("pausa true", did.last()); assertTrue("Micrófono en pausa" in texts()); shot("b7-pausa"); tap("Volver a escucharme"); assertEquals("pausa false", did.last())
        // En pausa y sin charla, el círculo queda para poder volver a prenderlo.
        set { copy(muted = true, phase = Phase.WAITING) }; idle(9000); assertEquals(Bubble.Mode.SMALL, b.mode); root.performClick(); idle(); assertEquals("pausa false", did.last())
        s.bubbleStays = true; set { copy() }; assertNotNull(b.frame); root.performClick(); assertEquals("hablar", did.last()); s.bubbleStays = false; set { copy() }; assertNull(b.frame)
    }
    @Test fun preguntas() {
        talk(); set { copy(phase = Phase.THINKING, asking = "¿Abro WhatsApp y le mando «ya salgo» a Duet?") }; tap("Sí"); assertEquals("contesta Sí", did.last()); assertTrue("Espero tu respuesta" in texts()); assertFalse("un solo toque", by("No").isEnabled); shot("b8-pregunta")
        set { copy(asking = AdaService.CHAMIGO_ASKS + "¿lo hago siempre?") }; assertTrue(texts().toString(), "Siempre" in texts() && "Ahora no" in texts()); tap("Ahora no"); assertEquals("después", did.last())
        // Mientras espera respuesta no se va sola.
        set { copy(phase = Phase.WAITING) }; idle(20000); assertNotNull(b.frame)
        // Un pedido que falla se puede repetir.
        talk { copy(phase = Phase.WAITING, asking = null, said = "qué hora es en Tokio", reply = Message(false, "No tengo internet.", error = true)) }; assertTrue("Algo falló" in texts()); tap("Probar de nuevo"); assertEquals("otra vez qué hora es en Tokio", did.last())
    }
    @Test fun corregir() {
        talk { copy(said = "Llamá a Marta", phase = Phase.THINKING) }; tap("Corregir lo que entendí"); assertEquals("parar", did.last()); assertTrue(b.editing); assertTrue("se puede escribir", b.params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0); assertTrue("arriba, lejos del teclado", b.params.y > 1200)
        val e = all(root).filterIsInstance<EditText>().single(); assertEquals("Llamá a Marta", e.text.toString()); shot("b9-corregir"); set { copy(phase = Phase.WAITING, said = "") }; idle(9000); assertNotNull("no se va mientras escribe", b.frame); assertSame("ni se rearma", e, all(root).filterIsInstance<EditText>().single())
        e.setText("Llamá a Mirta"); tap("Enviar"); assertEquals("otra vez Llamá a Mirta", did.last()); assertFalse(b.editing); assertTrue(b.params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
    }
    @Test fun tarjetas() {
        fun pic(k: Int) = java.io.ByteArrayOutputStream().also { o -> Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888).also { x -> Canvas(x).run { drawColor(k); drawCircle(450f, 300f, 180f, Paint(1).apply { color = 0xFFEEBF54.toInt() }) } }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
        val f = m.files.add("Presupuesto cocina.csv", "text/csv", "cosa;precio\nmesada;200\n".toByteArray()).first(); val photos = listOf(0xFF335577.toInt(), 0xFF775533.toInt()).map { m.photos.add(pic(it))!! }
        val r = Message(false, "Acá está lo que me pediste.", links = listOf("La nota" to "https://ole.com.ar/x", "malo" to "javascript:alert(1)"), images = photos + f)
        talk { copy(phase = Phase.WAITING, said = "Mostrame", reply = r) }; talk { copy(phase = Phase.SPEAKING, reply = r) }; assertTrue(texts().toString(), "Ver 1 archivo y 1 enlace" in texts()); idle(); shot("b10-burbuja-imagenes"); tap("Ver 1 archivo y 1 enlace"); assertEquals(Bubble.Mode.FULL, b.mode); idle(); idle(); shot("b11-panel"); assertEquals(emptyList<String>(), small())
        assertFalse("un enlace raro no se muestra", texts().any { it == "malo" }); assertTrue(texts().any { "Presupuesto cocina.csv" == it })
        tap("Vista previa"); assertTrue(texts().any { "mesada" in it }); tap("Guardar"); val end = System.currentTimeMillis() + 5000; while (texts().none { it == "Guardado en Descargas" || it.startsWith("No se pudo") } && System.currentTimeMillis() < end) idle(); println("GUARDAR ${texts().filter { "uard" in it || "pudo" in it }}")
        all(root).first { it.contentDescription?.startsWith("Ver imagen") == true }.performClick(); idle(); idle(); assertTrue("1 de 2" in texts()); shot("b12-imagen"); tap("Siguiente"); assertTrue("2 de 2" in texts()); tap("Volver"); assertTrue("La nota" in texts())
        tap("Abrir La nota, en ole.com.ar"); val i = Shadows.shadowOf(app).nextStartedActivity; assertEquals("https://ole.com.ar/x", i.data.toString()); assertEquals("se corre para no tapar", Bubble.Mode.SMALL, b.mode); assertFalse(s.bubbleSmall)
        // Si el archivo ya no está, lo dice y no ofrece nada.
        m.files.file(f)!!.delete(); b.into(Bubble.Mode.FULL); idle(); assertTrue("Ya no está en el teléfono" in texts() && "Vista previa" !in texts())
        tap("Abrir toda la charla"); assertEquals(MainActivity::class.java.name, Shadows.shadowOf(app).nextStartedActivity.component!!.className)
    }
    @Test fun respuestaLarga() {
        talk { copy(phase = Phase.SPEAKING, said = "Contame", reply = Message(false, List(60) { "Renglón número $it de una respuesta larga." }.joinToString("\n"))) }; shot("b13-larga"); val sc = all(root).filterIsInstance<ScrollView>().single(); assertTrue("${root.height}", root.height < 1500 && sc.getChildAt(0).height > sc.height)
        assertEquals("empieza por el principio", 0, sc.scrollY); for (n in listOf(5, 30, 50)) set { copy(saying = "Renglón número $n de una respuesta larga.") }; idle(900); sc.computeScroll(); idle(900); println("BAJA ${sc.scrollY} alto ${sc.height} adentro ${sc.getChildAt(0).height} texto ${all(root).filterIsInstance<TextView>().first { it.text.startsWith("Rengl") }.layout}"); assertTrue("acompaña a la voz", sc.scrollY > 1500)
        val y = b.params.y; repeat(20) { i -> set { copy(partial = "palabra ".repeat(i * 5)) } }; assertEquals("no salta mientras llega", y, b.params.y)
    }
    /** El servicio de verdad: lo que oye, lo que se corta y la pausa llegan a la ventana, sin otra sesión de voz. */
    @Test fun servicio() {
        State.floating = null; b.close(); s.island = false; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; m.reload(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val a = Robolectric.buildService(AdaService::class.java).create().get(); assertNotNull(State.floating); b = a.bubble
        fun field(n: String) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }; val l = Listener(seg, { "" }, { VoicePrint() }, a)
        field("listener").set(a, l); field("ready").set(a, true); field("running").set(a, true)
        a.onCalled(); idle(); assertNotNull(b.frame)
        a.onHeard("", true); a.onHeard("qué hora", true); a.onHeard("qué hora es", true); idle(); assertEquals("qué hora es", State.now.hearing.text); assertTrue("Te oigo" in texts()); assertEquals(1, texts().count { "qué hora" in it })
        a.onHeard("", false); idle(); assertEquals("se queda lo que dijo", "qué hora es", State.now.hearing.text)
        // La cortan mientras habla.
        val r = Message(false, "Son las tres de la tarde. Y además llueve."); State.update { copy(phase = Phase.SPEAKING, hearing = Hearing(), said = "qué hora es", reply = r, messages = listOf(Message(true, "qué hora es"), r)) }; l.speaking = r.text; a.onBarge(); idle()
        assertTrue("${State.now.reply}", State.now.reply!!.cut); assertTrue(State.now.messages.last().cut); assertEquals("en la charla queda entera", r.text, State.now.messages.last().text); assertTrue("Interrumpida" in texts())
        // Era un ruido: sigue, y ya no figura cortada.
        field("left").set(a, listOf("Y además llueve.")); a.onFalseBarge(); a.onSilence(); idle(); assertFalse(State.now.reply!!.cut); assertFalse(State.now.messages.last().cut)
        app.getSystemService(android.app.NotificationManager::class.java).notify(1, AdaService::class.java.getDeclaredMethod("notification").apply { isAccessible = true }.invoke(a) as android.app.Notification)
        a.pause(true); assertTrue(State.now.muted); val nm = Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java)); idle(); assertTrue("silenciad" in nm.allNotifications.first { it.extras.getString("android.title") != null }.extras.getCharSequence("android.text").toString()); a.onStartCommand(Intent().setAction(AdaService.LISTEN), 0, 2); assertFalse("llamarla con un toque la prende", State.now.muted)
        a.interrupt(); a.onDestroy(); idle(); assertNull(State.floating); assertNull(b.frame)
    }
}
