package app.ada.movil
import android.app.KeyguardManager
import android.content.Intent
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue

/** Un Gemini Live de mentira. [status]: 101 para abrir. */
class Mentira(private val status: Int = 101, private val talk: Mentira.(JSONObject, Peer) -> Unit) : Closeable {
    private val server = ServerSocket(0); val url = "ws://127.0.0.1:${server.localPort}/vivo"; val paths = LinkedBlockingQueue<String>()
    class Peer(private val s: Socket) {
        val i = DataInputStream(s.getInputStream()); val o: OutputStream = s.getOutputStream(); @Volatile var pongs = 0
        @Synchronized fun frame(kind: Int, d: ByteArray, fin: Boolean = true) { val h = ByteArrayOutputStream(); h.write((if (fin) 0x80 else 0) or kind)
            if (d.size < 126) h.write(d.size) else if (d.size < 65536) { h.write(126); h.write(d.size shr 8); h.write(d.size) } else { h.write(127); for (k in 7 downTo 0) h.write((d.size.toLong() shr 8 * k).toInt()) }
            h.write(d); o.write(h.toByteArray()); o.flush() }
        fun send(o: JSONObject, kind: Int = 2) = frame(kind, o.toString().toByteArray())
        fun bye(code: Int, why: String) = frame(8, byteArrayOf((code shr 8).toByte(), code.toByte()) + why.toByteArray())
        fun read(): String? { while (true) { val a = i.read(); if (a < 0) return null; val b = i.readUnsignedByte(); check(b and 128 != 0) { "sin máscara" }
            var n = (b and 127).toLong(); if (n == 126L) n = i.readUnsignedShort().toLong() else if (n == 127L) n = i.readLong()
            val m = ByteArray(4).also(i::readFully); val d = ByteArray(n.toInt()).also(i::readFully); for (k in d.indices) d[k] = (d[k].toInt() xor m[k and 3].toInt()).toByte()
            when (a and 15) { 8 -> return null; 10 -> pongs++; 1 -> return d.decodeToString() } } }
    }
    init { Thread { runCatching { while (true) { val s = server.accept(); Thread { runCatching { serve(s) }; runCatching { s.close() } }.start() } } }.start() }
    private fun serve(s: Socket) { val p = Peer(s); val l = ArrayList<String>(); val b = StringBuilder()
        while (true) { val c = p.i.read(); if (c < 0) return; if (c == 10) { val x = b.toString().trim(); b.clear(); if (x.isEmpty()) break; l += x } else b.append(c.toChar()) }
        l[0].split(' ')[1].let { if (it.startsWith("/vivo")) paths += it }
        if (!l[0].contains(" /vivo")) { p.o.write(if ("text-to-speech" in l[0]) "HTTP/1.1 200 Si\r\ncontent-length: 9600\r\nconnection: close\r\n\r\n".toByteArray() + ByteArray(9600) { if (it % 4 < 2) 9 else 0 } else "HTTP/1.1 404 No\r\ncontent-length: 0\r\nconnection: close\r\n\r\n".toByteArray()); p.o.flush(); return }
        if (status != 101) { p.o.write("HTTP/1.1 $status No\r\ncontent-length: 0\r\n\r\n".toByteArray()); p.o.flush(); return }
        val k = l.first { it.startsWith("Sec-WebSocket-Key") }.substringAfter(": ")
        p.o.write(("HTTP/1.1 101 Si\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((k + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())) + "\r\n\r\n").toByteArray()); p.o.flush()
        while (true) talk(JSONObject(p.read() ?: return), p) }
    override fun close() = server.close()
    companion object {
        fun said(t: String) = JSONObject().put("serverContent", JSONObject().put("outputTranscription", JSONObject().put("text", t)))
        fun heard(t: String) = JSONObject().put("serverContent", JSONObject().put("inputTranscription", JSONObject().put("text", t)))
        fun sound(b: ByteArray) = JSONObject().put("serverContent", JSONObject().put("modelTurn", JSONObject().put("parts", JSONArray().put(JSONObject().put("inlineData", JSONObject().put("mimeType", "audio/pcm;rate=24000").put("data", Base64.getEncoder().encodeToString(b)))))))
        val DONE get() = JSONObject().put("serverContent", JSONObject().put("turnComplete", true))
        val OPEN get() = JSONObject().put("setupComplete", JSONObject())
    }
}


@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class VivoTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun idle() { org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) }
    private fun until(what: String, s: Long = 12, f: () -> Boolean) { val e = System.currentTimeMillis() + s * 1000; while (!f()) { if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}"); Thread.sleep(25); idle() } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private lateinit var a: AdaService; private lateinit var s: Store; private lateinit var l: Listener
    private fun up(url: String) {
        UiTest().up(); shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText(url)
        s = Store(app); s.name = "Tomi"; s.voiceKey = "k"; s.voice = "v1"; s.providerKey("gemini", "AQ.x"); s.fastest = false; s.liveTried = System.currentTimeMillis(); Vivo.until = 0
        a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque", 20) { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        l = Listener(seg, { "" }, { VoicePrint() }, a); set("listener", l); set("ready", true); set("running", true)
    }
    private fun set(n: String, v: Any?) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
    private fun get(n: String): Any? = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(a)
    private fun ear(loud: Float = 0.2f, n: Int = 10) = repeat(n) { l.captured += 512; AdaService::class.java.getDeclaredMethod("ear", Heard::class.java).apply { isAccessible = true }.invoke(a, Heard(FloatArray(512) { loud }, true, true)) }
    private fun tick() { (get("vivo") as Vivo?)?.tick() }
    private val tone = ByteArray(24_000) { if (it % 4 < 2) 20 else 0 }

    @Test fun llamadaEntera() {
        val got = LinkedBlockingQueue<JSONObject>(); val sounds = java.util.concurrent.atomic.AtomicInteger(); var brief = ""
        Mentira { o, p -> got += o
            o.optJSONObject("setup")?.let { brief = it.toString(); Thread.sleep(300); p.send(Mentira.OPEN) }
            if (o.optJSONObject("realtimeInput")?.has("audio") == true) when (sounds.incrementAndGet()) {
                10 -> { p.send(Mentira.heard("¿cuánta batería")); p.send(Mentira.heard(" me queda?")); p.send(JSONObject("""{"toolCall":{"functionCalls":[{"id":"f1","name":"estado_del_telefono","args":{}}]}}""")) }
                20 -> { p.send(Mentira.heard("nada más, gracias, chau")); p.send(Mentira.said("Chau, Tomi.")); p.send(Mentira.sound(tone)); p.send(Mentira.DONE) } }
            if (o.has("toolResponse")) { p.send(Mentira.sound(tone)); p.send(Mentira.said("Tenés batería")); p.send(Mentira.said(" de sobra.")); p.send(Mentira.DONE) }
        }.use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo"))
            // Apagada, todo sigue como siempre: no se abre nada.
            a.onCalled(); assertNull(get("vivo")); until("escucha") { State.now.phase == Phase.LISTENING }; a.interrupt(); assertTrue(f.paths.isEmpty())
            s.live = true; s.avoidTraining = true; a.onCalled(); assertNull("no entrena", get("vivo")); a.interrupt(); s.avoidTraining = false
            // Bloqueada no manda nada hasta desbloquear.
            val k = app.getSystemService(KeyguardManager::class.java); shadowOf(k).setKeyguardLocked(true); a.onCalled(); assertNull(get("vivo")); until("bloqueada") { State.now.phase == Phase.LISTENING }; a.interrupt(); shadowOf(k).setKeyguardLocked(false); idle(); assertTrue(f.paths.isEmpty())
            a.onCalled(); assertTrue(State.now.line, State.now.line in Phrases.greetings("Tomi")); assertNotNull(get("vivo")); ear()
            until("contesta") { State.now.messages.lastOrNull()?.text == "Tenés batería de sobra." }
            assertEquals("¿cuánta batería me queda?", State.now.messages[State.now.messages.size - 2].let { assertTrue(it.mine); it.text })
            assertTrue(brief, "estado_del_telefono" in brief && Prompt.BYE in brief && "No vuelvas a saludar" in brief)
            val r = got.first { it.has("toolResponse") }.toString(); assertTrue(r, "result" in r && "atería" in r)
            until("sigue") { State.now.phase == Phase.LISTENING }; assertEquals(listOf("¿cuánta batería me queda?", "Tenés batería de sobra."), Mind.get(app).db.shown(2).map { it.text })
            ear(); until("se despide y corta") { State.now.phase == Phase.WAITING }; assertNull(get("vivo")); assertEquals("Chau, Tomi.", State.now.messages.last().text)
            // Esperando el llamado, lo que se oye no va a ningún lado.
            val n = got.size; ear(); Thread.sleep(200); assertEquals(n, got.size)
        }
    }

