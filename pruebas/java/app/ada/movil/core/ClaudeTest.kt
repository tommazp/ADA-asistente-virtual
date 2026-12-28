package app.ada.movil.core

import app.ada.movil.core.llm.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ClaudeTest {
    private val fake = FakeServer(); private val requests get() = fake.got.map { it.body }
    @After fun stop() = fake.close()
    private val answers = object { operator fun plusAssign(a: Pair<Int, String>) = fake.say(a.first, a.second) }
    private val tools = FakeTools(); private val ran get() = tools.ran
    private var modelo = "claude-opus-5-6"
    private val ev = FakeEar(); private val status get() = ev.status; private val heard get() = ev.heard
    private var now = 1_000_000L
    private val cool = Cooldowns({ "" }, {}, { now })
    private val one by lazy { listOf(Claude("k", modelo, fake.url)) }
    private val history = History(MemoryStore()) { now }
    private val router = Router({ one }, history, cool, tools, null, { "sistema" }, clock = { now }, pause = {})

    private fun sse(stop: String, vararg blocks: Pair<String, List<String>>): String = buildString {
        fun ev(j: String) { append("event: x\ndata: ").append(j).append("\n\n") }
        ev("""{"type":"message_start","message":{"id":"m","container":{"id":"c1"}}}"""); ev("""{"type":"ping"}""")
        blocks.forEachIndexed { i, (b, d) ->
            ev("""{"type":"content_block_start","index":$i,"content_block":$b}""")
            d.forEach { ev("""{"type":"content_block_delta","index":$i,"delta":$it}""") }
            ev("""{"type":"content_block_stop","index":$i}""")
        }
        ev("""{"type":"message_delta","delta":{"stop_reason":"$stop"},"usage":{}}"""); ev("""{"type":"message_stop"}""")
    }
    private fun text(s: String) = """{"type":"text","text":""}""" to listOf("""{"type":"text_delta","text":"$s"}""")

    @Test fun conversacionConHerramienta() {
        answers += 200 to sse("tool_use",
            """{"type":"thinking","thinking":"","signature":""}""" to listOf("""{"type":"signature_delta","signature":"FIRMA"}"""),
            """{"type":"tool_use","id":"t1","name":"linterna","input":{}}""" to listOf("""{"type":"input_json_delta","partial_json":"{\"on\""}""", """{"type":"input_json_delta","partial_json":":true}"}"""),
            """{"type":"tool_use","id":"t2","name":"linterna","input":{}}""" to listOf("""{"type":"input_json_delta","partial_json":"{\"mal\":1}"}"""))
        answers += 200 to sse("end_turn", text("Prendida."))
        assertEquals("Prendida.", router.ask("prendé la linterna", ev).text)
        assertEquals(listOf("""linterna{"on":true}""", """linterna{"mal":1}"""), ran)
        val second = requests[1]; val m = second.getJSONArray("messages")
        assertEquals("FIRMA", m.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("signature"))
        val r = m.getJSONObject(2).getJSONArray("content")
        assertEquals(2, r.length()); assertTrue(r.getJSONObject(1).getBoolean("is_error"))
        assertEquals("c1", second.getString("container"))
        assertEquals("default", second.getString("fallbacks"))
        assertFalse(second.has("temperature") || second.has("thinking") || second.has("tool_choice"))
        assertEquals("2026-10-21", fake.got[0].headers["anthropic-version"])
    }

    @Test fun historialSoloCrece() {
        repeat(3) { answers += 200 to sse("end_turn", text("r$it")) }
        repeat(3) { router.ask("p$it", ev) }
        val a = requests[1].getJSONArray("messages"); val b = requests[2].getJSONArray("messages")
        for (i in 0 until a.length()) assertTrue(a.getJSONObject(i).similar(b.getJSONObject(i)))
        assertEquals(5, b.length())
    }

    @Test fun busquedaConFuentes() {
        answers += 200 to sse("pause_turn", """{"type":"server_tool_use","id":"s1","name":"web_search","input":{}}""" to listOf("""{"type":"input_json_delta","partial_json":"{\"query\":\"x\"}"}"""))
        answers += 200 to sse("end_turn", """{"type":"web_search_tool_result","tool_use_id":"s1","content":[]}""" to emptyList(),
            """{"type":"text","text":""}""" to listOf("""{"type":"text_delta","text":"Ganó Boca."}""", """{"type":"citations_delta","citation":{"type":"web_search_result_location","url":"https://a.com/x","title":"Nota"}}"""))
        val r = router.ask("quién ganó", ev)
        assertEquals(listOf("Nota" to "https://a.com/x"), r.links); assertEquals(listOf("Buscando en internet…"), status)
        assertEquals("assistant", requests[1].getJSONArray("messages").getJSONObject(1).getString("role"))
    }

    @Test fun reintentaYTraduceErrores() {
        answers += 529 to "{}"; answers += 200 to sse("end_turn", text("ok"))
        assertEquals("ok", router.ask("a", ev).text)
        answers += 401 to """{"error":{"message":"bad"}}"""
        val e = assertThrows(AdaError::class.java) { router.ask("b", ev) }
        assertTrue(e.fatal && "claves" in e.message!!)
        cool.clear("claude"); answers += 400 to """{"error":{"message":"Your credit balance is too low"}}"""
        assertThrows(Unavailable::class.java) { router.ask("b", ev) }; assertEquals(Kind.CREDIT, cool.get("claude")!!.kind); cool.clear("claude")
        answers += 200 to sse("end_turn", text("sigue"))
        router.ask("c", ev)
        assertEquals("los turnos fallidos no quedan", 3, requests.last().getJSONArray("messages").length())
    }

    @Test fun cortarADespuesDeHablarNoRepite() {
        answers += 200 to sse("end_turn", text("hola")).substringBefore("event: x\ndata: {\"type\":\"message_delta\"")
        assertThrows(AdaError::class.java) { router.ask("a", ev) }
        assertEquals(1, requests.size); assertEquals("hola", heard.toString())
    }

    @Test fun cancelar() {
        ev.cancel = true; answers += 200 to sse("end_turn", text("x"))
        assertThrows(Cancelled::class.java) { router.ask("a", ev) }
    }

    @Test fun haikuSinRespaldo() {
        modelo = "claude-haiku-5-5"; answers += 200 to sse("end_turn", text("x")); router.ask("a", ev)
        assertFalse(requests[0].has("fallbacks"))
    }

    @Test fun respaldoAMitadDeRespuesta() {
        val b = listOf("""{"type":"thinking","thinking":""}""", """{"type":"text","text":"a"}""", """{"type":"tool_use","id":"1"}""", """{"type":"fallback"}""", """{"type":"thinking","thinking":""}""", """{"type":"text","text":"b"}""").map(::JSONObject)
        assertEquals(listOf("text", "fallback", "thinking", "text"), Claude.sendable(b).objects().map { it.getString("type") })
    }
}
