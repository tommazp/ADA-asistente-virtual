package app.ada.movil.core

import app.ada.movil.core.llm.Msg
import org.junit.Assert.*
import org.junit.Test

/** De la 2.1: reconocer voces, elegir cómo escuchar y sacar charla. */
class CharlaTest {
    // Una «voz» de mentira: el primer número dice de quién es.
    private fun voice(who: Int, seconds: Double) = FloatArray((seconds * 16000).toInt()) { who.toFloat() }
    private fun traits(a: FloatArray) = FloatArray(8) { if (it == a.last().toInt()) 1f else 0.05f }

    @Test fun aprendeLaVozYDescartaLasDemas() {
        var saved = ""; val w = Who(::traits, "") { saved = it }
        assertFalse("sin conocer a nadie no descarta", w.stranger(voice(3, 2.0), true, true))
        w.learn(voice(1, 1.0)); assertEquals("muy corto no enseña", "", saved)
        repeat(3) { w.learn(voice(1, 2.0)) }; assertTrue(w.ready)
        assertFalse(w.stranger(voice(1, 2.0), true, false)); assertTrue(w.stranger(voice(3, 2.0), true, false))
        assertFalse("sin nada sonando atiende a cualquiera", w.stranger(voice(3, 2.0), false, false)); assertTrue("salvo que pida solo la suya", w.stranger(voice(3, 2.0), false, true))
        assertFalse("muy corto no se sabe", w.stranger(voice(3, 0.5), true, false))
        // Se guarda y se vuelve a cargar igual; nada de audio.
        val again = Who(::traits, saved); assertTrue(again.ready); assertFalse(again.stranger(voice(1, 2.0), true, false)); assertTrue(again.stranger(voice(3, 2.0), true, false)); assertTrue(saved.length < 200)
        // Otra persona que la llama también queda conocida, pero la principal sigue siendo la misma.
        repeat(3) { w.learn(voice(2, 2.0)) }; assertEquals(2, w.known); w.learn(voice(1, 2.0))
        assertFalse(w.stranger(voice(2, 2.0), true, false)); assertTrue(w.stranger(voice(2, 2.0), false, true))
        w.forget(); assertFalse(w.ready); assertEquals("", saved)
        assertFalse(Who(::traits, "cualquier:cosa;rota").ready)
    }
    @Test fun seReconoceASiMisma() {
        val w = Who(::traits); w.hers(voice(5, 3.0)); assertTrue(w.stranger(voice(5, 2.0), true, false)); assertFalse(w.stranger(voice(1, 2.0), true, false))
        w.learn(voice(5, 2.0)); w.learn(voice(5, 2.0)); w.learn(voice(5, 2.0)); assertFalse("su voz nunca se aprende como persona", w.ready)
        assertTrue(w.isHer(voice(5, 2.0))); assertFalse("otra voz no es ella", w.isHer(voice(1, 2.0))); assertFalse("sin muestra no opina", Who(::traits).isHer(voice(5, 2.0)))
        // Alguien hablándole encima: la mezcla se parece a las dos, y no se descarta.
        val mix = Who({ a -> traits(a).also { t -> if (a[0] != a.last()) { t.fill(0.05f); t[a[0].toInt()] = 1f; t[a.last().toInt()] = 1f; t[7] = 1f; t[6] = 1f; t[0] = 1f } } }); mix.hers(voice(5, 3.0)); assertFalse(mix.isHer(voice(1, 1.0) + voice(5, 1.0)))
    }
    /** Al final de un tramo con música habló la persona: no se pierde. */
    @Test fun hablarEncimaDeLaMusica() {
        val w = Who(::traits); repeat(3) { w.learn(voice(1, 2.0)) }
        assertFalse(w.stranger(voice(3, 4.0) + voice(1, 2.0), true, false))
    }

