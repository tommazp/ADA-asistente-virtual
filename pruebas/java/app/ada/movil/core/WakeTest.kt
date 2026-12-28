package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class WakeTest {
    @Test fun llamadas() {
        for (s in listOf("Che, Ada.", "Che. hada.", "Escúchame, ada.", "cúchame, hada.", "Ada", "Cheada", "Psst, Ada", "Che boluda Ada", "El Ada.", "¡Despertate, Ada!"))
            assertEquals(s, "", Wake.detect(s)?.command)
    }
    @Test fun llamadaConOrden() {
        assertEquals("¿qué hora es?", Wake.detect("Che, Ada, ¿qué hora es?")?.command)
        assertEquals("abrí Spotify.", Wake.detect("Hola. hada. abrí Spotify.")?.command)
        assertEquals("poné música", Wake.detect("Ada, poné música")?.command)
    }
    @Test fun charlaNormal() {
        for (s in listOf("Che, no pasa nada.", "Cada día me levanto más temprano.", "El hada madrina le dio un vestido", "Hola, Adán, ¿cómo estás?", "Quiero una empanada", "La película del hada", "Me contó Ada que venía mañana", "", "La helada fue muy fuerte"))
            assertNull(s, Wake.detect(s))
    }
    @Test fun frenarYDespedir() {
        assertTrue(Wake.isStop("Pará.")); assertTrue(Wake.isStop("¡Callate, Ada!")); assertFalse(Wake.isStop("Para mañana"))
        assertTrue(Wake.isGoodbye("Nada, gracias.")); assertFalse(Wake.isGoodbye("Gracias por avisar"))
    }
    @Test fun eco() {
        assertTrue(Wake.isEcho("mañana va a llover", "Mañana va a llover por la tarde."))
        assertFalse(Wake.isEcho("y el domingo", "Mañana va a llover por la tarde."))
    }
    @Test fun saludosConNombre() {
        assertTrue(Phrases.greetings("Tomi").contains("Decime, Tomi."))
        assertEquals("Decime.", Phrases.greetings(" ").first())
    }
    @Test fun frases() {
        val out = ArrayList<String>()
        val c = SentenceCutter { out += it }
        "Mañana llueve con 3.5 grados. Llevá **paraguas**, Tomi. Mirá [acá](https://x.com). Fin".chunked(3).forEach(c::push); c.end()
        assertEquals(listOf("Mañana llueve con 3.5 grados.", "Llevá paraguas, Tomi. Mirá acá. Fin"), out)
    }
    @Test fun arrancaEnLaComaSiLaPrimeraEsLarga() {
        val out = ArrayList<String>(); val c = SentenceCutter { out += it }
        c.push("Te cuento que mañana a la tarde va a llover bastante en toda la zona, así que llevá"); assertEquals(listOf("Te cuento que mañana a la tarde va a llover bastante en toda la zona,"), out)
        c.push(" paraguas."); c.end(); assertEquals("así que llevá paraguas.", out.last())
    }
    @Test fun signosQueFrenan() {
        assertEquals("Llueve, llevá campera, la azul, y paraguas.", SentenceCutter.spoken("Llueve; llevá campera (la azul) y paraguas."))
        assertEquals("Mirá, no sé.", SentenceCutter.spoken("Mirá... no sé.")); assertEquals("Listo.", SentenceCutter.spoken("Listo."))
        assertEquals("¿Vamos? Dale, vamos.", SentenceCutter.spoken("¿Vamos? Dale, vamos."))
    }
}
