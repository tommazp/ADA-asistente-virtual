package app.ada.movil
import app.ada.movil.core.llm.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class ChatTest {
    private val modo = File(System.getenv("MODO")!!)
    private val app get() = RuntimeEnvironment.getApplication()
    private fun idle() = org.robolectric.shadows.ShadowLooper.idleMainLooper()
    @Before fun up() { UiTest().up() }
    @Test fun charla() {
        // Red encendida para el simulador.
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java); val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET); Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED); Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        app.filesDir.mkdirs(); File(app.filesDir, "servidor").writeText("http://127.0.0.1:8099")
        val s = Store(app); s.account = "a".repeat(32); listOf("gemini", "groq", "cloudflare").forEach { s.providerKey(it, "clave-$it") }; s.searchKey = "t"
        val m = Mind.get(app); m.reload(); val quiet = object : Stream { override fun onText(delta: String) {}; override fun onStatus(text: String) {}; override fun cancelled() = false }
        fun ask(t: String) = m.router.ask(t, quiet).text.also { println("ADA: $it") }
        modo.writeText("gemini=429"); assertTrue(ask("hola").contains("groq"))
        ask("poné el volumen en 30"); assertEquals(1, m.db.messages().count { it.role == "tool" })
        modo.writeText("gemini=429 groq=401"); assertTrue(ask("¿qué te pedí?").contains("cloudflare")); assertEquals("Revisar clave.", m.status("groq"))
        assertEquals("Revisá otra vez", "Clave inválida. Motivo: x", m.test("groq")); assertEquals("Anda", m.test("cloudflare")); assertEquals("Anda", m.testSearch())
        modo.writeText("gemini=500 groq=500 cloudflare=500"); assertThrows(Exception::class.java) { ask("hola") }; assertNotNull(m.offline("qué hora es"))
        modo.writeText(""); listOf("gemini", "groq", "cloudflare").forEach { m.cooldowns.clear(it) }
        s.cloudUrl = "http://127.0.0.1:8099/supabase"; s.cloudKey = "sb_publishable_x"; s.cloudOn = true; s.memories = listOf("Le gusta Boca")
        println("LOGIN " + m.sync.login("a@b.c", "clave12345", false)); val end = System.currentTimeMillis() + 15000
        while (m.db.toUpload(9).isNotEmpty() && System.currentTimeMillis() < end) { idle(); Thread.sleep(100) }
        val had = m.db.messages().size; assertTrue(had > 5); assertEquals("subió todo", 0, m.db.toUpload(99).size); println("SUBIDOS $had")
        val before = m.db.messages().map { it.text }; m.sync.logout(); m.db.clear(); s.memories = emptyList()
        println("LOGIN2 " + m.sync.login("a@b.c", "clave12345", false)); idle()
        assertEquals("vuelve la charla", before, m.db.messages().map { it.text }); assertEquals(listOf("Le gusta Boca"), s.memories)
        // Dos charlas: suben, vuelven separadas, y al borrar una no vuelve.
        m.fresh(); val two = m.db.chat; ask("una receta de ñoquis"); m.sync.soon(); fun up() { val e = System.currentTimeMillis() + 12000; while ((m.db.toUpload(9).isNotEmpty() || s.cloudGone.isNotEmpty()) && System.currentTimeMillis() < e) { idle(); Thread.sleep(100) } }; up()
        fun again() { m.sync.logout(); m.db.clear(); m.sync.login("a@b.c", "clave12345", false); idle() }
        again(); assertEquals(setOf("", two), m.db.chats().map { it.id }.toSet()); assertEquals(2, m.db.of(two, 9).size); println("CHARLAS ${m.db.chats().map { it.title }}")
        m.remove(two); up(); assertTrue(s.cloudGone.isEmpty()); again(); assertEquals(listOf(""), m.db.chats().map { it.id })
    }
}
