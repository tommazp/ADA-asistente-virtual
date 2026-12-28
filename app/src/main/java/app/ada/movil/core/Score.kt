package app.ada.movil.core

import java.time.LocalDate

/** Las cuentas de los gráficos: cuánto se hizo cada día, la semana y el ánimo. */
object Score {
    /** De lo que tocaba ese día, qué parte se hizo, de 0 a 1; menos de 0 si no tocaba nada. */
    fun share(b: Habits, day: Long): Float { val l = b.due(day); return if (l.isEmpty()) -1f else l.count { b.done(it, day) } / l.size.toFloat() }
    /** Los últimos [n] días, el más viejo primero. */
    fun days(b: Habits, today: Long, n: Int) = List(n) { share(b, today - (n - 1 - it)) }
    fun monday(day: Long) = day - Math.floorMod(day + 3, 7L)
    /** De lunes a domingo; lo que todavía no llegó va en menos de 0. */
    fun week(b: Habits, today: Long) = monday(today).let { m -> List(7) { if (m + it > today) -1f else share(b, m + it) } }
    /** Lo hecho en la semana, de 0 a 100, o -1 si no tocó nada. Hoy cuenta solo por lo que ya se hizo: el día no terminó. */
    fun percent(b: Habits, today: Long): Int { var want = 0; var made = 0
        for (d in monday(today)..today) { val l = b.due(d); val n = l.count { b.done(it, d) }; made += n; want += if (d == today) n else l.size }
        return if (want == 0) (if (b.due(today).isEmpty()) -1 else 0) else Math.round(100f * made / want) }
    /** El ánimo de cada día, promediado, o null si no anotó. */
    fun moods(b: Habits, today: Long, n: Int): List<Float?> { val by = b.feelings.filter { it.day > today - n }.groupBy { it.day }; return List(n) { i -> by[today - (n - 1 - i)]?.map { it.level }?.average()?.toFloat() } }
    /** La racha más larga que está viva, o null. */
    fun best(b: Habits): Pair<Habit, Stats>? = b.all.map { it to b.stats(it) }.filter { it.second.streak > 1 && !it.second.weeks }.maxByOrNull { it.second.streak }
    /** Cuántos hábitos se completaron entre esos días, contando cada día por separado. */
    fun made(b: Habits, a: Long, z: Long) = if (z < a) 0 else b.all.sumOf { h -> b.marks(h.id).count { it.day in a..z && b.done(h, it.day) } }
    /** Los días en que se hizo todo lo que tocaba. */
    fun full(b: Habits, a: Long, z: Long) = (a..z).count { share(b, it) >= 1f }
    /** Los días seguidos más largos con algo hecho, entre esos días. */
    fun run(b: Habits, a: Long, z: Long): Int { val on = b.all.flatMap { h -> b.marks(h.id).filter { b.done(h, it.day) }.map { it.day } }.toHashSet(); var best = 0; var n = 0; for (d in a..z) { n = if (d in on) n + 1 else 0; if (n > best) best = n }; return best }
    /** Desde y hasta: 0 la semana, 1 el mes que está [back] meses atrás, 2 el año. Nunca pasa de hoy. */
    fun range(kind: Int, today: Long, back: Int = 0): Pair<Long, Long> { val t = LocalDate.ofEpochDay(today); return when (kind) { 0 -> monday(today) to today; 1 -> t.withDayOfMonth(1).minusMonths(back.toLong()).let { it.toEpochDay() to minOf(today, it.plusMonths(1).toEpochDay() - 1) }; else -> t.withDayOfYear(1).toEpochDay() to today } }
    /** El tramo anterior, con la misma cantidad de días para comparar parejo. */
    fun before(kind: Int, a: Long, z: Long): Pair<Long, Long> { val f = LocalDate.ofEpochDay(a); val from = when (kind) { 0 -> f.minusDays(7); 1 -> f.minusMonths(1); else -> f.minusYears(1) }.toEpochDay(); return from to minOf(a - 1, from + z - a) }
    /** Cuánto cambió, en porciento, o null si antes no había nada. */
    fun change(now: Int, was: Int): Int? = if (was == 0) null else Math.round(100f * (now - was) / was)
    /** Lo cumplido a lo largo del tramo, en no más de [n] puntos. */
    fun trend(b: Habits, a: Long, z: Long, n: Int = 16): List<Float?> { val step = maxOf(1L, (z - a + n) / n); return (a..z step step).map { s -> (s..minOf(z, s + step - 1)).map { share(b, it) }.filter { it >= 0 }.let { if (it.isEmpty()) null else it.average().toFloat() } } }
    /** Cuántos días pasaron del año y cuántos tiene. */
    fun year(day: Long) = LocalDate.ofEpochDay(day).let { it.dayOfYear to it.lengthOfYear() }
    fun month(day: Long) = LocalDate.ofEpochDay(day).let { it.dayOfMonth to it.lengthOfMonth() }
}

/** Números y signos de puntitos, de 5 por 7. */
object Digits {
    private val shapes = mapOf(
        '0' to ".###.#...##...##...##...##...#.###.", '1' to "..#...##....#....#....#....#...###.", '2' to ".###.#...#....#...#...#...#...#####", '3' to "#####...#...#.....#.....##...#.###.", '4' to "...#...##..#.#.#..#.#####...#....#.",
        '5' to "######....####.....#....##...#.###.", '6' to "..##..#...#....####.#...##...#.###.", '7' to "#####....#...#...#...#....#....#...", '8' to ".###.#...##...#.###.#...##...#.###.", '9' to ".###.#...##...#.####....#...#..##..",
        '%' to "##...##..#...#...#...#...#..##...##", '-' to "...............#####...............", ' ' to ".".repeat(35))
    /** Cuántas columnas ocupa. */
    fun wide(t: String) = t.sumOf { cols(it) + 1 } - 1
    private fun cols(c: Char) = if (c in shapes) 5 else if (c == '°') 2 else 1
    /** Avisa cada puntito encendido, por columna y fila. */
    fun each(t: String, dot: (Int, Int) -> Unit) { var x = 0
        for (c in t) { val n = cols(c); val s = shapes[c] ?: when (c) { ':' -> "..#.#.."; '°' -> "####.........."; else -> "......#" }
            for (i in s.indices) if (s[i] == '#') dot(x + i % n, i / n); x += n + 1 } }
}
