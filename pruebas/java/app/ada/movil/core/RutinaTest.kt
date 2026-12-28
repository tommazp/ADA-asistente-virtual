package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class RutinaTest {
    private fun ask(t: String) = DeskTalk.parse(t, LocalDateTime.of(2026, 6, 24, 10, 0))
    @Test fun rutinaDichaDeUna() {
        (ask("Todos los días a las 8 contame el clima y mi agenda") as Ask.Routine).let { assertEquals(480, it.time.minute); assertEquals(Habit.ALL, it.time.days); assertEquals(listOf("El clima", "Mi agenda"), it.steps) }
        (ask("De lunes a viernes a las 7 y media poné música tranquila") as Ask.Routine).let { assertEquals(450, it.time.minute); assertEquals(setOf(1, 2, 3, 4, 5), it.time.days); assertEquals(listOf("Poné música tranquila"), it.steps) }
        assertTrue(ask("Todos los días a las 8 recordame tomar la pastilla") is Ask.Remind); assertTrue(ask("el clima") is Ask.Weather); assertTrue(ask("mi agenda") is Ask.Agenda)
        for (s in listOf("Todos los días me pasa lo mismo", "Los lunes trabajo a las 8", "Todos los días contame algo")) assertFalse(s, ask(s) is Ask.Routine)
    }
}
