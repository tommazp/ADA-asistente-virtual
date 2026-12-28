package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class FluidoTest {
    private val ANSWER = "Mañana va a estar lindo en Rosario, con veintiséis grados y casi nada de viento. A la noche refresca un poco, así que llevate un abrigo liviano. El domingo, en cambio, se larga a llover a la tarde. Si pensabas ir al río, andá el sábado temprano, que hay menos gente y el sol todavía no pega tanto. Dale. Avisame si querés que te lo recuerde."
    private fun cut(b: Bites, vararg t: String): List<String> { val o = ArrayList<String>(); SentenceCutter(b) { o += it }.run { t.forEach(::push); end() }; return o }

    /** Reproduce lo que haría el teléfono y devuelve cuánto tardó en sonar y cuánto silencio de más hubo entre tramos. */
    private fun play(r: Runway, parts: List<String>, fixed: Double, per: Double, voice: Double): Pair<Double, Double> {
        val done = ArrayList<Double>(); var at = 0.0; for (p in parts) { at += fixed + per * p.length; done += at }
        var t = done[0]; while (true) { val ready = done.takeWhile { it <= t }.size; val left = parts.drop(ready); val w = r.hold(r.lasts(parts.take(ready).sumOf { it.length }), left.map { it.length }, (t - done[ready - 1]).toLong(), false); if (w < 30 || t - done[0] >= 1800) break; t += minOf(w, 40) }
        val first = t; var gap = 0.0; for (i in parts.indices) { if (done[i] > t) { gap += done[i] - t; t = done[i] }; t += voice * parts[i].length }; return first to gap
    }
    @Test fun hablaDeCorridoAunqueElTelefonoSeaLento() {
        for ((f, p) in listOf(60.0 to 2.0, 350.0 to 8.0, 1200.0 to 22.0, 1800.0 to 30.0, 2300.0 to 32.0)) {
            val r = Runway(); val v = 64.0; repeat(3) { for (k in listOf(20, 60, 110, 170)) r.learn(k, (f + p * k).toLong(), (v * k).toLong()) }
            assertEquals("aprende lo fijo", f, r.fixed, f * 0.3 + 100); val parts = cut(r.bites(), ANSWER); val (first, gap) = play(r, parts, f, p, v)
            val was = cut(Bites(11, 60, 140), ANSWER); val done = play(Runway(), was, f, p, v)
            println("FLUIDO fijo $f letra $p tramos ${parts.map { it.length }} arranca ${first.toInt()} silencio ${gap.toInt()} | antes ${was.map { it.length }}")
            assertTrue("se corta $gap con $f", gap < 350); assertTrue("tarda $first con $f", first < f + p * 90 + 1900); assertTrue(done.first > 0)
        }
        val s = ArrayList<String>(); Runway("", { s += it }).learn(80, 900, 5000); val r = Runway(s.last()); assertEquals(s.last().substringBefore(' ').toDouble(), r.fixed, 0.1); assertEquals(1100.0, Runway("cualquier cosa").fixed, 0.1)
    }
    @Test fun nadaDeAVer() {
        assertEquals("Mañana llueve.", cut(Bites(), "A ver, mañana ", "llueve.").joinToString(" ")); assertEquals("Son las tres y cuarto.", cut(Bites(), "Mmm, a ver. Son las tres y cuarto.").joinToString(" ")); assertEquals("¿Qué querés comer hoy?", cut(Bites(), "Bueno, a ver... ¿qué querés comer hoy?").joinToString(" ").replace("¿qué", "¿Qué"))
        assertEquals("A ver si mañana llueve en serio.", cut(Bites(), "A ver si mañana llueve en serio.").joinToString(" ")); assertEquals("Vamos a ver, dijo el ciego.", Phrases.direct("Vamos a ver, dijo el ciego."))
        for (s in Phrases.WAITING + Phrases.greetings("Tomi")) assertFalse(s, "a ver" in s.lowercase())
    }
    @Test fun lasListasVanSeguidas() {
        val l = cut(Bites(50, 80, 140), "Para la torta necesitás:\n- Harina\n- Dos huevos\n- Azúcar\n- Un poco de leche\n\nEso es todo lo que lleva, y sale en una hora.")
        assertTrue("$l", l.size <= 3); assertTrue(l.joinToString(" "), "Harina. Dos huevos. Azúcar. Un poco de leche." in l.joinToString(" "))
    }
    @Test fun seDaCuentaDeQueSeVa() {
        for (s in listOf("No, no. Chau, chau", "No, no, chao chao.", "no, no, chauchao.", "Bueno, chau ADA.", "bueno chaguadea.", "bueno, chaguadea.", "buena chagua de", "Chavo.", "chao.", "Ya está echao.", "Ya está chavo.", "listo cha.", "Chau, nos vemos.", "chaunos vemos.", "ya nos vemos", "Chavo hasta mañana.", "Chausta mañana.", "Chauchi", "dale. chaos, gracias.", "Dale, chaugras.", "No nada más chau", "me las tomo", "Bueno, me rajo.", "nos estamos viendo", "Listo, te corto.", "Sí, sí, gracias, chau, besos.", "Bueno, dale, nos re vimos"))
            assertTrue(s, Wake.isGoodbye(s, true))
        for (s in listOf("contame del chavo", "poné el chavo del ocho", "cómo se dice chau en inglés", "no, no", "sí, dale", "quiero un taichi cerca", "no, mañana no", "cha cha cha", "está echado el perro", "qué chagua hay")) assertFalse(s, Wake.isGoodbye(s, true))
        assertEquals("poné la alarma a las siete", Wake.leaving("poné la alarma a las siete, chau"))
        assertTrue(Bye.mutual("No, no. Fachau", "Chau, Tomás. Que tengas una buena noche.")); assertTrue(Bye.mutual("bueno guarea", "¡Nos vemos! Que descanses."))
        assertFalse(Bye.mutual("cómo se dice chau en inglés", "Se dice bye o goodbye.")); assertFalse(Bye.mutual("qué hago mañana", "Tenés dentista a las diez.")); assertFalse(Bye.mutual("hola", "Hola, ¿nos vemos mañana?"))
    }
    @Test fun elMicrofonoSeVeConTodosLosColores() { for (c in Tint.all) assertTrue("${c.id} ${Tint.contrast(c.solid)}", Tint.contrast(c.solid) >= 3.5) }
}