    @Test fun hablarleEncimaYColgar() {
        val sounds = java.util.concurrent.atomic.AtomicInteger(); val ends = LinkedBlockingQueue<Int>()
        Mentira { o, p -> if (o.has("setup")) p.send(Mentira.OPEN)
            if (o.optJSONObject("realtimeInput")?.has("audio") == true) when (sounds.incrementAndGet()) {
                5 -> { p.send(Mentira.heard("contame algo")); p.send(Mentira.said("Había una vez un gato que quería volar")); repeat(8) { p.send(Mentira.sound(tone)) } }
                15 -> { p.send(JSONObject("""{"serverContent":{"interrupted":true}}""")); p.send(Mentira.DONE); p.send(Mentira.heard("pará")) } }
        }.use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo")); s.live = true; a.onCalled(); ear(n = 5); until("habla") { State.now.partial.startsWith("Había") }; assertEquals(Phase.SPEAKING, State.now.phase); Thread.sleep(300)
            ear(); until("se calla y corta") { State.now.phase == Phase.WAITING }; assertTrue(State.now.messages.last().cut); assertTrue(Mind.get(app).db.shown(1)[0].text, "[acá me interrumpió]" in Mind.get(app).db.shown(1)[0].text)
            // Colgar con el botón mientras abre.
            a.onCalled(); assertNotNull(get("vivo")); a.interrupt(); assertNull(get("vivo")); assertEquals(Phase.WAITING, State.now.phase) }
    }

    @Test fun permisoYDesbloqueo() {
        val got = LinkedBlockingQueue<JSONObject>(); val sounds = java.util.concurrent.atomic.AtomicInteger()
        Mentira { o, p -> got += o; if (o.has("setup")) p.send(Mentira.OPEN)
            if (o.optJSONObject("realtimeInput")?.has("audio") == true && sounds.incrementAndGet() == 5) { p.send(Mentira.heard("decile a Duet")); p.send(JSONObject("""{"toolCall":{"functionCalls":[{"id":"f1","name":"cerrar_app","args":{"nombre":"Reloj"}}]}}""")) }
            if (o.optJSONObject("realtimeInput")?.optString("text")?.contains("desbloqueé") == true) { p.send(Mentira.said("Listo.")); p.send(Mentira.sound(tone)); p.send(Mentira.DONE) }
        }.use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo")); s.live = true
            val pm = shadowOf(app.packageManager); val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.addResolveInfoForIntent(i, android.content.pm.ResolveInfo().apply { nonLocalizedLabel = "Reloj"; activityInfo = android.content.pm.ActivityInfo().apply { packageName = "com.reloj"; name = "R"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.reloj" } } })
            // Se bloquea en el medio: no hace nada, pide desbloquear y después retoma.
            val k = app.getSystemService(KeyguardManager::class.java)
            a.onCalled(); shadowOf(k).setKeyguardLocked(true); ear(); until("pide desbloquear") { a.needsUnlock }; until("se lo cuenta") { got.any { "bloqueado" in it.toString() && it.has("toolResponse") } }
            shadowOf(k).setKeyguardLocked(false); a.unlocked(); until("retoma") { State.now.messages.lastOrNull()?.text == "Listo." }; a.interrupt()
        }
    }

    @Test fun silenciarseHablando() {
        val sounds = java.util.concurrent.atomic.AtomicInteger()
        Mentira { o, p -> if (o.has("setup")) p.send(Mentira.OPEN)
            if (o.optJSONObject("realtimeInput")?.has("audio") == true && sounds.incrementAndGet() == 5) { p.send(Mentira.heard("mutedo")); p.send(Mentira.said("Dale, me callo.")); p.send(Mentira.sound(tone)); p.send(Mentira.DONE) }
        }.use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo")); s.live = true; a.onCalled(); ear(); until("silencia") { State.now.muted }; Thread.sleep(300); idle(); assertFalse(State.now.messages.any { "me callo" in it.text }); assertNotNull("la llamada sigue", get("vivo"))
            a.pause(false); assertFalse(State.now.muted); a.interrupt(); assertFalse(State.now.muted) }
    }
    @Test fun siFallaSigueComoSiempre() {
        Mentira(429) { _, _ -> }.use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo")); s.live = true
            a.onCalled(); until("avisa") { State.now.messages.lastOrNull()?.text?.contains("uso gratis") == true }; assertNull(get("vivo")); until("escucha igual") { State.now.phase == Phase.LISTENING }
            ear(); a.onCommand("¿qué hora es?", FloatArray(1600)); until("contesta igual") { State.now.messages.lastOrNull()?.text?.contains(Regex("Es la|Son las")) == true }
            // No insiste en cada llamado.
            a.interrupt(); a.onCalled(); assertNull(get("vivo")); assertEquals(1, f.paths.size); a.interrupt() }
    }
    @Test fun corteSinRepetirLoHecho() {
        val sounds = java.util.concurrent.atomic.AtomicInteger()
        Mentira { o, p -> if (o.has("setup")) p.send(Mentira.OPEN)
            if (o.optJSONObject("realtimeInput")?.has("audio") == true && sounds.incrementAndGet() == 5) { p.send(Mentira.heard("subí el volumen")); p.send(JSONObject("""{"toolCall":{"functionCalls":[{"id":"f1","name":"volumen","args":{"porcentaje":50}}]}}""")) }
            if (o.has("toolResponse")) p.bye(1011, "internal error")
        }.use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo")); s.live = true; a.onCalled(); ear(); until("sigue") { get("vivo") == null && State.now.phase == Phase.LISTENING }; Thread.sleep(400); idle(); assertEquals("no lo vuelve a pedir", Phase.LISTENING, State.now.phase) }
    }

    @Test fun ensayaSusFrases() {
        Mentira { o, p -> if (o.has("setup")) p.send(Mentira.OPEN); o.optJSONObject("realtimeInput")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { t -> val q = t.substringAfter("«").substringBeforeLast("»"); p.send(Mentira.sound(tone)); p.send(Mentira.said(if (q.startsWith("Bye")) "Claro, $q" else q)); p.send(Mentira.DONE) } }
            .use { f -> up(f.url.replace("ws:", "http:").removeSuffix("/vivo")); s.live = true; val l = Phrases.greetings("Tomi") + Phrases.byes("Tomi"); var first = 0
                assertNull(Vivo.rehearse(app, s, l, { true }, { first++ })); assertEquals(1, first); l.forEach { assertEquals(it, !it.startsWith("Bye"), Vivo.clip(app, s.liveVoice, it).exists()) } }
    }

    @Test fun ajuste() {
        UiTest().up(); s = Store(app); val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun views() = all(act.window.decorView)
        fun sw() = views().filterIsInstance<Switch>().first { it.contentDescription == "Charla en vivo con Gemini" }
        fun pop() = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()!!
        fun msg() = shadowOf(pop()).message.toString()
        act.open("ajustes"); idle(); assertFalse(sw().isChecked); sw().performClick(); idle(); assertTrue("«${msg()}»", "clave de Gemini" in msg()); assertFalse(s.live); pop().dismiss()
        s.providerKey("gemini", "x"); Mind.get(app).reload(); sw().performClick(); idle(); assertTrue(msg(), "va a Google" in msg()); assertFalse("no se prende sin el sí", s.live); assertFalse(sw().isChecked)
        pop().getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick(); idle(); assertFalse(s.live)
        sw().performClick(); idle(); pop().getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); idle(); assertTrue(s.live); assertTrue(sw().isChecked)
        val row = views().first { it.contentDescription == "Voz en vivo. Fresca" }; views().filterIsInstance<EditText>().first { it.hint.toString() == "Buscar un ajuste" }.setText("charla en vivo"); idle()
        val d = act.window.decorView; val b = android.graphics.Bitmap.createBitmap(d.width, d.height, android.graphics.Bitmap.Config.ARGB_8888); d.draw(android.graphics.Canvas(b)); FileOutputStream("vivo-ajuste.png").use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
        assertTrue(row.isShown); sw().performClick(); idle(); assertFalse(s.live)
    }
}
