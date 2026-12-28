package app.ada.movil.core

import app.ada.movil.core.llm.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class RouterTest {
    private val a = FakeServer(); private val b = FakeServer(); private val c = FakeServer(); private val web = FakeServer()
    @After fun stop() = listOf(a, b, c, web).forEach { it.close() }

    private var now = 1_766_500_000_000L // 23/12/2025, 14:26 UTC
    private var saved = ""
    private val db = MemoryStore(); private val history = History(db) { now }
    private val tools = FakeTools(); private val ear = FakeEar(); private val log = ArrayList<String>(); private val gone = ArrayList<String>()
    private var cool = Cooldowns({ saved }, { saved = it }, { now })
    private var key = "clave-secreta-1"; private var online = true; private var tavily = ""
    private fun gemini(vararg m: String = arrayOf("g1")) = OpenAiCompat(Specs.of("gemini"), key, a.url, m.toList(), read = 400, connect = 400, clock = { now })
    private fun groq(vararg m: String = arrayOf("q1")) = OpenAiCompat(Specs.of("groq"), key, b.url, m.toList(), read = 400, connect = 400, clock = { now })
    private var list: () -> List<Provider> = { listOf(gemini(), groq()) }
    private fun router() = Router({ list() }, history, cool, tools, WebSearch({ tavily }, web.url), { "sistema" }, { online }, { now }, {}, { "9" }, { log += it }, {}, { gone += it.spec.id })
    private fun ask(t: String) = FakeEar().let { router().ask(t, it).text }
    private fun roles(g: FakeServer.Got) = g.messages().map { it.getString("role") }

    @Test fun limiteSaltaYRespetaLaEspera() {
        a.say(429, "{}", "retry-after" to "30"); b.say(200, Oa.text("Hola Tomi")); assertEquals("Hola Tomi", ask("uno"))
        now += 29_000; b.say(200, Oa.text("dos")); ask("x"); assertEquals("antes de los 30 s no se la llama", 1, a.got.size)
        now += 2_000; a.say(200, Oa.text("volví")); assertEquals("volví", ask("y"))
        assertEquals("la que vuelve recibe toda la charla", listOf("system", "user", "assistant", "user", "assistant", "user"), roles(a.got.last()))
    }

    @Test fun siNoEntraEnteraLoDice() {
        a.say(200, Oa.full("Son cuatro pasos. El primero es")); val t = ask("contame todo"); assertTrue(t, t.startsWith("Son cuatro pasos.") && t.endsWith("Decime «seguí» y sigo de ahí."))
        assertTrue(a.got[0].body.getInt("max_tokens") >= 4096); assertEquals(t, db.messages().last().text)
    }

    @Test fun nemotronRapidoParaCharlarYUltraParaPensar() {
        val nv = { OpenAiCompat(Specs.of("nvidia"), key, c.url, read = 400, connect = 400, clock = { now }) }; list = { listOf(gemini(), nv()) }
        fun deep(t: String) = FakeEar().let { router().ask(t, it, deep = true).text }
        fun FakeServer.Got.thinks() = body.getJSONObject("chat_template_kwargs").getBoolean("enable_thinking")
        c.say(200, Oa.text("pensado")); assertEquals("pensado", deep("1")); assertEquals(0, a.got.size)
        assertEquals("nvidia/nemotron-3-ultra-550b-a55b", c.got[0].body.getString("model")); assertTrue(c.got[0].thinks()); assertEquals(8192, c.got[0].body.getInt("max_tokens"))
        // Si Ultra no puede, contesta la de siempre.
        c.say(404, "{}"); a.say(200, Oa.text("normal")); assertEquals("normal", deep("2")); assertFalse(a.got[0].body.has("chat_template_kwargs"))
        a.say(429, "{}"); c.say(200, Oa.text("rápido")); assertEquals("rápido", ask("3")); assertTrue("lightning" in c.got[2].body.getString("model")); assertFalse(c.got[2].thinks())
        assertTrue("lightning" in nv().light)
    }

    @Test fun claveMalaNoSeVuelveALlamarHastaCambiarla() {
        a.say(401, """{"error":{"message":"bad key clave-secreta-1"}}"""); b.say(200, Oa.text("x")); ask("1")
        now += 40L * 24 * 3_600_000; b.say(200, Oa.text("x")); ask("2"); assertEquals(1, a.got.size)
        cool = Cooldowns({ saved }, { saved = it }, { now })
        assertEquals("sobrevive a un reinicio", Kind.AUTH, cool.get("gemini")!!.kind)
        cool.clear("gemini"); a.say(200, Oa.text("ya")); assertEquals("ya", ask("3"))
        assertFalse("la clave no aparece en los registros", log.any { key in it })
    }

    /** Con una imagen contesta alguien que la vea, y si nadie puede lo dice en vez de inventar. */
    @Test fun imagenes() {
        fun r() = Router({ list() }, history, cool, tools, WebSearch({ tavily }, web.url), { "sistema" }, { online }, { now }, {}, { "9" }, { log += it }, photo = { if (it == "f.jpg") "QUJD" else null })
        list = { listOf(groq("llama-x"), gemini("gemini-3-flash")) }; a.say(200, Oa.text("Un gato"))
        assertEquals("Un gato", r().ask("¿qué es?", FakeEar(), images = listOf("f.jpg")).text); assertEquals("a la que no ve ni se le pregunta", 0, b.got.size); assertTrue("base64,QUJD" in a.got[0].raw); assertEquals(listOf("f.jpg"), db.all[0].images)
        list = { listOf(groq("llama-x")) }; val e = runCatching { r().ask("¿y esta?", FakeEar(), images = listOf("f.jpg")) }; assertEquals(0, b.got.size); assertTrue(e.exceptionOrNull()!!.message, "imágenes" in e.exceptionOrNull()!!.message!! || "ver" in e.exceptionOrNull()!!.message!!)
    }

    @Test fun errorDelServicioReintentaUnaVezYSalta() {
        a.say(500, ""); a.say(503, ""); b.say(200, Oa.text("ok")); assertEquals("ok", ask("1")); assertEquals(2, a.got.size)
        now += 5_000; b.say(200, Oa.text("ok")); ask("2"); assertEquals("descansa 30 s", 2, a.got.size)
    }

    @Test fun siTardaSalta() {
        a.say(200, Oa.text("tarde"), delay = 3_000); b.say(200, Oa.text("rápido"))
        val t = System.currentTimeMillis(); assertEquals("rápido", ask("1")); assertTrue(System.currentTimeMillis() - t < 2_000)
        assertEquals(Kind.TIMEOUT, cool.get("gemini")!!.kind)
    }

    @Test fun charlaLargaReintentaConLaMitadYDespuesSalta() {
        repeat(200) { i -> db.all += Msg(if (i % 2 == 0) "user" else "assistant", "mensaje $i " + "palabra ".repeat(40), i + 1L) }
        val long = """{"error":{"message":"This model's maximum context length is 8192 tokens"}}"""
        list = { listOf(groq(), gemini()) }
        b.say(400, long); b.say(200, Oa.text("ok")); assertEquals("ok", ask("último"))
        assertTrue(b.got[1].messages().size < b.got[0].messages().size); assertTrue("último" in b.got[1].messages().last().getString("content"))
        b.say(400, long); b.say(400, long); a.say(200, Oa.text("otra")); assertEquals("otra", ask("más")); assertEquals(4, b.got.size)
        assertNull("no es culpa del servicio", cool.get("groq"))
    }

    @Test fun charlaDe200EntraEnVentanaChica() {
        repeat(200) { i -> db.all += Msg(if (i % 2 == 0) "user" else "assistant", "mensaje $i " + "palabra ".repeat(60), i + 1L) }
        list = { listOf(groq()) }; b.say(200, Oa.text("ok")); ask("y ahora")
        assertTrue(Msg.tokens(b.got[0].raw) + 1024 < 8_000); assertEquals("user", b.got[0].messages()[1].getString("role"))
    }

    @Test fun otraSigueElTurnoSinRepetirLaAccion() {
        list = { listOf(groq(), gemini()) }
        b.say(200, Oa.call("linterna", """{"on":true}""")); b.say(429, "{}", "retry-after" to "30")
        a.say(200, Oa.call("linterna", """{"on": true}""", "c2", "F1")); a.say(200, Oa.text("Prendida"))
        assertEquals("Prendida", ask("prendé la linterna")); assertEquals(listOf("""linterna{"on":true}"""), tools.ran)
        val m = a.got[0].messages(); assertEquals("Gemini no acepta acciones ajenas sin firma: van contadas", listOf("system", "user"), m.map { it.getString("role") })
        assertTrue("linterna" in m[1].getString("content") && "Hecho" in m[1].getString("content"))
        val own = a.got[1].messages(); assertEquals("la firma propia vuelve igual", "F1", own[2].getJSONArray("tool_calls").getJSONObject(0).getJSONObject("extra_content").getJSONObject("google").getString("thought_signature"))
        assertTrue("ya estaba hecho" in own[3].getString("content"))
        // El turno siguiente, en otra IA, conoce lo que pasó.
        now += 60_000; b.say(200, Oa.text("Sí")); ask("¿la prendiste?")
        val next = b.got.last().messages(); assertEquals(listOf("system", "user", "assistant", "tool", "assistant", "tool", "assistant", "user"), next.map { it.getString("role") })
        assertEquals("Hecho", next[3].getString("content")); assertFalse(next[2].getJSONArray("tool_calls").getJSONObject(0).getJSONObject("function").has("eager_input_streaming"))
    }

    @Test fun siYaHablabaNoEmpiezaDeNuevoConOtra() {
        a.say(200, Oa.cut("El partido ")); val e = assertThrows(AdaError::class.java) { router().ask("x", ear) }
        assertTrue("cortó" in e.message!!); assertEquals(0, b.got.size); assertEquals("El partido ", ear.heard.toString()); assertTrue(db.all.isEmpty())
    }

    @Test fun accionHechaQuedaAnotadaAunqueFalleLoDemas() {
        a.say(200, Oa.call("linterna", """{"on":true}""", sig = "F")); a.say(400, "{}"); b.say(400, "{}")
        val e = assertThrows(AdaError::class.java) { ask("prendé") }; assertTrue("el modo sin conexión no la repite", e !is Unavailable && "lo hice" in e.message!!)
        assertEquals(listOf("user", "assistant", "tool", "assistant"), db.all.map { it.role })
    }

    @Test fun sinConexionAvisaEnseguida() {
        online = false; assertTrue(assertThrows(Unavailable::class.java) { ask("x") }.offline); assertEquals(0, a.got.size)
        online = true; a.close(); b.close(); assertTrue(assertThrows(Unavailable::class.java) { ask("x") }.offline); assertNull("no se castiga a nadie por la conexión del teléfono", cool.get("gemini"))
    }

    @Test fun cuotaDiariaYModelos() {
        // «quota» sola no significa que se terminó el día.
        a.say(429, """[{"error":{"message":"You exceeded your current quota, limit: GenerateRequestsPerMinutePerProjectPerModel","details":[{"retryDelay":"17s"}]}}]"""); b.say(200, Oa.text("x")); ask("1")
        assertEquals(now + 17_000, cool.get("gemini|g1")!!.until)
        now += 20_000; a.say(429, """{"error":{"message":"quota exceeded: GenerateRequestsPerDayPerProjectPerModel-FreeTier"}}"""); b.say(200, Oa.text("x")); ask("2")
        assertEquals("la medianoche de Google es la del Pacífico", 0L, (cool.get("gemini|g1")!!.until - 8 * 3_600_000) % 86_400_000)
        // El modelo de repuesto tiene su propia cuota y se usa cuando no queda otra.
        list = { listOf(gemini("g1", "g2"), groq()) }; b.say(429, "{}", "x-ratelimit-remaining-tokens" to "0", "x-ratelimit-reset-tokens" to "2m1.5s"); a.say(200, Oa.text("lite")); assertEquals("lite", ask("3"))
        assertEquals("g2", a.got.last().body.getString("model")); assertEquals(now + 121_500, cool.get("groq|q1")!!.until)
        a.say(404, "{}"); val e = assertThrows(Unavailable::class.java) { ask("4") }; assertFalse(e.offline); assertEquals(listOf("gemini"), gone)
    }

    @Test fun busquedaGratis() {
        tavily = "tv"; list = { listOf(groq()) }
        b.say(200, Oa.call(WebSearch.NAME, """{"consulta":"quién ganó"}""")); web.say(200, """{"results":[{"title":"Nota","url":"https://a.com/x","content":"Ganó   Boca"}]}"""); b.say(200, Oa.text("Ganó Boca."))
        val r = router().ask("quién ganó", ear); assertEquals(listOf("Nota" to "https://a.com/x"), r.links); assertTrue("Buscando en internet…" in ear.status)
        assertEquals("Bearer tv", web.got[0].headers["authorization"]); assertTrue("Ganó Boca" in b.got[1].messages().last().getString("content"))
        web.say(432, "{}"); assertTrue("mes" in assertThrows(IllegalArgumentException::class.java) { WebSearch({ "tv" }, web.url).run(JSONObject("""{"consulta":"x"}""")) }.message!!)
    }

    @Test fun resumeLoViejoYSigue() {
        repeat(60) { i -> db.all += Msg(if (i % 2 == 0) "user" else "assistant", "mensaje $i " + "palabra ".repeat(30), i + 1L) }
        val before = history.old()!!; a.say(200, Oa.text("- Hablaron de X.")); router().tidy()
        assertEquals("- Hablaron de X.", db.sum!!.text); assertTrue(db.messages().size < 60 && db.messages().first().role == "user"); assertEquals(before.last().at, db.sum!!.until)
        a.say(200, Oa.text("ok")); ask("sigo"); assertTrue("Hablaron de X" in a.got.last().messages()[0].getString("content"))
        a.say(500, ""); b.say(500, ""); val s = db.sum; router().tidy(); assertSame(s, db.sum)
    }

    @Test fun probarClave() {
        a.say(200, Oa.text("ok")); assertEquals("Anda", Router.check(gemini())); a.say(400, """{"error":{"message":"API key not valid"}}"""); assertEquals("Clave inválida. Motivo: API key not valid", Router.check(gemini()))
        a.say(429, "{}"); assertEquals("Límite alcanzado", Router.check(gemini())); assertEquals("Bearer $key", a.got[0].headers["authorization"])
    }

    @Test fun ventanaNuncaSePasaNiDejaResultadosSueltos() {
        val r = java.util.Random(7)
        repeat(300) {
            db.all.clear(); var t = 0L
            repeat(1 + r.nextInt(40)) { i -> db.all += Msg("user", "x".repeat(r.nextInt(900)), ++t)
                if (r.nextBoolean()) { db.all += Msg("assistant", "", ++t, listOf(Call("c$i", "linterna", "{}"))); db.all += Msg("tool", "y".repeat(r.nextInt(900)), ++t, callId = "c$i") }
                db.all += Msg("assistant", "z".repeat(r.nextInt(900)), ++t) }
            val w = 200 + r.nextInt(6000); val used = r.nextInt(400); val m = history.forWindow(w, used)
            assertTrue(m.sumOf { it.tokens } <= maxOf(0, w / 2 - used)); val ids = m.flatMap { it.calls }.map { it.id }
            assertTrue(m.filter { it.role == "tool" }.all { it.callId in ids }); assertTrue(m.isEmpty() || m[0].role == "user" && m.last() === db.all.last())
        }
    }

    @Test fun idaYVueltaDeFormatos() {
        val h = listOf(Msg("user", "hola", 1), Msg("assistant", "Dale", 2, listOf(Call("call:1", "linterna", """{"on":true}""")), provider = "groq|q1"), Msg("tool", "Hecho", 3, callId = "call:1"), Msg("assistant", "Listo", 4))
        val o = Wire.openAi("S", h, { "h$it" }, { false }).objects()
        assertEquals("[h1]\nhola", o[1].getString("content")); assertEquals("call:1", o[3].getString("tool_call_id")); assertEquals("""{"on":true}""", o[2].getJSONArray("tool_calls").getJSONObject(0).getJSONObject("function").getString("arguments"))
        val k = Wire.claude(h, { "h$it" }).objects(); assertEquals(listOf("user", "assistant", "user", "assistant"), k.map { it.getString("role") })
        val use = k[1].getJSONArray("content").getJSONObject(1); val res = k[2].getJSONArray("content").getJSONObject(0)
        assertEquals("call_1", use.getString("id")); assertEquals("call_1", res.getString("tool_use_id")); assertTrue(use.getJSONObject("input").getBoolean("on"))
        val back = Msg.callsFromJson(JSONArray(Msg.callsToJson(h[1].calls).toString())); assertEquals("linterna", back[0].name); assertNull(back[0].extra)
    }

    @Test fun razonamientoNoSeLee() {
        a.say(200, Oa.cut("<thi") + Oa.cut("nk>secreto</th") + Oa.text("ink>Hola a < b")); assertEquals("Hola a < b", router().ask("x", ear).text); assertEquals("Hola a < b", ear.heard.toString())
    }

    @Test fun ordenesSinConexion() {
        fun off(t: String) = Offline.answer(t, tools, { "Son las tres." }, { "Es martes." })
        assertEquals("Son las tres.", off("¿Qué hora es?")); assertEquals("Hecho", off("Poné el volumen al treinta y cinco por ciento")); off("subí el volumen"); off("bajá el volumen"); off("poné un temporizador de diez minutos"); off("apagá la linterna")
        assertEquals(listOf("""volumen{"porcentaje":35}""", "estado_del_telefono{}", """volumen{"porcentaje":60}""", "estado_del_telefono{}", """volumen{"porcentaje":20}""", """poner_temporizador{"segundos":600}""", """linterna{"encendida":false}"""), tools.ran)
        listOf("¿quién ganó ayer?", "no subas el volumen", "contame de la música de los ochenta", "poné una alarma a las siete").forEach { assertNull(it, off(it)) }
    }

    @Test fun claudeSiguePorSuFormato() {
        a.say(429, "{}"); list = { listOf(gemini(), Claude("k", "claude-opus-5-6", c.url)) }
        c.say(200, "data: {\"type\":\"content_block_start\",\"index\":0,\"content_block\":{\"type\":\"text\",\"text\":\"hola\"}}\n\ndata: {\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\"}}\n\ndata: {\"type\":\"message_stop\"}\n\n")
        db.all += listOf(Msg("user", "antes", 1), Msg("assistant", "", 2, listOf(Call("x", "linterna", "{}", "{}"))), Msg("tool", "Hecho", 3, callId = "x"), Msg("assistant", "Listo", 4))
        assertEquals("hola", ask("1")); assertEquals(listOf("user", "assistant", "user", "assistant", "user"), roles(c.got[0])); assertEquals("sistema", c.got[0].body.getString("system"))
    }

    @Test fun modelosGratisQueCambian() {
        fun m(id: String, t: Long, tools: Boolean = true, end: String? = null) = JSONObject().put("id", id).put("created", t).put("context_length", 64_000).put("expiration_date", end ?: JSONObject.NULL).put("supported_parameters", JSONArray(if (tools) listOf("tools") else listOf("top_p")))
        val l = JSONObject().put("data", JSONArray(listOf(m("a:free", 1), m("b:free", 9), m("c:free", 10, tools = false), m("d", 11), m("e:free", 12, end = "2020-01-01")))).toString()
        assertEquals(listOf("a:free", "b:free"), FreeModels.pick(l, listOf("z:free", "a:free"), now))
        System.getenv("MODELOS")?.let { f -> println("REAL " + FreeModels.pick(java.io.File(f).readText(), Specs.of("openrouter").models, System.currentTimeMillis()) + FreeModels.pick(java.io.File(f).readText(), listOf("no:free"), System.currentTimeMillis())) }
    }

    @Test fun clavesNuevasDeGemini() {
        fun k(code: Int, m: String) = Errors.classify(code, "[{\"error\":{\"code\":$code,\"message\":\"$m\"}}]", { null }, now, "UTC")
        assertEquals(Kind.AUTH, k(400, "Invalid Auth key.").kind); assertEquals(Kind.AUTH, k(400, "Please pass a valid API key").kind)
        assertEquals("Invalid Auth key.", k(400, "Invalid Auth key.").said)
        assertFalse("AQ.Ab8" in k(401, "Bad key AQ.Ab8RN6FALSAFALSAFALSAFALSA, sorry").said!!)
        if (System.getenv("REAL") != null) listOf("AQ.Ab8RN6FALSAFALSAFALSAFALSAFALSAFALSAFALSAFALSAFALSA0", "AIzaSyFALSAFALSAFALSAFALSAFALSAFALSA000").forEach { println("REAL " + Router.check(OpenAiCompat(Specs.of("gemini"), it))) }
    }

    private fun quick(ms: Long) = Router({ list() }, history, cool, tools, WebSearch({ tavily }, web.url), { "sistema" }, { online }, { now }, {}, { "9" }, { log += it }, {}, { gone += it.spec.id }, hedge = ms)
    private fun slow(s: String, f: FakeServer) = OpenAiCompat(Specs.of(s), key, f.url, listOf("m"), read = 4000, connect = 400, clock = { now })

    @Test fun siLaPrimeraNoArrancaContestaLaOtra() {
        list = { listOf(slow("gemini", a), slow("groq", b)) }; a.say(200, Oa.text("tarde"), delay = 3000); b.say(200, Oa.text("rápida"))
        val t0 = System.nanoTime(); val e = FakeEar(); assertEquals("rápida", quick(150).ask("hola", e).text); assertTrue((System.nanoTime() - t0) / 1e6 < 1800)
        assertEquals(listOf("user", "assistant"), db.messages().map { it.role }); assertEquals("rápida", db.messages().last().text)
    }
    @Test fun siArrancaATiempoNoSeLlamaALaOtra() { list = { listOf(slow("gemini", a), slow("groq", b)) }; a.say(200, Oa.text("yo")); assertEquals("yo", quick(700).ask("hola", FakeEar()).text); Thread.sleep(100); assertEquals(0, b.got.size) }
    @Test fun siFallaEnLaCarreraSigueLaOtra() { list = { listOf(slow("gemini", a), slow("groq", b)) }; a.say(500, "{}"); a.say(500, "{}"); b.say(200, Oa.text("acá")); assertEquals("acá", quick(900).ask("hola", FakeEar()).text) }
}
