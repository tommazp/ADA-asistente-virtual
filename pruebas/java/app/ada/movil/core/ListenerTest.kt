package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class ListenerTest {
    /** Guion: cada tramo es (segundo en que empieza, duración, lo que se transcribe). */
    private class Script(val parts: List<Triple<Double, Double, String>>) : Segmenter {
        var now = 0L; var i = 0
        override fun accept(chunk: FloatArray) { now += chunk.size }
        fun t() = now / 16000.0
        override fun speaking() = parts.any { t() >= it.first && t() < it.first + it.second + 0.45 }
        override fun next(): Pair<Long, Int>? {
            val p = parts.getOrNull(i) ?: return null
            if (t() < p.first + p.second + 0.45) return null
            i++; return (p.first * 16000).toLong() to (p.second * 16000).toInt()
        }
    }
    private val log = ArrayList<String>()

    private fun run(seconds: Double, vararg p: Triple<Double, Double, String>, act: (Listener, String) -> Unit = { l, e -> if (e == "llamada") l.greet("Decime, Tomi.") }, start: (Listener) -> Unit = {}) {
        val s = Script(p.toList()); lateinit var l: Listener; var n = 0
        fun hit(e: String) { log += e; act(l, e) }
        l = Listener(s, { p[s.i - 1].third.also { n++ } }, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() = hit("llamada"); override fun onHearing() = hit("oyendo")
            override fun onCommand(text: String, audio: FloatArray) { assertTrue(audio.isNotEmpty()); hit("pedido: $text") }
            override fun onSilence() = hit("silencio"); override fun onStop() = hit("frenar")
        }, order = { Fast.parse(it) != null })
        start(l)
        repeat((seconds * 16000 / 512).toInt()) { l.feed(FloatArray(512)) }
    }

    @Test fun llamadaYPedidoSeparados() {
        run(12.0, Triple(1.0, .7, "Che, Ada."), Triple(4.0, 1.0, "¿Qué hora es?"), act = { l, e -> if (e == "llamada") l.listen(8.0) })
        assertEquals(listOf("llamada", "pedido: ¿Qué hora es?"), log)
    }
    @Test fun todoDeCorrido() {
        run(6.0, Triple(1.0, 2.0, "Che, Ada, poné música")); assertEquals(listOf("oyendo", "pedido: poné música"), log)
    }
    @Test fun pausaCortaDespuesDelNombre() {
        run(8.0, Triple(1.0, .7, "Che, Ada."), Triple(2.2, 1.0, "poné música")); assertEquals(listOf("llamada", "pedido: poné música"), log)
    }
    @Test fun pedidoConPausaEnElMedio() {
        run(9.0, Triple(1.0, .7, "Ada"), Triple(3.0, 1.0, "recordame"), Triple(4.8, 1.0, "comprar pan"), act = { l, e -> if (e == "llamada") l.listen(8.0) }); assertEquals("pedido: recordame comprar pan", log.last())
    }
    /** El llamado solo enciende: un resto de una o dos palabras no se toma como pedido. */
    @Test fun elLlamadoSoloEnciende() {
        run(12.0, Triple(1.0, 2.0, "Che, Ada, eh mirá"), Triple(5.0, 1.5, "¿Quién ganó ayer?")); assertEquals(listOf("llamada", "pedido: ¿Quién ganó ayer?"), log); log.clear()
        // Si ya dijo la consulta entera sin parar, no se pierde.
        run(6.0, Triple(1.0, 2.0, "Che, Ada, ¿quién ganó ayer?")); assertEquals(listOf("oyendo", "pedido: ¿quién ganó ayer?"), log)
    }
    /** Mientras saluda ya escucha, y no se oye a sí misma. */
    @Test fun hablarleEncimaDelSaludo() {
        run(12.0, Triple(1.0, .7, "Eu, Ada"), Triple(2.4, .8, "Decime, Tommy"), Triple(4.0, 1.5, "Decime, Tomi, ¿quién ganó ayer?")); assertEquals(listOf("llamada", "pedido: ¿quién ganó ayer?"), log)
    }
    /** Con el sonido de verdad contesta a los 0,2 s de silencio, no cuando se cierra el tramo. */
    @Test fun contestaAlToque() {
        var n = 0L; var at = -1L; val said = ArrayList<String>(); val calls = "Eu, Ada"; var sent = false
        // El detector junta el llamado y el pedido en un solo tramo.
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) { n += chunk.size }; override fun speaking() = n in 16000..64000; override fun next() = if (n > 64000 && !sent) { sent = true; 16000L to 40000 } else null }
        lateinit var l: Listener
        l = Listener(seg, { if (at < 0) calls else if (Near.level(it) < -60) "" else "¿Quién ganó ayer?" }, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() { at = n; l.greet("Decime.") }; override fun onHearing() {}; override fun onCommand(text: String, audio: FloatArray) { said += text }; override fun onSilence() {}; override fun onStop() {}
        })
        repeat(200) { val t = n; l.feed(FloatArray(512) { i -> if (t in 16000..27200 || t in 33600..56000) (if (i % 2 == 0) .1f else -.1f) else 0f }) }
        assertTrue("a los ${(at - 27200) / 16} ms", at in 27200..(27200 + 16 * 300)); assertEquals(listOf("¿Quién ganó ayer?"), said)
    }
    @Test fun soloElLlamado() {
        for (t in listOf("Che, Ada.", "Eu Ada", "Cuchame, ada", "Ada", "Hola, Ada", "Escuchame Ada", "Chi hada", "Eu, Adá")) assertTrue(t, Wake.summons(t))
        for (t in listOf("Cuando vino Ada", "La hada", "Che, Ada, poné", "Che")) assertFalse(t, Wake.summons(t))
    }
    @Test fun esperaSegunLoQueSeDijo() {
        assertTrue(Listener.patience("¿Qué hora es?") < Listener.patience("contame algo lindo"))
        assertTrue("las órdenes de acción esperan menos", Listener.patience("poné música de Soda Stereo") < Listener.patience("contame algo lindo de Soda"))
        assertTrue(Listener.patience("recordame mañana a las ocho comprar") < Listener.patience("recordame mañana comprar pan y"))
        assertEquals(1.1 + Listener.CALM, Listener.patience("mandale un mensaje a"), 0.0); assertEquals(0.2, Listener.patience("contame algo lindo de Soda", 0.0), 0.0)
        assertTrue("deja tomar aire", Listener.patience("contame algo lindo de Soda") >= 0.7)
    }
    @Test fun charlaAjenaNoLaDespierta() { run(6.0, Triple(1.0, 2.0, "No pasa nada, che")); assertEquals(emptyList<String>(), log) }
    @Test fun nadieHabla() { run(9.0, start = { it.listen(6.0) }); assertEquals(listOf("silencio"), log) }
    @Test fun interrumpirlaMientrasHabla() {
        run(6.0, Triple(1.0, .7, "Che, Ada"), start = { it.busy(); it.speaking = "Mañana llueve" }, act = { l, e -> if (e == "frenar") l.rest() })
        assertEquals(listOf("frenar", "llamada"), log)
    }
    @Test fun callateYEco() {
        run(8.0, Triple(1.0, .7, "mañana llueve"), Triple(3.0, .7, "¡Pará!"), start = { it.busy(); it.speaking = "Mañana llueve" }); assertEquals(listOf("frenar"), log)
    }
    // ---- Hablarle encima ----

    /** Suena todo el tiempo [voice]; lo que se oye en cada momento lo dice [says]. */
    private fun over(seconds: Double, until: Double, says: (Double) -> String, allowed: Boolean = true, open: Boolean = true, start: (Listener) -> Unit): List<String> {
        val out = ArrayList<String>(); var n = 0L; lateinit var l: Listener; var sent = false; val t = { n / 16000.0 }
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) { n += chunk.size }; override fun speaking() = t() < until; override fun next() = if (t() >= until && !sent) { sent = true; 1600L to (until * 16000).toInt() - 1600 } else null }
        l = Listener(seg, { a -> says(t()) }, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() { out += "llamada" }; override fun onHearing() { out += "oyendo ${"%.1f".format(java.util.Locale.US, t())}" }; override fun onCommand(text: String, audio: FloatArray) { out += "pedido: $text" }
            override fun onSilence() { out += "silencio" }; override fun onStop() { out += "frenar"; l.rest() }
            override fun onBarge(): Boolean { if (allowed) { out += "se calla"; l.speaking = ""; l.rest() }; return allowed }; override fun onFalseBarge() { out += "por nada" }; override fun onDoubt() { out += "duda" }
        }, order = { Fast.parse(it) != null }, open = { open })
        start(l); repeat((seconds * 16000 / 512).toInt()) { val on = t() < until; l.feed(FloatArray(512) { i -> if (on) (if (i % 2 == 0) .1f else -.1f) else 0f }) }
        return out
    }
    private val rain = "Mañana llueve toda la tarde en Buenos Aires con dieciocho grados"
    @Test fun seCallaCuandoLeHablanEncima() {
        val r = over(8.0, 4.0, { t -> if (t < 2) "mañana llueve toda" else if (t < 3.9) "no pará quiero saber" else "no pará quiero saber del domingo" }, start = { it.busy(); it.speaking = rain })
        assertEquals("se calla", r[0]); assertTrue("enseguida: ${r[1]}", r[1].removePrefix("oyendo ").toDouble() < 3.0); assertEquals("pedido: no pará quiero saber del domingo", r[2]); assertEquals(3, r.size)
    }
    @Test fun suPropiaVozNoLaCorta() {
        for (echo in listOf("mañana llueve toda la tarde", "llueve toda la tarde en Buenos", "mañana llave toda la tarde", "con dieciocho grado")) assertEquals(echo, emptyList<String>(), over(6.0, 4.0, { echo }, start = { it.busy(); it.speaking = rain }).filter { it == "se calla" || it.startsWith("pedido") })
        assertEquals("un «ajá» no la corta", emptyList<String>(), over(6.0, 2.0, { "ajá" }, start = { it.busy(); it.speaking = rain }))
        assertEquals("apagado", emptyList<String>(), over(6.0, 3.0, { "quiero saber otra cosa" }, open = false, start = { it.busy(); it.speaking = rain }).filter { it != "frenar" })
        assertEquals("si no se puede cortar, sigue", emptyList<String>(), over(6.0, 3.0, { "quiero saber otra cosa" }, allowed = false, start = { it.busy(); it.speaking = rain }))
    }
    @Test fun seguirHablandoMientrasPiensa() {
        assertEquals("pedido: y también para el sábado", over(6.0, 2.0, { "y también para el sábado" }, start = { it.busy() }).last())
        assertEquals("frenar", over(4.0, 2.0, { "¡Pará!" }, start = { it.busy(); it.speaking = rain }).first())
        val nada = over(20.0, 2.0, { t -> if (t < 1.9) "quiero saber otra cosa" else "" }, start = { it.busy(); it.speaking = rain }); assertEquals(listOf("por nada", "silencio"), nada.takeLast(2))
    }

    /** La primera pasada no entiende; la segunda, con más margen, sí. */
    @Test fun loCortoSeVuelveAOir() {
        var calls = 0; val heard = ArrayList<String>(); var queue: Pair<Long, Int>? = 0L to 11200
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next() = queue.also { queue = null } }
        val l = Listener(seg, { if (++calls == 1) "" else "Che, Ada." }, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() { heard += "llamada" }; override fun onHearing() {}; override fun onCommand(text: String, audio: FloatArray) {}; override fun onSilence() {}; override fun onStop() {}
        })
        repeat(20) { l.feed(FloatArray(512)) }
        assertEquals(listOf("llamada"), heard); assertEquals(2, calls)
    }
}
