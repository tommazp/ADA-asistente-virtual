package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

class HellosTest {
    private fun at(y: Int, m: Int, d: Int, h: Int = 10) = LocalDateTime.of(y, m, d, h, 0)
    @Test fun fechas() {
        assertEquals(LocalDate.of(2026, 4, 5), Hellos.easter(2026)); assertEquals(LocalDate.of(2027, 3, 28), Hellos.easter(2027)); assertEquals(LocalDate.of(2024, 3, 31), Hellos.easter(2024))
        fun s(y: Int, m: Int, d: Int) = Hellos.special(LocalDate.of(y, m, d)).joinToString(" ")
        assertTrue("Pascuas" in s(2026, 4, 5)); assertTrue("carnaval" in s(2026, 2, 16)); assertTrue("Viernes Santo" in s(2026, 4, 3)); assertTrue("Quedan 5 días de 2026" in s(2026, 12, 26)); assertTrue("Queda 1 día de 2026" in s(2026, 12, 30)); assertTrue("Día de la Madre" in s(2026, 10, 18)); assertTrue("Padre" in s(2026, 6, 21)); assertEquals("", s(2026, 11, 4)); assertTrue("Viernes 13" in s(2026, 11, 13)); assertTrue("Faltan 2 días para Navidad" in s(2026, 12, 23))
    }
    @Test fun recuerdos() { val d = LocalDate.of(2026, 3, 14)
        assertTrue(Hellos.dates(listOf("Mi cumple es el 14 de marzo"), d).any { "Feliz cumple" in it }); assertTrue(Hellos.dates(listOf("Cumple años el 14 de marzo"), d).any { "Feliz cumple" in it }); assertEquals(listOf("Hoy es el cumple de Ana. ¿Le mandamos un saludo?"), Hellos.dates(listOf("El cumple de Ana es el 14 de marzo"), d))
        assertEquals(listOf("De hoy me habías contado esto: «El 14 de marzo entrega el proyecto»."), Hellos.dates(listOf("El 14 de marzo entrega el proyecto."), d)); assertEquals(emptyList<String>(), Hellos.dates(listOf("Mi cumple es el 15 de marzo", "Es alérgico al maní", "Viaja el 99 de marzo"), d)) }
    @Test fun situaciones() {
        val m = Moment(at(2026, 11, 4, 19), listOf("Leer"), 2, "Agua" to 9, "Dentista" to "20:30", "Reunión", listOf("Viaje a Salta" to 1, "Charla nueva" to 2, "Receta" to 32), away = 0, degrees = 33, rain = true); val l = Hellos.situation(m)
        for (t in listOf("Te falta solo «Leer»", "9 días seguidos de «Agua»", "«Dentista» a las 20:30", "Mañana tenés «Reunión»", "33 grados", "paraguas")) assertTrue(t, l.any { t in it }); assertTrue(Hellos.recall(m).any { it == "Ayer hablamos de «Viaje a Salta». ¿Seguimos?" }); assertTrue(Hellos.recall(m).none { "Charla nueva" in it }); assertTrue(Hellos.recall(m).any { "Hace un mes" in it })
        assertTrue(Hellos.situation(Moment(at(2026, 11, 4), listOf("A", "B"), vacation = true)).isEmpty())
    }
    /** No repite las últimas, varía mucho y ninguna queda mal escrita. */
    @Test fun variadas() { val dice = Random(7); val seen = ArrayList<String>(); val m = Moment(at(2026, 11, 4)); repeat(400) { val t = Hellos.pick(m, seen.takeLast(30), dice); assertFalse(t, t in seen.takeLast(30)); seen += t }; assertTrue("${seen.toSet().size}", seen.toSet().size > 45)
        for (h in 0..23) for (d in 1..7) assertTrue(Hellos.hour(at(2026, 11, d, h)).size >= 5); val all = Hellos.ALWAYS + (0..364).flatMap { Hellos.special(LocalDate.of(2026, 1, 1).plusDays(it.toLong())) }; for (t in all) { assertTrue(t, t.length <= 90 && t.last() in ".?!"); assertEquals(t, t.count { it == '¿' }, t.count { it == '?' }); assertEquals(t, t.count { it == '¡' }, t.count { it == '!' }) }
        val own = Hellos.dates(listOf("Mi cumple es el 14 de marzo"), LocalDate.of(2026, 3, 14)); assertTrue((1..300).count { Hellos.pick(Moment(at(2026, 3, 14), memories = listOf("Mi cumple es el 14 de marzo")), emptyList(), dice) in own } > 100) }
    /** El saludo grande cambia siempre, y a veces nombra a la persona. */
    @Test fun titulos() { val dice = Random(3); for (h in 0..23) { val seen = ArrayList<String>(); repeat(200) { val t = Hellos.title(h, "Tomi", seen.takeLast(8), dice); assertFalse(t, t in seen.takeLast(8)); seen += t; assertTrue(t, t.length <= 24); assertEquals(t, t.count { it == '¿' }, t.count { it == '?' }); assertEquals(t, t.count { it == '¡' }, t.count { it == '!' }) }
            val named = seen.count { "%" in it }; assertTrue("$h: $named", named in 50..130); assertTrue(seen.toSet().size >= 18) }
        assertTrue((1..200).none { "%" in Hellos.title(10, "", emptyList(), dice) }) }
}
