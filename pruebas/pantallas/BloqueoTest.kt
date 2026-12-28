package app.ada.movil
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.*
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class BloqueoTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun until(what: String, s: Long = 12, f: () -> Boolean) { val e = System.currentTimeMillis() + s * 1000; while (!f()) { if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} «${State.now.line}» ${State.now.messages.map { it.text }}"); org.robolectric.shadows.ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(20) } }

    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(3) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun shot(v: View, n: String, whole: Boolean = false) { idle(); val c = (if (whole) all(v).filterIsInstance<ScrollView>().firstOrNull()?.getChildAt(0) else null) ?: v; val b = Bitmap.createBitmap(c.width, c.height.coerceAtMost(9000), Bitmap.Config.ARGB_8888); Canvas(b).run { drawColor(0xFF0C0B0A.toInt()); c.draw(this) }; File(System.getProperty("user.dir"), "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    private fun small(v: View) = all(v).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 - 3 || it.height < 46 * 3 - 3) }.map { "${it.contentDescription ?: (it as? TextView)?.text} ${it.width}x${it.height}" }

    /** Bloqueado: atiende como siempre, escucha, y recién ahí pide desbloquear. No hace nada hasta entonces. */
    @Test fun atiendeBloqueado() {
        UiTest().up(); shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099")
        val s = Store(app); s.name = "Tomi"; s.voiceKey = "k"; s.voice = "v1"; s.providerKey("groq", "x"); s.fastest = false
        val k = app.getSystemService(KeyguardManager::class.java); shadowOf(k).setKeyguardLocked(true)
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque", 20) { State.now.phase == Phase.OFF }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }
        val l = Listener(seg, { "" }, { VoicePrint() }, a); fun set(n: String, v: Any) = AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
        set("listener", l); set("ready", true); set("running", true); val z = FloatArray(1600)
        a.onCalled(); assertTrue(State.now.line, State.now.line in Phrases.greetings("Tomi")); assertFalse(a.needsUnlock)
        until("escucha bloqueado") { State.now.phase == Phase.LISTENING }
        val u = Robolectric.buildActivity(UnlockActivity::class.java).setup()
        fun note() = all(u.get().window.decorView).filterIsInstance<TextView>().first().text.toString()
        assertEquals("Te escucho", note()); 
        a.onCommand("¿qué hora es?", z); assertTrue(State.now.line, State.now.line in Phrases.locked("Tomi")); until("espera") { a.needsUnlock }
        assertTrue("pide desbloquear", note().startsWith("Desbloqueá")); Thread.sleep(300); assertTrue("no contesta todavía", State.now.messages.isEmpty())
        shadowOf(k).setKeyguardLocked(false); a.unlocked(); until("contesta al desbloquear") { State.now.messages.lastOrNull()?.text?.let { it.startsWith("Son las") || it.startsWith("Es la") } == true }
        until("sigue la charla") { State.now.phase == Phase.LISTENING }; until("se va la pantalla") { u.get().isFinishing || UnlockActivity.current?.isFinishing != false }
        // Despedirse bloqueado no pide nada.
        a.interrupt(); shadowOf(k).setKeyguardLocked(true); a.onCalled(); until("otra vez") { State.now.phase == Phase.LISTENING }; a.onCommand("Gracias, chau", z); until("cierra") { State.now.phase == Phase.WAITING }; assertFalse(a.needsUnlock)
        // Lo simple, si la persona lo habilitó, sin desbloquear.
        s.whileLocked = true; a.onCalled(); until("y otra") { State.now.phase == Phase.LISTENING }; val n = State.now.messages.size; a.onCommand("¿qué hora es?", z); until("hora bloqueado") { State.now.messages.size >= n + 2 }; assertFalse(a.needsUnlock); a.interrupt()
    }

    @Test fun vozUnica() {
        val pcm = java.util.Base64.getEncoder().encodeToString(ByteArray(48000)); val seen = java.util.Collections.synchronizedList(ArrayList<String>())
        val srv = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        Thread { while (!srv.isClosed) { val k = try { srv.accept() } catch (e: Exception) { break }; Thread { runCatching { k.use { c ->
            val inp = c.getInputStream(); val head = StringBuilder(); while (!head.endsWith("\r\n\r\n")) { val b = inp.read(); if (b < 0) return@runCatching; head.append(b.toChar()) }
            repeat(Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0) { inp.read() }
            val p = head.split(" ")[1].substringBefore("?"); seen += p
            val r = when { p.endsWith("/design") -> """{"previews":[${(1..3).joinToString(",") { """{"generated_voice_id":"g$it","audio_base_64":"$pcm"}""" }}],"text":"x"}"""; p.endsWith("/text-to-voice") -> """{"voice_id":"AbCdEfGhIjKlMnOpQrSt"}"""; p.endsWith("/subscription") -> """{"character_count":1500,"character_limit":10000}"""; else -> """{"voices":[]}""" }.toByteArray()
            c.getOutputStream().run { write("HTTP/1.1 200 OK\r\ncontent-length: ${r.size}\r\nconnection: close\r\n\r\n".toByteArray()); write(r); flush() } } } }.start() } }.apply { isDaemon = true }.start()
        UiTest().up(); app.filesDir.mkdirs(); val s = Store(app); File(app.filesDir, "servidor").writeText("http://127.0.0.1:${srv.localPort}")
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get(); fun views() = all(act.window.decorView)
        fun text(t: String) = views().filterIsInstance<TextView>().firstOrNull { it.text.contains(t) && it.isShown }
        act.open("voces"); idle(); assertNotNull(text("Conectar ElevenLabs")); shot(act.window.decorView, "v0-sin-clave")
        s.voiceKey = "k"; act.open("voces"); until("créditos") { text("Te quedan 8.500 de 10.000") != null }; shot(act.window.decorView, "v1-estilos"); assertEquals(emptyList<String>(), small(act.window.decorView))
        views().filterIsInstance<android.widget.Button>().first { b -> b.text.toString() == "Crear tres para elegir" }.performClick(); until("tres") { text("Voz 3") != null }; shot(act.window.decorView, "v2-elegir"); assertEquals(emptyList<String>(), small(act.window.decorView))
        views().first { it.contentDescription == "Escuchar la voz 2" }.performClick(); views().first { it.contentDescription == "Elegir la voz 2" }.performClick()
        until("elegida") { s.voice == "AbCdEfGhIjKlMnOpQrSt" }; assertTrue(s.expressive); until("vuelve") { text("Voz 3") == null && text("Crear tres") != null }; srv.close()
    }
}
