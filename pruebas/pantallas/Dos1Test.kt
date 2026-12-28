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
/** De la 2.1: la llamada en curso, el mensaje que se va escribiendo y ADA sacando charla. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Dos1Test {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099"); File(System.getenv("MODO")!!).writeText(""); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(2) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun until(what: String, f: () -> Boolean) { val e = System.currentTimeMillis() + 12000; while (!f()) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}") } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun set(a: AdaService, n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
    private fun get(a: AdaService, n: String) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(a)
    private fun service(): Pair<AdaService, Listener> {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); s.fastest = false; s.voiceKey = "k"; s.voice = "v1"; Mind.get(app).reload(); Mind.get(app).db.clear()
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        val l = Listener(seg, { "" }, { VoicePrint() }, a); set(a, "listener", l); set(a, "ready", true); set(a, "running", true); return a to l
    }
    private fun note() = Shadows.shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(1)
    private fun titles(n: Notification) = n.actions.map { it.title.toString() }

    /** El aviso que pide Android es mudo, trae cómo sacarlo y, sacado, no vuelve solo. */
    @Test fun avisoDeDespierta() {
        val (a, _) = service(); val m = app.getSystemService(NotificationManager::class.java)
        val make = AdaService::class.java.getDeclaredMethod("notification").apply { isAccessible = true }; m.notify(1, make.invoke(a) as Notification); idle()
        assertEquals("oido", note().channelId); assertEquals(NotificationManager.IMPORTANCE_MIN, m.getNotificationChannel("oido").importance); assertEquals("Despierta", note().extras.getCharSequence(Notification.EXTRA_TEXT).toString()); assertEquals(listOf("Sacar este aviso"), titles(note()))
        a.onCalled(); idle(); assertEquals(listOf("Sacar este aviso"), titles(note())); assertNull("no se hace pasar por llamada", note().extras.getString(Notification.EXTRA_TEMPLATE)); assertNull(m.getNotificationChannel("llamada"))
        val i = AdaService.unseen(app); assertEquals("android.settings.CHANNEL_NOTIFICATION_SETTINGS", i.action); assertEquals("oido", i.getStringExtra("android.provider.extra.CHANNEL_ID")); assertFalse(AdaService.hidden(app))
        m.cancel(1); a.onStartCommand(Intent().setAction(AdaService.HANG), 0, 4); m.cancel(1); a.onCalled(); idle(); assertNull("sacado, no vuelve", note()); a.interrupt(); idle(); assertNull(note())
    }

    @Test fun elMensajeSeVaEscribiendo() {
        val s = Store(app); s.name = "Tomi"; s.providerKey("groq", "x"); Mind.get(app).reload()
        val c = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(); val root = c.get().window.decorView
        fun bubble() = all(root).first { it.contentDescription == "Lo que vas diciendo" }
        fun words() = (all(bubble())[1] as TextView).text.toString()
        val old = (1..12).map { Message(it % 2 == 1, "Mensaje número $it de antes") }
        State.update { copy(messages = old, phase = Phase.LISTENING, line = "Te escucho…", aloud = true) }; idle(); assertEquals(View.GONE, bubble().visibility)
        State.update { copy(hearing = Hearing("quiero que me", "cuentes"), talking = true) }; idle()
        assertEquals("quiero que me cuentes …", words()); assertTrue(bubble().isShown)
        // En la llamada las palabras van al medio y lo de atrás se apaga: nunca se leen dos veces.
        fun seen(v: View): Boolean { var o: View? = v; var x = 1f; while (o != null) { x *= o.alpha; o = o.parent as? View }; return v.isShown && x > 0.5f }
        assertTrue("una sola vez a la vista", all(root).filterIsInstance<TextView>().count { seen(it) && "quiero que me" in it.text } <= 1)
        State.update { copy(hearing = Hearing("quiero que me cuentes cómo se hace un asado para diez personas y cuánta carne hay que comprar", "si vienen dos")) }; idle(); shot(root, "escribiendo21")
        val r = Rect(); assertTrue("queda a la vista", bubble().getGlobalVisibleRect(r)); assertEquals(bubble().height, r.height()); val box = Rect(); all(root).filterIsInstance<EditText>().first().getGlobalVisibleRect(box); assertTrue("no lo tapa el cuadro: $r $box", r.bottom < box.top)
        // Terminó de hablar: queda ahí hasta que entra el mensaje de verdad, y nunca se ve dos veces.
        State.update { copy(phase = Phase.THINKING, hearing = Hearing(), talking = false, said = "quiero que me cuentes todo") }; idle(); assertEquals("quiero que me cuentes todo", words()); assertTrue(bubble().isShown)
        State.update { copy(messages = messages + Message(true, "quiero que me cuentes todo")) }; idle(); assertEquals(View.GONE, bubble().visibility)
        assertEquals(1, all(root).filterIsInstance<TextView>().count { seen(it) && "quiero que me cuentes todo" == it.text.toString() })
    }

    @Test fun sacaCharlaElla() {
        val (a, l) = service(); val m = Mind.get(app); val z = FloatArray(1600)
        app.getSystemService(android.media.AudioManager::class.java).ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        a.speakFirst("Che, ¿y al final cómo te fue con la bici?"); until("lo dice y escucha") { State.now.phase == Phase.LISTENING }
        assertEquals("Che, ¿y al final cómo te fue con la bici?", State.now.messages.last().text); assertEquals("assistant", m.db.messages().last().role); assertEquals("Che, ¿y al final cómo te fue con la bici?", Store(app).opened)
        a.onSilence(); idle(); assertEquals("si no le contestan no insiste", Phase.WAITING, State.now.phase); assertEquals(1, Store(app).ignored)
        // Le contestan: se olvida de los intentos y la respuesta sale.
        a.speakFirst("¿Probaste la receta nueva?"); until("escucha") { State.now.phase == Phase.LISTENING }; l.feed(z); a.onCommand("sí, me salió bastante bien la verdad", z); until("contesta") { State.now.messages.last().let { !it.mine && it.text != "¿Probaste la receta nueva?" } && State.now.phase == Phase.LISTENING }
        assertEquals(0, Store(app).ignored); assertEquals("", Store(app).opened)
        a.interrupt()
        // En vibrador no habla: deja el aviso.
        app.getSystemService(android.media.AudioManager::class.java).ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
        a.speakFirst("Me quedé pensando en lo del viaje."); idle(); assertEquals(Phase.WAITING, State.now.phase); assertEquals("Me quedé pensando en lo del viaje.", Shadows.shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(4).extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }
    @Test fun sigueLaCharlaUnaSolaVez() {
        val (a, l) = service(); val z = FloatArray(1600)
        set(a, "chatty", true); a.onSilence(); assertEquals(Phase.THINKING, State.now.phase); until("dijo algo o descansó") { State.now.phase == Phase.LISTENING || State.now.phase == Phase.WAITING }
        println("SIGUIO ${State.now.phase} ${State.now.messages.lastOrNull()?.text}"); if (State.now.phase == Phase.LISTENING) { a.onSilence(); idle(); assertEquals(Phase.WAITING, State.now.phase) }
        Store(app).initiative = Spark.How.OFF; set(a, "nudged", false); set(a, "chatty", true); a.onSilence(); assertEquals("apagada no sigue", Phase.WAITING, State.now.phase)
    }
    @Test fun pausaLaMusica() {
        val (a, _) = service(); val am = Shadows.shadowOf(app.getSystemService(android.media.AudioManager::class.java)); fun kind() = (get(a, "using") as android.media.AudioFocusRequest).focusGain
        Store(app).quiet = true; a.onCalled(); idle(); assertEquals(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, kind()); a.interrupt(); idle(); assertNotNull(am.lastAbandonedAudioFocusRequest)
        assertFalse("de fábrica solo baja", app.getSharedPreferences("ada", 0).edit().remove("pauses").commit() && Store(app).quiet); a.onCalled(); idle(); assertEquals(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, kind()); a.interrupt()
    }
    @Test fun ajustesNuevos() {
        Store(app).providerKey("groq", "x"); val c = Robolectric.buildActivity(MainActivity::class.java).setup(); idle(); val x = c.get()
        MainActivity::class.java.declaredMethods.first { it.name.startsWith("open") && it.parameterTypes.firstOrNull() == String::class.java && it.parameterCount == 1 }.apply { isAccessible = true }.invoke(x, "ajustes"); idle()
        val t = all(x.window.decorView); for (n in listOf("Pausar la música mientras charlamos", "Atender solo a mi voz", "Buscarte charla")) assertTrue(n, t.filterIsInstance<TextView>().any { it.text.toString().startsWith(n) } || t.any { it.contentDescription?.startsWith(n) == true })
        t.filterIsInstance<RadioButton>().first { it.text == Spark.How.OFTEN.label }.performClick(); assertEquals(Spark.How.OFTEN, Store(app).initiative)
        val sc = t.filterIsInstance<ScrollView>().first().getChildAt(0); val b = Bitmap.createBitmap(sc.width, sc.height.coerceAtMost(9000), Bitmap.Config.ARGB_8888); Canvas(b).run { drawColor(0xFF15130F.toInt()); sc.draw(this) }; File("ajustes21.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
