package app.ada.movil.core

import app.ada.movil.core.llm.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class SetupTest {
    private val a = FakeServer(); private val b = FakeServer()
    @After fun stop() { a.close(); b.close() }

    @Test fun eligeModeloYEsfuerzoHablando() {
        fun m(t: String) = Setup.parse(t)?.let { it.model to it.effort }
        assertEquals("nemotron-3.5-lightning" to null, m("Usá Nemotron")); assertEquals("nemotron-3-ultra" to null, m("Che ADA, usá Nemotron Ultra por favor"))
        assertEquals("nemotron-3-ultra" to Effort.HIGH, m("Cambiá a Nemotron Ultra con esfuerzo alto")); assertEquals("claude-sonnet-5-6" to null, m("Cambiá el modelo a Sonnet"))
        assertEquals("claude-opus-5-6" to Effort.MEDIUM, m("Usá Opus 5.6 medio")); assertEquals("auto" to null, m("Poné el modelo automático")); assertEquals("groq" to null, m("Pasate a Groq"))
        assertEquals("gemini" to null, m("usá Gemini")); assertEquals("gemini-3.5-flash-lite" to null, m("usá Gemini Flash Lite"))
        assertEquals(null to Effort.HIGH, m("Poné el esfuerzo en alto")); assertEquals(null to Effort.FAST, m("esfuerzo rápido")); assertEquals(null to Effort.HIGH, m("subí el esfuerzo"))
        assertTrue(Setup.parse("¿Qué modelo estás usando?")!!.asks)
        for (t in listOf("Usá Nemotron y decime cuánto es dos más dos", "Poné Opus de Vivaldi", "Usá la linterna", "Pasá a la siguiente", "Cambiá la canción", "¿Qué es Gemini?", "Hacé un esfuerzo", "Pasame el modelo del auto", "poné música", "Subí el volumen", "¿Qué hora es?", "Pensalo bien")) assertNull(t, Setup.parse(t))
    }

    @Test fun conectaHablandoOEscribiendo() {
        fun c(t: String) = Setup.parse(t)?.connect
        assertEquals("nvidia", c("conectar NVIDIA")); assertEquals("youtube", c("Quiero conectar YouTube")); assertEquals("nvidia", c("¿Dónde consigo la clave de Nvidia?")); assertEquals("code", c("conectá Claude Code")); assertEquals("claude", c("agregá la clave de Claude"))
        assertEquals("elevenlabs", c("conectame ElevenLabs")); assertEquals("supabase", c("conectar la nube")); assertEquals("gemini", c("¿Cómo hago la clave de Gemini?")); assertEquals("groq", c("desconectá Groq"))
        for (t in listOf("conexiones", "abrí las conexiones", "¿Qué tengo conectado?", "¿Qué puedo conectar?", "quiero conectar una app", "conectar apis")) assertTrue(t, Setup.parse(t)?.list == true)
        for (t in listOf("conectá el bluetooth", "conectate al wifi", "poné YouTube", "poné un video en YouTube", "abrí YouTube", "¿Qué tenés?", "qué hay", "borrá la nube de la foto", "¿Cómo hago pan?", "Chamigo, conectá mi correo", "Claude Code, conectá la base")) assertNull(t, Setup.parse(t))
    }

    @Test fun reconoceUnaClaveYNoLaConfunde() {
        val x = "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q7R8"
        for ((k, id) in listOf("nvapi-$x" to "nvidia", "gsk_$x" to "groq", "sk-or-v1-$x" to "openrouter", "sk-ant-api03-$x" to "claude", "sk-ant-oat01-$x" to "code", "tvly-dev-$x" to "tavily", "sk_0123456789abcdef0123456789abcdef0123456789abcdef" to "elevenlabs", "AQ.$x" to "gemini", "sb_publishable_$x" to "supabase")) {
            val f = Keys.find("esta es mi clave: $k, guardala")!!; assertEquals(k, f.key); assertEquals(id, f.service); assertEquals(id, Keys.kind(k))
        }
        assertNull(Keys.find("AIza$x")!!.service); assertEquals("youtube", Keys.find("clave de YouTube AIza$x")!!.service); assertEquals("cloudflare", Keys.find("la de Cloudflare es $x")!!.service)
        assertTrue(Keys.find("sb_secret_$x")!!.forbidden); assertNull(Keys.find(x)!!.service)
        for (t in listOf("Hola, ¿cómo andás?", "https://ejemplo.com/$x", "Mandale un mensaje al 1123456789", "supercalifragilisticoespialidoso y otorrinolaringologicamente", "el archivo informe-final-de-la-reunion-del-lunes.pdf", "gsk_ es el comienzo")) assertNull(t, Keys.find(t))
    }

    @Test fun elElegidoVaPrimeroYSiNoPuedeSigueOtro() {
        var pick = Choice("nvidia|nvidia/nemotron-3-ultra-550b-a55b", Effort.HIGH); val db = MemoryStore()
        val r = Router({ listOf(OpenAiCompat(Specs.of("gemini"), "k", a.url), OpenAiCompat(Specs.of("nvidia"), "k", b.url)) }, History(db), Cooldowns({ "" }, {}), FakeTools(), null, { "s" }, choice = { pick })
        b.say(200, Oa.text("uno")); assertEquals("uno", r.ask("1", FakeEar()).text); assertEquals(0, a.got.size)
        b.got[0].body.let { assertEquals("nvidia/nemotron-3-ultra-550b-a55b", it.getString("model")); assertTrue(it.getJSONObject("chat_template_kwargs").getBoolean("enable_thinking")); assertEquals(8192, it.getInt("max_tokens")) }
        pick = Choice("nvidia|nvidia/nemotron-3.5-lightning-30b-a3b"); b.say(200, Oa.text("dos")); r.ask("2", FakeEar())
        b.got[1].body.let { assertTrue("lightning" in it.getString("model")); assertFalse(it.getJSONObject("chat_template_kwargs").getBoolean("enable_thinking")); assertEquals(4096, it.getInt("max_tokens")) }
        b.say(429, "{}"); a.say(200, Oa.text("tres")); assertEquals("tres", r.ask("3", FakeEar()).text); assertEquals("low", a.got[0].body.getString("reasoning_effort"))
        pick = Choice("", Effort.MEDIUM); a.say(200, Oa.text("cuatro")); r.ask("4", FakeEar()); assertEquals("medium", a.got[1].body.getString("reasoning_effort"))
        pick = Choice("gemini|ya-no-existe"); a.say(200, Oa.text("cinco")); assertEquals("cinco", r.ask("5", FakeEar()).text)
    }

    @Test fun nombresYEsfuerzos() {
        for (s in Specs.all) for (m in s.models) assertFalse(m, Models.of(s.id, m).name.contains("/"))
        assertEquals("Nemotron 3.5 Lightning", Models.of("openrouter", "nvidia/nemotron-3.5-lightning:free").name); assertEquals("Gemma 4 31B", Models.of("openrouter", "google/gemma-4-31b-it:free").name)
        assertEquals(Effort.HIGH, Models.effort("nvidia", Effort.MEDIUM)); assertNull(Models.effort("cloudflare", Effort.HIGH)); assertEquals(Effort.MEDIUM, Models.effort(null, Effort.MEDIUM))
        assertEquals(Setup.SERVICES.map { it.id }.toSet().containsAll(Specs.all.map { it.id }), true)
    }
}
