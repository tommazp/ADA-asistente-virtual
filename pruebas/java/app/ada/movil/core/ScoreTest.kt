package app.ada.movil.core

import app.ada.movil.core.llm.Weather
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ScoreTest {
    private val now = LocalDate.of(2026, 1, 28).toEpochDay() // miércoles
    private fun two() = Habits { now }.apply { for (i in 0..1) put(Habit("h$i", "H$i", born = now - 40)) }

    @Test fun laSemana() {
        val b = two(); assertEquals(0, Score.percent(b, now)); b.check("h0", now - 2, 500); b.check("h1", now - 2, 500); b.check("h0", now - 1, 500)
        assertEquals(listOf(1f, .5f, 0f, -1f, -1f, -1f, -1f), Score.week(b, now)); assertEquals("hoy sin hacer no resta", 75, Score.percent(b, now)); b.check("h0", now, 500); assertEquals(80, Score.percent(b, now))
        assertEquals(-1, Score.percent(Habits { now }, now)); assertEquals(7, Score.days(b, now, 7).size); assertEquals(.5f, Score.days(b, now, 7).last(), 0f)
        assertEquals("un lunes", now - 2, Score.monday(now - 2)); assertEquals("un domingo", now - 2, Score.monday(now + 4))
    }
    @Test fun animoRachaYCalendario() {
        val b = two(); b.feel(5, day = now, minute = 1); b.feel(2, day = now, minute = 2); b.feel(4, day = now - 2); assertEquals(listOf(4f, null, 3.5f), Score.moods(b, now, 3)); assertNull(Score.best(b))
        for (d in 0..3) b.check("h1", now - d, 500); assertEquals("h1", Score.best(b)!!.first.id); assertEquals(28 to 365, Score.year(now)); assertEquals(28 to 31, Score.month(now)); assertEquals(366, Score.year(LocalDate.of(2028, 12, 31).toEpochDay()).first)
    }
    @Test fun puntitos() {
        for (t in listOf("0123456789", "76%", "21°", "-4°", "12:30", "3.5")) { val l = ArrayList<Pair<Int, Int>>(); Digits.each(t) { x, y -> l += x to y }; assertTrue(t, l.isNotEmpty() && l.all { it.first in 0 until Digits.wide(t) && it.second in 0..6 }); assertEquals("sin repetidos", l.size, l.toSet().size) }
        assertEquals(17, Digits.wide("76%")); assertEquals(5, Digits.wide("8"))
    }
    @Test fun elPronosticoGuardado() {
        val j = """{"current":{"temperature_2m":21.6},"daily":{"time":["2026-01-28","2026-01-29"],"temperature_2m_max":[27,19],"temperature_2m_min":[14,11],"weather_code":[2,61],"sunrise":["2026-01-28T05:40","x"],"sunset":["2026-01-28T20:10","x"]},"hourly":{"temperature_2m":[${(0 until 48).joinToString(",")}],"weather_code":[${(0 until 48).joinToString(",") { "0" }}]}}"""
        val at = 1_000_000_000L; val t = "Rosario|1|2\n$at\n$j"; val s = Weather.read(t, "Rosario|1|2", at + 60_000, "2026-01-28", 22)!!
        assertEquals(22, s.days[0].now); assertEquals(340 to 1210, s.rise to s.set); assertEquals(listOf(22, 23, 0, 1), s.hours.take(4).map { it.hour }); assertEquals(24, s.hours.size); assertEquals(22, s.hours[0].temp)
        assertNull("de otra ciudad", Weather.read(t, "Salta|1|2", at, "2026-01-28", 22)); assertNull("viejo", Weather.read(t, "Rosario|1|2", at + 7 * 3_600_000, "2026-01-28", 22)); assertNull("de ayer", Weather.read(t, "Rosario|1|2", at, "2026-01-29", 0)); assertNull("roto", Weather.read("nada", "Rosario|1|2", at, "2026-01-28", 0))
    }
    /** Los tramos de «Tus números»: comparan la misma cantidad de días y no pasan de hoy. */
    @Test fun tramos() {
        val t = java.time.LocalDate.of(2026, 3, 31).toEpochDay(); fun d(m: Int, x: Int) = java.time.LocalDate.of(2026, m, x).toEpochDay()
        assertEquals(d(3, 1) to t, Score.range(1, t)); assertEquals(d(2, 1) to d(2, 28), Score.range(1, t, 1)); assertEquals(d(3, 30) to t, Score.range(0, t)); assertEquals(d(1, 1) to t, Score.range(2, t))
        assertEquals("febrero es más corto", d(2, 1) to d(2, 28), Score.before(1, d(3, 1), t)); assertEquals(d(3, 23) to d(3, 24), Score.before(0, d(3, 30), t))
        assertNull(Score.change(4, 0)); assertEquals(50, Score.change(6, 4)); assertEquals(-100, Score.change(0, 4))
        val h = Habits("") { t }; h.put(Habit("a", "Leer", "libro", born = t - 9)); h.put(Habit("b", "Agua", "agua", goal = 2, born = t - 9)); for (i in listOf(0L, 1, 2, 5)) h.check("a", t - i, 500); h.check("b", t, 500); h.check("b", t, 501); h.check("b", t - 1, 500)
        assertEquals(5, Score.made(h, t - 9, t)); assertEquals(1, Score.full(h, t - 9, t)); assertEquals(3, Score.run(h, t - 9, t)); assertEquals(0, Score.made(h, t, t - 1)); assertTrue(Score.trend(h, t - 9, t).size <= 16); assertTrue(Score.trend(h, t - 364, t).size <= 16)
    }
}