    @Test fun eligeComoEscuchar() {
        var saved = ""; val t = Tuner { saved = it }; fun talk(ok: Boolean) = repeat(400) { t.note(ok) }
        assertEquals(Tuner.Way.BOTH, t.way); talk(false); assertEquals("no cambia mientras habla", Tuner.Way.BOTH, t.way)
        assertTrue(t.idle()); assertEquals(Tuner.Way.OWN, t.way); talk(true); assertFalse(t.idle()); assertEquals(Tuner.Way.OWN, t.way)
        assertEquals(Tuner.Way.OWN, Tuner(saved).way)
        talk(false); talk(false); talk(false); assertTrue("dejó de andar: vuelve a buscar", t.idle())
        // Si ninguna anda bien, se queda con la mejor.
        val u = Tuner(); repeat(400) { u.note(it % 3 == 0) }; u.idle(); repeat(400) { u.note(it % 2 == 0) }; u.idle(); assertEquals(Tuner.Way.CALL, u.way); repeat(400) { u.note(false) }; u.idle(); assertEquals(Tuner.Way.OWN, u.way)
        assertEquals(Tuner.Way.BOTH, Tuner("basura").way)
    }

    @Test fun cuandoSacarCharla() {
        val h = 3_600_000L; val now = 1000 * h; fun due(how: Spark.How = Spark.How.SOME, hour: Int = 15, talked: Long = 5, sparked: Long = 24, today: Int = 0, ignored: Int = 0) = Spark.due(how, now, hour, now - talked * h, now - sparked * h, today, ignored)
        assertTrue(due()); assertFalse(due(how = Spark.How.OFF)); assertFalse(due(hour = 9)); assertFalse(due(hour = 22)); assertFalse(due(talked = 1)); assertTrue(due(how = Spark.How.OFTEN, talked = 1)); assertFalse(due(today = 2))
        assertFalse("no insiste si no le contestan", due(sparked = 5, ignored = 1)); assertTrue(due(sparked = 9, ignored = 1)); assertFalse(due(sparked = 500, ignored = 4))
    }
    @Test fun loQueDiceAlSacarCharla() {
        assertEquals("Che, ¿y al final cómo te fue con la bici?", Spark.read("«Che, ¿y al final cómo te fue con la bici?»"))
        assertNull(Spark.read("NADA")); assertNull(Spark.read("nada.")); assertNull(Spark.read("")); assertNull(Spark.read("a".repeat(400)))
        assertNull("no repite", Spark.read("Contame, ¿cómo te fue con la bici nueva?", listOf("Che, ¿y al final cómo te fue con la bici nueva?")))
        val r = Spark.request("Tomi", "Le gusta el humor seco", listOf("Tiene una bici"), listOf(Msg("user", "me compré una bici", 1), Msg("assistant", "¡Buena!", 2)), "jueves, 15:00", false, listOf("Che, algo"))
        for (x in listOf("Tomi", "humor seco", "Tiene una bici", "Persona: me compré una bici", "ADA: ¡Buena!", "jueves", "Che, algo")) assertTrue(x, x in r)
        assertTrue("quedó callada" in Spark.request("", "", emptyList(), emptyList(), "", true, emptyList()))
        assertTrue(Spark.chatty("hoy estuve arreglando la bici todo el día", "Qué bueno, ¿y quedó andando bien o le falta algo todavía?")); assertFalse(Spark.chatty("poné música", "Dale, ahí te pongo algo lindo para escuchar un rato."))
    }
    @Test fun imagenesConMenosPalabras() { val p = Pictures({ "" }, ""); assertEquals("puente Golden Gate", p.shorter("foto del puente Golden Gate al atardecer con niebla")); assertNull(p.shorter("gatos")) }
    @Test fun sabeQueSacoCharla() {
        val p = Prompt.system("Tomi", emptyList(), opened = "¿Y la bici?"); assertTrue("«¿Y la bici?»" in p); assertTrue("Tené presente lo que vas diciendo" in p); assertFalse("Recién sacaste charla" in Prompt.system("Tomi", emptyList()))
    }
    @Test fun noArrancaEnUnaComaTemprana() {
        fun first(h: Boolean): String { val o = ArrayList<String>(); val c = SentenceCutter(if (h) Bites(20, 60, 140) else Bites(70, 100, 140)) { o += it }; c.push("Eso depende de la ciudad, porque en algunas conviene más el colectivo y en otras la bici te resuelve todo. Fin. "); c.end(); return o[0] }
        assertTrue(first(true).endsWith("todo.")); assertTrue(first(false).length > 60)
    }

