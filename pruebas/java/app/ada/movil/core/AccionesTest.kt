package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class AccionesTest {
    private fun p(t: String) = Fast.parse(t)?.let { a -> a.tool + ": " + a.data.filterKeys { it != "directo" }.values.joinToString(" | ") }

    @Test fun musica() {
        for ((t, e) in listOf(
            "Poné el álbum Bocanada de Gustavo Cerati" to "Bocanada de Gustavo Cerati | album | musica",
            "Poneme el disco Artaud" to "Artaud | album | musica",
            "Reproducí la canción De música ligera de Soda Stereo" to "De música ligera de Soda Stereo | cancion | musica",
            "Poné música de Los Redondos" to "Los Redondos | artista | musica",
            "Poné algo de Charly García" to "Charly García | artista | musica",
            "Poné Soda Stereo" to "Soda Stereo | cualquiera | musica",
            "Quiero escuchar La Renga en YouTube Music" to "La Renga | cualquiera | musica",
            "Che Ada, poné Duki en Spotify, por favor" to "Duki | cualquiera | spotify",
            "Poné mi playlist de gimnasio" to "gimnasio | lista | musica",
            "Poné el video de Bizarrap con Shakira" to "Bizarrap con Shakira | video | youtube",
            "Entrá a YouTube y reproducí el video Luzu en vivo de hoy" to "Luzu en vivo de hoy | video | youtube",
            "Abrí YouTube y poné un tutorial de asado" to "un tutorial de asado | cualquiera | youtube",
            "Buscá recetas de pan en YouTube" to "recetas de pan | buscar | youtube",
            "Poné las canciones que me gustan" to "mis me gusta | favoritas | musica",
            "entró a YouTube y reprodució el vídeo de Bizarrap" to "Bizarrap | video | youtube",
            "Quiero ver el tráiler de Dune" to "Dune | video | youtube",
        )) assertEquals(t, "reproducir: $e", p(t))
    }
    @Test fun controles() {
        for ((t, e) in listOf("Pausá" to "pausar", "Pausá la música" to "pausar", "Siguiente tema" to "siguiente", "Pasá la canción" to "siguiente", "Siguiente" to "siguiente", "Seguí con la música" to "reproducir", "Poné música" to "reproducir", "Poné la anterior" to "anterior", "La canción anterior" to null, "Canción anterior" to "anterior"))
            assertEquals(t, e?.let { "musica: $it" }, p(t))
    }
    @Test fun otras() {
        assertEquals("abrir_app: WhatsApp", p("Abrí WhatsApp")); assertEquals("abrir_app: Google Maps", p("Abrime Google Maps, por favor"))
        assertEquals("mapa: Avenida Corrientes 1234 | true", p("Llevame a Avenida Corrientes 1234"))
        assertEquals("poner_alarma: 7 | 30", p("Despertame a las siete y media")); assertEquals("poner_alarma: 21 | 0", p("Poné una alarma a las nueve de la noche"))
        assertEquals("poner_alarma: 6 | 45", p("Poné una alarma a las siete menos cuarto de la mañana")); assertEquals("poner_alarma: 18 | 5", p("Poné una alarma para las 18:05"))
    }
    @Test fun recordatorios() {
        for ((t, e) in listOf("Recordame en veinte minutos sacar la pizza" to "1200 | Sacar la pizza", "Avisame dentro de media hora que llame a mamá" to "1800 | Llame a mamá", "Haceme acordar de tomar la pastilla en dos horas" to "7200 | Tomar la pastilla",
            "Recordame apagar el horno en treinta y cinco minutos" to "2100 | Apagar el horno", "Recordame en una hora y media ir al super" to "5400 | Ir al super")) assertEquals(t, "poner_temporizador: $e", p(t))
        for (t in listOf("Recordame mañana llamar a Juan", "Recordame que tengo turno en el médico", "Recordame en un rato lavar", "Avisame en qué minuto hizo el gol")) assertNull(t, p(t))
    }
    @Test fun aFondo() {
        for (t in listOf("Pensalo bien, ¿me conviene alquilar o comprar?", "Analizá a fondo este problema", "Usá Nemotron y decime", "Preguntale a Nemotron qué opina")) assertTrue(t, app.ada.movil.core.llm.Deep.asked(t))
        for (t in listOf("¿Qué pensás de Boca?", "Está muy bien", "¿Qué es Nemotron?", "Ando bien, ¿y vos?")) assertFalse(t, app.ada.movil.core.llm.Deep.asked(t))
    }
    /** Lo dudoso lo resuelve la IA. */
    @Test fun loDudosoNo() {
        for (t in listOf("Poné la mesa", "Poné un recordatorio para mañana", "Poné una alarma a las siete", "Poné eso", "Poné música y subí el volumen", "No pongas música", "Poné el modo avión", "Llevame a casa", "Abrí el chat de Ana", "Abrí la puerta",
            "Escuchá lo que te digo", "Mostrame las noticias", "¿Qué tema es este?", "Me gusta la música de Charly", "Chamigo, poné música", "Hacé que Chamigo ponga una cita", "Anda bien el celular", "Poné atención", "Quiero que me cuentes un cuento", "Poné la tele", "¿Quién canta la canción De música ligera?", "Reproducí", "Poné otra cosa", "Entró Juan y reprodujo todo", "Tocá el botón", "Poné un tema"))
            assertNull(t, p(t))
        assertFalse(Fast.parse("Poné Soda Stereo")!!.closed); assertTrue(Fast.parse("Pausá")!!.closed)
    }
    @Test fun nombresParecidos() {
        fun near(a: String, b: String) = Names.gap(a, b) <= 0.34
        assertTrue(near("potifi", "spotify")); assertTrue(near("guasap", "whatsapp")); assertTrue(near("istagram", "instagram")); assertFalse(near("camara", "calculadora")); assertFalse(near("banco", "facebook")); assertFalse(near("telegram", "instagram"))
    }

    private fun item(kind: String, id: String, title: String, ch: String) = """{"id":{"${kind}Id":"$id"},"snippet":{"title":"$title","channelTitle":"$ch"}}"""
    @Test fun buscador() = FakeServer().use { s ->
        var saved = emptyList<String>(); val f = Finder({ "clave" }, { "tav" }, { saved }, { saved = it }, s.url, s.url)
        s.say(200, """{"items":[${item("video", "aaaaaaaaaaa", "De Música Ligera (cover)", "Juan")},${item("video", "bbbbbbbbbbb", "De Música Ligera", "Soda Stereo - Topic")}]}""")
        assertEquals("https://music.youtube.com/watch?v=bbbbbbbbbbb", f.find("de musica ligera soda stereo", "cancion")!!.url(true))
        assertEquals("clave", s.got[0].headers["x-goog-api-key"]); assertFalse("clave" in s.got[0].path)
        // La segunda vez sale de la memoria, sin gastar.
        assertEquals("bbbbbbbbbbb", f.find("De Música Ligera, Soda Stereo", "cancion")!!.video); assertEquals(1, s.got.size)
        s.say(200, """{"items":[${item("playlist", "PLxxxxxxxxxxxx", "Bocanada Gustavo Cerati album", "Ana")},${item("playlist", "OLAK5uy_abcdefgh", "Bocanada", "Gustavo Cerati - Topic")}]}"""); s.say(200, """{"items":[{"snippet":{"resourceId":{"videoId":"ccccccccccc"}}}]}""")
        assertEquals("https://music.youtube.com/watch?v=ccccccccccc&list=OLAK5uy_abcdefgh", f.find("Bocanada de Gustavo Cerati", "album")!!.url(true))
        // Sin cupo en YouTube, prueba con el buscador.
        s.say(403, "{}"); s.say(200, """{"results":[{"url":"https://www.youtube.com/watch?v=ddddddddddd","title":"Dune trailer - YouTube"},{"url":"https://www.youtube.com/@canal","title":"Dune"}]}""")
        assertEquals("https://www.youtube.com/watch?v=ddddddddddd", f.find("trailer de Dune", "video")!!.url(false))
        s.say(500, ""); s.say(200, """{"results":[]}"""); assertNull(f.find("algo rarisimo", "video")); assertEquals(3, saved.size)
        s.say(403, "{}"); assertTrue("permiso" in f.test())
    }

    // ---- El oído ----

    private class Vad(val hold: Double = 0.45) : Segmenter {
        var now = 0L; var from = -1L; var last = 0L; val q = ArrayDeque<Pair<Long, Int>>()
        override fun accept(chunk: FloatArray) { val on = Near.db(chunk, 0, chunk.size) > -50; if (on) { if (from < 0) from = now; last = now + chunk.size }; now += chunk.size; if (from >= 0 && now - last > hold * 16000) { q += from to (last - from).toInt(); from = -1 } }
        override fun speaking() = from >= 0
        override fun next() = q.removeFirstOrNull()
    }
    private fun voice(s: Double, amp: Float) = FloatArray((s * 16000).toInt()) { amp * kotlin.math.sin(it * 0.1f) }
    private fun mix(total: Double, vararg p: Pair<Double, FloatArray>) = FloatArray((total * 16000).toInt()).also { o -> p.forEach { (at, x) -> val f = (at * 16000).toInt(); for (i in x.indices) if (f + i < o.size) o[f + i] += x[i] } }

    private fun hear(audio: FloatArray, near: Near?, quick: (String) -> Boolean, say: (FloatArray) -> String): List<Pair<Double, String>> {
        val log = ArrayList<Pair<Double, String>>(); var t = 0.0; lateinit var l: Listener
        l = Listener(Vad(), say, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() { log += t to "llamada"; l.listen(8.0) }; override fun onHearing() {}
            override fun onCommand(text: String, audio: FloatArray) { log += t to text; l.rest() }
            override fun onSilence() { log += t to "silencio" }; override fun onStop() {}
        }, near, quick, { quick(it) || Fast.parse(it) != null })
        for (i in audio.indices step 512) { if (i + 512 > audio.size) break; t = i / 16000.0; l.feed(audio.copyOfRange(i, i + 512)) }
        return log
    }
    @Test fun ordenCompletaSaleAntes() {
        val a = mix(6.0, 1.0 to voice(1.5, .3f)); var n = 0
        val fast = hear(a, null, { true }) { n++; "Che Ada, pausá la música" }; val slow = hear(a, null, { false }) { "Che Ada, pausá la música" }
        assertEquals(1, fast.size); assertEquals("pausá la música", fast[0].second); assertEquals(1, slow.size)
        assertTrue("$fast $slow", fast[0].first - 2.5 < 0.3 && slow[0].first - fast[0].first > 0.3); assertEquals("una sola transcripción", 1, n)
    }
    @Test fun soloQuienEstaCerca() {
        // Cuando termina de hablar sigue sonando una tele, 26 dB más baja.
        val a = mix(14.0, 0.5 to voice(1.0, .3f), 3.0 to voice(1.5, .3f), 2.6 to voice(9.0, .015f))
        fun loud(x: FloatArray) = (0 until x.size / 512).count { Near.db(x, it * 512, it * 512 + 512) > -25 } * 512 / 16000.0
        fun said(x: FloatArray) = if (x.size > 3 * 16000) "comprar pan y la tele" else if (loud(x) > 1.4) "comprar pan" else "Che, Ada"
        var saved = 0f; val near = Near({ Near.NORMAL }, null) { saved = it }
        val good = hear(a, near, { false }, ::said); assertEquals("$good", listOf("llamada", "comprar pan"), good.map { it.second }); assertTrue("$good", good[1].first < 6.5); assertTrue(saved < -10 && saved > -20)
        assertTrue(hear(a, null, { false }, ::said).last().first > 10)
        // Con la tele prendida desde antes, igual oye el llamado limpio.
        val tv = mix(16.0, 0.0 to voice(15.0, .02f), 5.0 to voice(1.0, .3f), 8.0 to voice(1.5, .3f)); val n2 = Near({ Near.NORMAL }, null) {}
        val r = hear(tv, n2, { false }) { x -> val s = loud(x); if (s > 1.4) "comprar pan" else if (s > 0.9) "Che, Ada" else "tele" }
        assertEquals("$r", "llamada", r.first().second); assertEquals("$r", 2, r.size); assertTrue("$r", r[0].first < 7.2 && r[1].first < 11.5)
        // Una voz lejana no la llama; con «todo», sí.
        val far = mix(4.0, 1.0 to voice(1.0, .006f)); assertEquals(0, hear(far, Near({ Near.NORMAL }, -13f) {}, { false }) { "Che, Ada" }.size); assertEquals("llamada", hear(far, Near({ Near.ALL }, -13f) {}, { false }) { "Che, Ada" }[0].second)
    }
}
