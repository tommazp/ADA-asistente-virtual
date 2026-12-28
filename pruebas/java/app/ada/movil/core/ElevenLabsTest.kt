package app.ada.movil.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress

class ElevenLabsTest {
    private var code = 200; private var answer = ByteArray(0); private var path = ""; private var body = ""; private var sent = ""
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            path = x.requestURI.toString(); body = x.requestBody.readBytes().toString(Charsets.ISO_8859_1); sent = x.requestHeaders.getFirst("xi-api-key")
            x.sendResponseHeaders(code, 0); x.responseBody.use { o -> var i = 0; while (i < answer.size) { val n = minOf(777, answer.size - i); o.write(answer, i, n); o.flush(); i += n } }
        }
        start()
    }
    private val e = ElevenLabs({ "k" }, "http://127.0.0.1:${server.address.port}")
    @After fun stop() = server.stop(0)

    @Test fun audioEnteroYEnMuestrasCompletas() {
        answer = ByteArray(20_002) { it.toByte() }; val got = ArrayList<ByteArray>()
        e.speak("Hola", "voz1", false, "", { got += it }, { false })
        assertTrue(got.all { it.size % 2 == 0 }); assertArrayEquals(answer, got.reduce { a, b -> a + b })
        assertTrue(path.contains("voz1/stream")); assertTrue("eleven_flash_v2_5" in body); assertEquals("k", sent)
    }
    @Test fun sinTurboUsaLaComun() {
        val seen = ArrayList<String>(); val s2 = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x ->
                val b = x.requestBody.readBytes().toString(Charsets.UTF_8); val turbo = "eleven_v4_turbo" in b; seen += if (turbo) "turbo" else "v4"
                val r = if (turbo) """{"detail":{"message":"model not available"}}""".toByteArray() else ByteArray(4000)
                x.sendResponseHeaders(if (turbo) 400 else 200, r.size.toLong()); x.responseBody.use { it.write(r) }
            }; start()
        }
        val v = ElevenLabs({ "k" }, "http://127.0.0.1:${s2.address.port}"); var n = 0
        repeat(2) { v.speak("Hola", "voz1", true, "antes", { n += it.size }, { false }) }; s2.stop(0)
        assertEquals(listOf("turbo", "v4", "v4"), seen); assertEquals(8000, n)
    }
    @Test fun erroresClaros() {
        code = 402; answer = """{"detail":{"status":"paid_plan_required"}}""".toByteArray()
        val p = assertThrows(ElevenLabs.Problem::class.java) { e.speak("a", "voz1", false, "", {}, { false }) }
        assertTrue(p.fatal && "plan pago" in p.message!!)
        code = 503; answer = ByteArray(0); assertFalse(assertThrows(ElevenLabs.Problem::class.java) { e.speak("a", "voz1", false, "", {}, { false }) }.fatal)
    }
    @Test fun transcribir() {
        answer = """{"text":" Abrí Spotify. "}""".toByteArray(); assertEquals("Abrí Spotify.", e.transcribe(FloatArray(1600)))
        assertTrue("scribe_v3" in body && "pcm_s16le_16" in body)
    }
    @Test fun oidoNuevoOElDeAntes() {
        val seen = ArrayList<String>(); val s2 = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x -> val b = x.requestBody.readBytes().toString(Charsets.ISO_8859_1); val new = "scribe_v3" in b; seen += if (new) "v3" else "v2"
                val r = (if (new) """{"detail":{"message":"model_id not available"}}""" else """{"text":"Hola"}""").toByteArray(); x.sendResponseHeaders(if (new) 400 else 200, r.size.toLong()); x.responseBody.use { it.write(r) } }; start() }
        val v = ElevenLabs({ "k" }, "http://127.0.0.1:${s2.address.port}"); repeat(2) { assertEquals("Hola", v.transcribe(FloatArray(1600))) }; s2.stop(0); assertEquals(listOf("v3", "v2", "v2"), seen)
    }
    @Test fun inventarYQuedarseUna() {
        val pcm = ByteArray(4800) { it.toByte() }; answer = """{"previews":[{"generated_voice_id":"g1","audio_base_64":"${java.util.Base64.getEncoder().encodeToString(pcm)}","media_type":"audio/pcm","duration_secs":0.1,"language":"es"}],"text":"x"}""".toByteArray()
        val l = e.design("Una voz", "Muestra"); assertEquals("g1", l.single().id); assertArrayEquals(pcm, l.single().audio)
        assertTrue(path.startsWith("/v1/text-to-voice/design?output_format=pcm_24000")); assertTrue("eleven_ttv_v4" in body && "Una voz" in body)
        answer = """{"voice_id":"AbCdEfGhIjKlMnOpQrSt","name":"ADA"}""".toByteArray(); assertEquals("AbCdEfGhIjKlMnOpQrSt", e.adopt("g1", "ADA", "Una voz")); assertEquals("/v1/text-to-voice", path); assertTrue("\"generated_voice_id\":\"g1\"" in body)
        answer = """{"voice_id":"../otra"}""".toByteArray(); assertThrows(ElevenLabs.Problem::class.java) { e.adopt("g1", "ADA", "x") }
        code = 401; answer = """{"detail":{"status":"missing_permissions"}}""".toByteArray(); assertTrue("crear voces" in assertThrows(ElevenLabs.Problem::class.java) { e.design("a", "b") }.message!!)
        code = 400; answer = """{"detail":{"status":"voice_limit_reached"}}""".toByteArray(); assertTrue("todas las voces" in assertThrows(ElevenLabs.Problem::class.java) { e.adopt("a", "b", "c") }.message!!)
    }
    @Test fun creditos() {
        answer = """{"character_count":2500,"character_limit":10000}""".toByteArray(); assertEquals(7500 to 10000, e.credits()); code = 401; assertNull(e.credits())
    }
}
