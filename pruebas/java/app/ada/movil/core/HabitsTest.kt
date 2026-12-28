package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class HabitsTest {
    private var day = LocalDate.of(2026, 12, 23).toEpochDay() // miércoles
    private val b = Habits("") { day }
    private fun add(id: String, name: String, born: Long = day - 60, f: (Habit) -> Habit = { it }) = f(Habit(id, name, born = born)).also { b.put(it) }
    private fun doneOn(h: Habit, vararg ago: Int) = ago.forEach { b.check(h.id, day - it, 540, h.goal) }

    @Test fun unDiaSalteadoNoCortaLaRacha() {
        val h = add("a", "Leer"); doneOn(h, *(1..10).toList().toIntArray()); assertEquals("hoy todavía no cuenta en contra", 10, b.stats(h).streak)
        b.undo("a", day - 4); assertEquals(9, b.stats(h).streak)
        b.undo("a", day - 2); assertEquals("dos en la misma semana sí", 1, b.stats(h).streak); assertEquals(8 - 1, b.stats(h).longest)
        doneOn(h, 0); assertEquals(2, b.stats(h).streak); assertEquals(540, b.stats(h).late)
    }
    @Test fun soloCuentanLosDiasQueTocan() {
        val h = add("a", "Gym") { it.copy(days = setOf(1, 3, 5)) }; doneOn(h, 0, 2, 5, 7, 9); assertEquals(5, b.stats(h).streak)
        assertFalse(h.due(day - 1)); assertEquals(emptyList<Habit>(), b.due(day - 1)); assertEquals(listOf("Gym"), b.due().map { it.name })
    }
    @Test fun porSemana() {
        val h = add("a", "Moverme") { it.copy(week = 3) }; doneOn(h, 7, 8, 9, 0, 1); assertEquals(1, b.stats(h).streak); assertEquals(1, b.left(day - 0).size.let { if (b.done(h)) 1 else 0 })
        doneOn(h, 2); assertEquals(2, b.stats(h).streak); day += 1; assertEquals("completa la semana, ya no toca", 0, b.due().size); assertTrue(b.stats(h).weeks)
    }
    @Test fun variasVecesPorDia() {
        val h = add("a", "Tomar agua") { it.copy(goal = 6) }; repeat(2) { b.check("a", minute = 600) }; assertEquals(2, b.times("a")); assertFalse(b.done(h)); assertEquals(1, b.shade(h, day))
        b.check("a", minute = 700, times = 9); assertEquals(6, b.times("a")); assertTrue(b.done(h)); assertEquals(0, b.check("a", day + 1))
    }
    @Test fun idaYVuelta() {
        val h = add("a", "Leer") { it.copy(cue = "después de cenar", why = "dormir", at = 1290, days = setOf(1, 2), color = 3, icon = "libro") }; doneOn(h, 1, 3); b.feel(4, "salí con amigos", minute = 60)
        val c = Habits(b.json()) { day }; assertEquals(b.all, c.all); assertEquals(b.marks("a").map { it.day to it.at }, c.marks("a").map { it.day to it.at }); assertEquals("salí con amigos", c.feelings.single().note); assertEquals(b.json(), c.json())
    }
    @Test fun horaHabitualCruzaLaMedianoche() { val h = add("a", "Dormir"); b.check("a", day - 1, 1380); b.check("a", day - 2, 60); assertEquals(0, b.stats(h).late) }

    @Test fun seEntiendeSinIA() {
        add("a", "Tomar agua") { it.copy(goal = 6) }; add("l", "Leer 10 minutos"); add("g", "Ir al gimnasio"); add("m", "Meditar")
        fun q(t: String) = HabitTalk.parse(t, b)
        assertEquals("a", q("ya tomé agua")!!.habit!!.id); assertEquals("a", q("Marcá agua")!!.habit!!.id); assertEquals("l", q("ya leí")!!.habit!!.id); assertEquals("l", q("marcá leer")!!.habit!!.id)
        assertTrue(q("ayer medité")!!.let { it.habit!!.id == "m" && it.yesterday }); assertTrue(q("desmarcá meditar")!!.undo); assertNull(q("¿cómo voy con mis hábitos?")!!.habit); assertEquals("g", q("ya fui al gimnasio")!!.habit!!.id)
        assertEquals(2, q("anotá dos vasos de agua")!!.times)
        listOf("contame algo del agua", "ya sé lo que pasó con Boca", "¿cuánta agua tengo que tomar?", "hoy quiero leer un libro sobre el agua y la historia", "marcá el número de mamá", "ya", "¿ya medité hoy?", "no medité").forEach { assertNull(it, q(it)) }
    }
    @Test fun horas() { assertEquals(510, HabitTalk.minute("8:30")); assertEquals(-1, HabitTalk.minute("25:00")); assertEquals(-1, HabitTalk.minute("mañana")) }
    @Test fun proximoAviso() {
        val h = add("a", "Leer") { it.copy(at = 600) }; assertEquals(60, HabitTalk.next(b, day, 540)!!.first); doneOn(h, 0); assertEquals(1440 + 60, HabitTalk.next(b, day, 540)!!.first)
        assertEquals(1440, HabitTalk.next(b, day, 600)!!.first); b.remove("a"); assertNull(HabitTalk.next(b, day, 540))
    }
    @Test fun dibujos() { assertEquals("agua", HabitTalk.icon("Tomar agua")); assertEquals("mano", HabitTalk.icon("Sin comer azúcar")); assertEquals("libro", HabitTalk.icon("Leer 10 minutos")); assertEquals("estrella", HabitTalk.icon("Algo")); assertEquals("corazon", HabitTalk.icon("Llamar a mamá")); Habits.STARTERS.forEach { assertTrue(it.icon in Habits.ICONS) } }
    @Test fun nadaDeRetos() { val h = add("a", "Leer"); assertTrue(b.week()!!.contains("no pasa nada")); doneOn(h, 1, 2, 3); assertTrue(b.week()!!.startsWith("Hiciste 3 de 7")); assertTrue(b.brief().contains("falta hoy")); assertTrue(b.report().contains("Leer")) }
    @Test fun colores() { assertEquals("ada", Tint.of("cualquiera").id); assertEquals(0xFF7F7F7F.toInt(), Tint.mix(0xFF000000.toInt(), -1, 0.5f)); assertEquals(Tint.HABITS.size, Tint.HABIT_NAMES.size) }
}