    // ---- El oído con música ----
    private class Talk(val parts: List<Triple<Double, Double, String>>, val song: Boolean) : Segmenter {
        var now = 0L; var i = 0; val t get() = now / 16000.0
        override fun accept(chunk: FloatArray) { now += chunk.size }
        // La canción nunca hace una pausa: el detector cree que siempre hay alguien hablando.
        override fun speaking() = song && t > 2.5 || parts.any { t >= it.first && t < it.first + it.second + 0.45 }
        override fun next(): Pair<Long, Int>? { val p = parts.getOrNull(i) ?: return null; if (t < p.first + p.second + 0.45) return null; i++; return (p.first * 16000).toLong() to (p.second * 16000).toInt() }
    }
    private fun listen(seconds: Double, parts: List<Triple<Double, Double, String>>, song: Boolean, foreign: (Double) -> Boolean): Pair<List<String>, List<String>> {
        val s = Talk(parts, song); lateinit var l: Listener; val log = ArrayList<String>(); val shown = ArrayList<String>()
        l = Listener(s, { parts.getOrNull(s.i - 1)?.third ?: "letra de la canción" }, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() { log += "llamada"; l.listen(4.0) }; override fun onHearing() {}; override fun onStop() { log += "frenar" }; override fun onSilence() { log += "silencio" }
            override fun onCommand(text: String, audio: FloatArray) { log += "pedido: $text" + if (l.sampled) " (muestra)" else ""; if (log.size < 6) l.listen(4.0) }
            override fun onHeard(text: String, talking: Boolean) { if (text.isNotEmpty()) shown += text }
        }, watched = { true }, stranger = { _, risky -> risky && foreign(s.t) }, noisy = { song })
        repeat((seconds * 16000 / 512).toInt()) { l.feed(FloatArray(512) { 0.1f }) }
        return log to shown
    }
    /** Sin música: su propia voz no la interrumpe aunque se la entienda distinta de lo que dijo; la de la persona sí. */
    @Test fun noSeInterrumpeSola() {
        for (own in listOf(true, false)) {
            var n = 0L; val seg = object : Segmenter { override fun accept(chunk: FloatArray) { n += chunk.size }; override fun speaking() = n > 16000; override fun next(): Pair<Long, Int>? = null }
            var cuts = 0; val l = Listener(seg, { "quiero saber cuánto cuesta aquello" }, { VoicePrint() }, object : Listener.Out { override fun onCalled() {}; override fun onHearing() {}; override fun onCommand(text: String, audio: FloatArray) {}; override fun onSilence() {}; override fun onStop() {}; override fun onBarge(): Boolean { cuts++; return true } }, hers = { own })
            l.speaking = "Mirá, el río crece en verano por el deshielo."; l.busy(); repeat(5 * 16000 / 512) { l.feed(FloatArray(512) { 0.1f }) }
            assertEquals(if (own) 0 else 1, minOf(cuts, 1))
        }
    }
    /** Suena una canción sin parar después del llamado: ni la escribe, ni la contesta, ni se queda esperando para siempre. */
    @Test fun laCancionNoEsUnPedido() {
        val (log, shown) = listen(12.0, listOf(Triple(1.0, 0.8, "Che, Ada."), Triple(3.0, 3.0, "baila conmigo hasta el amanecer")), true) { it > 2 }
        assertEquals(listOf("llamada", "silencio"), log); assertEquals(emptyList<String>(), shown)
    }
    @Test fun soloLaPrimeraDespuesDelLlamadoEsMuestra() {
        val (log, _) = listen(14.0, listOf(Triple(1.0, 0.8, "Che, Ada."), Triple(3.0, 1.5, "¿quién ganó ayer?"), Triple(7.0, 1.5, "¿y el domingo?")), false) { true }
        assertEquals(listOf("llamada", "pedido: ¿quién ganó ayer? (muestra)", "pedido: ¿y el domingo?", "silencio"), log)
    }
}
