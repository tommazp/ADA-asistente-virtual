package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.*

/**
 * Un hábito. [days]: en qué días toca, 1 lunes … 7 domingo. [week]: si es más de 0, cuántas veces por semana, cualquier día.
 * [goal]: cuántas veces en el día para darlo por hecho. [cue]: después de qué lo hace, que es lo que más ayuda a que se vuelva automático.
 */
data class Habit(val id: String, val name: String, val icon: String = "estrella", val color: Int = 0, val goal: Int = 1, val days: Set<Int> = ALL, val week: Int = 0,
    val cue: String = "", val why: String = "", /** Minuto del día para avisarle, o -1. */ val at: Int = -1, /** Día en que empezó. */ val born: Long, val gone: Boolean = false,
    /** Es algo que quiere dejar: cada día sin hacerlo cuenta solo. */ val quit: Boolean = false, /** Minutos del temporizador, o 0. */ val mins: Int = 0, /** El hábito que le sigue. */ val then: String = "", /** Se marca solo con «pasos:8000» o «sueño:420», de Health Connect. */ val auto: String = "") {
    fun due(day: Long) = day >= born && (week > 0 || LocalDate.ofEpochDay(day).dayOfWeek.value in days)
    val rhythm get() = (if (week > 0) (if (week == 1) "1 vez por semana" else "$week veces por semana") else if (days == ALL) "Todos los días" else if (days == (1..5).toSet()) "De lunes a viernes" else if (days == setOf(6, 7)) "Fines de semana" else days.sorted().joinToString(", ") { DAYS[it - 1] }) + if (goal > 1) ", $goal por día" else ""
    companion object { val ALL = (1..7).toSet(); val DAYS = listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom") }
}

/** Lo que se ve de un hábito. [late]: a qué hora lo hace por lo general, en minutos, o -1. [progress]: de lo que tocaba en 30 días, cuánto hizo, de 0 a 100. */
class Stats(val streak: Int, val longest: Int, val total: Int, val late: Int, val progress: Int, /** La racha se cuenta en semanas. */ val weeks: Boolean)

/** Los hábitos y el ánimo, con todo lo anotado. No sabe nada de Android: se guarda como texto. */
class Habits(text: String = "", private val today: () -> Long = { LocalDate.now().toEpochDay() }) {
    class Mark(val day: Long, val times: Int, /** Minutos del día en que se anotó cada vez, si se sabe. */ val at: List<Int>)
    /** [level]: de 1, para atrás, a 5, muy bien. */
    class Mood(val day: Long, val minute: Int, val level: Int, val note: String)

    private val list = ArrayList<Habit>(); private val marks = HashMap<String, java.util.TreeMap<Long, Mark>>(); private val moods = ArrayList<Mood>()
    /** Días en pausa, por vacaciones o por estar enfermo: no cuentan ni a favor ni en contra. El último puede seguir abierto. */
    private val breaks = ArrayList<LongRange>(); private val words = HashMap<String, java.util.TreeMap<Long, String>>()

    init { if (text.isNotBlank()) read(JSONObject(text)) }

    @get:Synchronized val all: List<Habit> get() = list.filter { !it.gone }
    @get:Synchronized val feelings: List<Mood> get() = moods.toList()
    @Synchronized fun get(id: String) = list.firstOrNull { it.id == id && !it.gone }

    @Synchronized fun put(h: Habit) { val i = list.indexOfFirst { it.id == h.id }; if (i < 0) list += h else list[i] = h }
    /** Lo borra con todo lo anotado. */
    @Synchronized fun remove(id: String) { list.removeAll { it.id == id }; marks.remove(id); words.remove(id) }
    @Synchronized fun move(id: String, by: Int) { val i = list.indexOfFirst { it.id == id }; val j = i + by; if (i >= 0 && j in list.indices) java.util.Collections.swap(list, i, j) }

    // ---- Pausas y notas ----
    val away: Boolean @Synchronized get() = off(today())
    @Synchronized fun off(day: Long) = breaks.any { day in it }
    @Synchronized fun away(on: Boolean) { val t = today(); if (on == off(t)) return
        if (on) breaks += t..Long.MAX_VALUE else { val i = breaks.indexOfLast { t in it }; val b = breaks.removeAt(i); if (b.first < t) breaks.add(i, b.first..t - 1) } }
    @Synchronized fun word(id: String, day: Long = today()) = words[id]?.get(day).orEmpty()
    @Synchronized fun word(id: String, day: Long, text: String) { val m = words.getOrPut(id) { java.util.TreeMap() }; if (text.isBlank()) m.remove(day) else m[day] = text.trim().take(300) }
    @Synchronized fun words(id: String): List<Pair<Long, String>> = words[id]?.descendingMap()?.map { it.key to it.value }.orEmpty()

    @Synchronized fun times(id: String, day: Long = today()): Int { val h = get(id); return if (h?.quit == true) (if (day in h.born..today() && marks[id]?.containsKey(day) != true) h.goal else 0) else marks[id]?.get(day)?.times ?: 0 }
    fun done(h: Habit, day: Long = today()) = times(h.id, day) >= h.goal
    @Synchronized fun marks(id: String): List<Mark> = marks[id]?.values?.toList()?.reversed() ?: emptyList()

    /** Suma una vez; si ya estaba completo, no hace nada. Devuelve cuántas van. */
    @Synchronized fun check(id: String, day: Long = today(), minute: Int = -1, times: Int = 1): Int {
        val h = get(id) ?: return 0; if (day > today()) return 0
        if (h.quit) { marks[id]?.remove(day); return times(id, day) }
        val m = marks.getOrPut(id) { java.util.TreeMap() }; val old = m[day]; val n = min(h.goal, (old?.times ?: 0) + times)
        if (n == (old?.times ?: 0)) return n
        m[day] = Mark(day, n, old?.at.orEmpty() + if (minute >= 0) List(n - (old?.times ?: 0)) { minute } else emptyList())
        // Si anotó algo de antes de crearlo, empezó antes.
        if (day < h.born) put(h.copy(born = day))
        return n
    }
    /** Saca lo anotado ese día. */
    @Synchronized fun undo(id: String, day: Long = today()) { if (get(id)?.quit == true) marks.getOrPut(id) { java.util.TreeMap() }[day] = Mark(day, 1, emptyList()) else marks[id]?.remove(day) }

    @Synchronized fun feel(level: Int, note: String = "", day: Long = today(), minute: Int = 0) { moods += Mood(day, minute, level.coerceIn(1, 5), note.trim().take(200)); moods.sortWith(compareBy({ it.day }, { it.minute })); while (moods.size > 2000) moods.removeAt(0) }

    /** Los que tocan ese día. Los de tantas veces por semana dejan de tocar al completarla. */
    fun due(day: Long = today()): List<Habit> = if (off(day)) emptyList() else all.filter { it.due(day) && (it.week == 0 || done(it, day) || inWeek(it, day) < it.week) }
    fun left(day: Long = today()): List<Habit> = due(day).filter { !done(it, day) }
    private fun monday(day: Long) = day - (LocalDate.ofEpochDay(day).dayOfWeek.value - 1)
    fun inWeek(h: Habit, day: Long = today()): Int { val m = monday(day); return (m..m + 6).count { done(h, it) } }

    /**
     * La racha. Hoy no cuenta en contra hasta que termina, y un día salteado cada siete no la corta:
     * fallar una vez no deshace un hábito, abandonar por haber fallado sí.
     */
    fun stats(h: Habit): Stats {
        val now = today(); val l = if (h.quit) emptyList() else marks(h.id); val total = if (h.quit) (h.born..now).count { done(h, it) } else l.sumOf { it.times }
        val first = min(h.born, l.lastOrNull()?.day ?: h.born)
        var streak = 0; var longest = 0
        if (h.week > 0) {
            var w = monday(first); var run = 0; val here = monday(now)
            while (w <= here) { val ok = inWeek(h, w) >= h.week; if (ok) run++ else if (w != here && (w..w + 6).count { off(it) } < 3) run = 0; longest = max(longest, run); w += 7 }
            streak = run
        } else {
            var run = 0; var pardon = -100; var i = 0
            for (d in first..now) { if ((!h.due(d) || off(d)) && !done(h, d)) continue; i++
                if (done(h, d)) run++ else if (d == now) {} else if (run > 0 && i - pardon >= 7) pardon = i else run = 0
                longest = max(longest, run) }
            streak = run
        }
        val from = max(first, now - 29)
        val progress = if (h.week > 0) { val weeks = max(1.0, ceil((now - from + 1) / 7.0)); (100 * (from..now).count { done(h, it) } / (weeks * h.week)).roundToInt().coerceAtMost(100) }
            else { val want = (from..now).filter { h.due(it) && !off(it) && (it != now || done(h, it)) }; if (want.isEmpty()) 0 else 100 * want.count { done(h, it) } / want.size }
        // Promedio de horas en el círculo del reloj: las 23 y la 1 dan medianoche, no el mediodía.
        val at = l.take(60).flatMap { it.at }; val late = if (at.isEmpty()) -1 else { val x = at.sumOf { cos(it * PI / 720) }; val y = at.sumOf { sin(it * PI / 720) }; if (hypot(x, y) < 1e-6 * at.size) at.average().toInt() else ((atan2(y, x) * 720 / PI + 1440) % 1440).roundToInt() % 1440 }
        return Stats(streak, longest, total, late, progress, h.week > 0)
    }

    /** Qué tan encendido va el cuadradito de ese día: 0 nada, 1 a medias, 2 a 4 según cuántos días seguidos lleva. */
    fun shade(h: Habit, day: Long): Int { val n = times(h.id, day); if (n == 0) return 0; if (n < h.goal) return 1
        var run = 1; while (run < 4 && done(h, day - run)) run++; return if (run >= 4) 4 else if (run >= 2) 3 else 2 }

    /** Una línea por hábito para que ADA sepa cómo viene, sin tener que preguntarlo. */
    fun brief(): String = due().joinToString("\n") { h -> val s = stats(h)
        "- ${h.name}: " + (if (done(h)) "hecho hoy" else if (h.goal > 1) "${times(h.id)} de ${h.goal} hoy" else "falta hoy") + (if (h.week > 0) ", ${inWeek(h)} de ${h.week} esta semana" else "") + (if (s.streak > 1) ", racha de ${span(s)}" else "") + (if (h.cue.isNotBlank()) ", ${h.cue}" else "") }

    fun report(): String = if (all.isEmpty()) "Todavía no tiene hábitos anotados." else all.joinToString("\n") { h -> val s = stats(h)
        "${h.name} (${h.rhythm}): " + (if (!h.due(today())) "hoy no toca" else if (done(h)) "hoy hecho" else "hoy ${times(h.id)} de ${h.goal}") + ". Racha ${span(s)}, la más larga ${s.longest}, ${s.total} veces en total, ${s.progress} % de lo que tocaba en los últimos 30 días" + (if (s.late >= 0) ", suele ser a las ${clock(s.late)}" else "") + (if (h.at >= 0) ", aviso a las ${clock(h.at)}" else "") + (if (h.cue.isNotBlank()) ". ${h.cue}" else "") + (if (h.why.isNotBlank()) ". Lo hace por: ${h.why}" else "") + "." } +
        feelings.takeLast(7).let { l -> if (l.isEmpty()) "" else "\nÁnimo, lo último anotado: " + l.joinToString("; ") { m -> day(m.day) + " " + MOODS[m.level - 1].lowercase() + (if (m.note.isNotEmpty()) " (${m.note})" else "") } }

    /** La semana que termina hoy, para el resumen. Null si no hay de qué hablar. */
    fun week(): String? { val now = today(); val l = all.filter { it.born <= now - 2 }; if (l.isEmpty()) return null
        val rows = l.map { h -> val from = max(h.born, now - 6); val want = if (h.week > 0) h.week else (from..now).count { h.due(it) }; Triple(h, (from..now).count { done(h, it) }, max(1, want)) }
        if (rows.all { it.second == 0 }) return "Esta semana no salió, y no pasa nada. Elegí uno solo, el más fácil, y arrancamos de nuevo con ese."
        val best = rows.maxByOrNull { it.second.toDouble() / it.third }!!; val low = rows.minByOrNull { it.second.toDouble() / it.third }!!
        val sum = rows.sumOf { min(it.second, it.third) }; val all = rows.sumOf { it.third }
        return "Hiciste $sum de $all. Lo que mejor salió: ${best.first.name}, ${best.second} de ${best.third}." + if (low.first.id != best.first.id && low.second * 2 < low.third) " ${low.first.name} costó más: capaz conviene hacerlo más corto o cambiarle el momento." else "" }

    /** Un hábito que ya sale solo se avisa cada tres días. */
    fun settled(h: Habit): Boolean { val s = stats(h); return !s.weeks && s.streak >= 30 && s.progress >= 90 }

    /** Si los días que lo hace anota otro ánimo que los que no. Solo con datos de sobra: menos sería inventar. */
    fun insight(): String? {
        val now = today(); val mood = feelings.filter { it.day > now - 90 }.groupBy { it.day }.mapValues { m -> m.value.map { it.level }.average() }
        return all.filter { !it.quit }.mapNotNull { h -> val (yes, no) = mood.entries.filter { it.key >= h.born && !off(it.key) }.partition { done(h, it.key) }; if (yes.size < 7 || no.size < 7) null else Triple(h, yes.map { it.value }.average() - no.map { it.value }.average(), yes.size + no.size) }
            .filter { abs(it.second) >= 0.6 }.maxByOrNull { abs(it.second) }?.let { (h, d, n) -> "En los últimos $n días con ánimo anotado, los que hiciste ${h.name.replaceFirstChar { it.lowercase() }} anotaste ${if (d > 0) "mejor" else "peor"} ánimo. No quiere decir que uno cause lo otro." }
    }

    /** El mes entero, para el resumen: hábito, días hechos y días que tocaban. */
    fun month(first: LocalDate): List<Triple<Habit, Int, Int>> { val a = first.toEpochDay(); val b = min(first.plusMonths(1).toEpochDay() - 1, today())
        return all.filter { it.born <= b }.map { h -> Triple(h, (a..b).count { done(h, it) }, if (h.week > 0) ((b - max(a, h.born) + 1) * h.week / 7.0).roundToInt().coerceAtLeast(1) else (a..b).count { h.due(it) && !off(it) }) } }

    /** Busca por nombre, como se diga. */
    fun find(said: String): Habit? { val w = HabitTalk.key(said); if (w.isEmpty()) return null
        return all.firstOrNull { HabitTalk.key(it.name) == w } ?: all.map { it to HabitTalk.score(HabitTalk.key(it.name), w) }.filter { it.second >= 0.6 }.maxByOrNull { it.second }?.first }

    @Synchronized fun json(): String = JSONObject().put("v", 1)
        .put("habits", JSONArray(list.map { h -> JSONObject().put("id", h.id).put("name", h.name).put("icon", h.icon).put("color", h.color).put("goal", h.goal).put("days", JSONArray(h.days.sorted())).put("week", h.week).put("cue", h.cue).put("why", h.why).put("at", h.at).put("born", h.born).put("gone", h.gone).put("quit", h.quit).put("mins", h.mins).put("then", h.then).put("auto", h.auto)
            .put("words", JSONArray(words[h.id].orEmpty().map { JSONArray(listOf(it.key, it.value)) }))
            .put("marks", JSONArray(marks[h.id].orEmpty().values.map { JSONArray(listOf(it.day, it.times) + it.at) })) }))
        .put("breaks", JSONArray(breaks.map { JSONArray(listOf(it.first, it.last)) }))
        .put("moods", JSONArray(moods.map { JSONArray(listOf(it.day, it.minute, it.level, it.note)) })).toString()

    private fun read(o: JSONObject) {
        o.optJSONArray("habits")?.objects()?.forEach { h -> val id = h.getString("id")
            list += Habit(id, h.getString("name"), h.optString("icon", "estrella"), h.optInt("color"), h.optInt("goal", 1).coerceAtLeast(1), h.optJSONArray("days")?.let { a -> List(a.length()) { a.getInt(it) }.filter { it in 1..7 }.toSet() }?.ifEmpty { null } ?: Habit.ALL, h.optInt("week"), h.optString("cue"), h.optString("why"), h.optInt("at", -1), h.getLong("born"), h.optBoolean("gone"), h.optBoolean("quit"), h.optInt("mins"), h.optString("then"), h.optString("auto"))
            h.optJSONArray("words")?.let { a -> val m = java.util.TreeMap<Long, String>(); for (i in 0 until a.length()) a.getJSONArray(i).let { m[it.getLong(0)] = it.getString(1) }; words[id] = m }
            h.optJSONArray("marks")?.let { a -> val t = java.util.TreeMap<Long, Mark>(); for (i in 0 until a.length()) { val m = a.getJSONArray(i); t[m.getLong(0)] = Mark(m.getLong(0), m.getInt(1), List(m.length() - 2) { m.getInt(it + 2) }) }; marks[id] = t } }
        o.optJSONArray("breaks")?.let { a -> for (i in 0 until a.length()) a.getJSONArray(i).let { breaks += it.getLong(0)..it.getLong(1) } }
        o.optJSONArray("moods")?.let { a -> for (i in 0 until a.length()) { val m = a.getJSONArray(i); moods += Mood(m.getLong(0), m.getInt(1), m.getInt(2).coerceIn(1, 5), m.optString(3)) } }
    }

    private fun day(d: Long) = when (today() - d) { 0L -> "hoy"; 1L -> "ayer"; else -> LocalDate.ofEpochDay(d).let { "el ${it.dayOfMonth}/${it.monthValue}" } }

    companion object {
        val MOODS = listOf("Para atrás", "Medio bajón", "Normal", "Bien", "Muy bien")
        /** Rachas que vale la pena festejar. */
        private val HITS = setOf(3, 7, 14, 21, 30, 50, 66, 100, 150, 200, 365)
        fun clock(m: Int) = "%d:%02d".format(m / 60, m % 60)
        fun span(s: Stats) = if (s.weeks) (if (s.streak == 1) "1 semana" else "${s.streak} semanas") else if (s.streak == 1) "1 día" else "${s.streak} días"
        /** Qué decir cuando lo completa. */
        fun cheer(h: Habit, s: Stats): String = when {
            s.total <= h.goal -> "Primera vez de ${h.name}. Arrancaste."
            s.weeks -> "Anotado: ${h.name}."
            s.streak == 7 -> "Una semana entera con ${h.name}."
            s.streak == 66 -> "66 días de ${h.name}. Ya es parte de vos."
            s.streak in HITS -> "${s.streak} días seguidos con ${h.name}. Qué bien."
            s.streak > 1 -> "Anotado: ${h.name}. Van ${s.streak} días."
            else -> "Anotado: ${h.name}."
        }
        fun big(s: Stats) = !s.weeks && s.streak in HITS

        /** Ideas para empezar, con nombre, dibujo, color, veces y el momento que lo dispara. */
        val STARTERS = listOf(
            Habit("", "Tomar agua", "agua", 2, 6, cue = "con cada comida y al levantarme", born = 0), Habit("", "Leer 10 minutos", "libro", 6, cue = "antes de apagar la luz", born = 0),
            Habit("", "Moverme", "pesa", 7, week = 3, cue = "cuando vuelvo a casa", born = 0), Habit("", "Dormir a horario", "luna", 1, cue = "cuando dejo el celular cargando", born = 0),
            Habit("", "Meditar", "flor", 0, cue = "después del desayuno", born = 0), Habit("", "Sin redes a la noche", "mano", 3, cue = "después de cenar", born = 0),
            Habit("", "Ordenar 5 minutos", "casa", 4, cue = "después de comer", born = 0), Habit("", "Escribir cómo estuvo el día", "lapiz", 5, cue = "cuando me acuesto", born = 0))
        val ICONS = listOf("estrella", "agua", "libro", "pesa", "luna", "flor", "mano", "casa", "lapiz", "corazon", "comida", "correr", "musica", "plata", "pata", "sol", "cerebro", "codigo")
    }
}

/** Lo que se dice de los hábitos y se entiende sin ninguna IA, para que conteste al instante. */
object HabitTalk {
    class Ask(/** El hábito, o null si pregunta por todos. */ val habit: Habit?, val undo: Boolean = false, val yesterday: Boolean = false, val times: Int = 1)

    private val SMALL = setOf("a", "al", "de", "del", "el", "la", "los", "las", "un", "una", "mi", "mis", "me", "lo", "y", "en", "con", "por", "para", "que", "hoy", "ayer", "ya", "minutos", "minuto", "horas", "hora", "habito", "como", "hecho", "hecha", "listo", "lista", "vez", "veces", "vaso", "vasos", "ir", "fui", "hacer", "hice", "dos", "tres", "cuatro", "cinco")
    /** Las palabras que importan, recortadas para que «tomé» y «tomar» sean lo mismo. */
    fun key(s: String): List<String> = Wake.words(s).filter { it !in SMALL && it.toIntOrNull() == null }.map { stem(it) }
    private fun stem(w: String): String { val i = w.removeSuffix("me").removeSuffix("lo"); return IRREGULAR[w] ?: (if (i.length > 3) i else w).let { if (it.length > 4) it.dropLast(if (it.endsWith("ando") || it.endsWith("iendo")) 4 else if (it.endsWith("ar") || it.endsWith("er") || it.endsWith("ir")) 2 else 1) else it }.take(5) }
    private val IRREGULAR = mapOf("lei" to "le", "leer" to "le", "leido" to "le", "dormi" to "dorm", "dormir" to "dorm", "corri" to "corr", "correr" to "corr", "movi" to "mov", "moverme" to "mov", "tome" to "tom", "tomar" to "tom", "tomado" to "tom")
    /** Cuánto del nombre [name] está en lo dicho. */
    internal fun score(name: List<String>, said: List<String>): Double = if (name.isEmpty()) 0.0 else name.count { n -> said.any { it == n || n.length > 3 && it.length > 3 && (it.startsWith(n) || n.startsWith(it)) } }.toDouble() / name.size

    private val MARK = Regex("^(?:marca|marcame|marcar|anota|anotame|anotar|registra|registrame|sumame|suma|tilda|tildame|completa)\\b")
    private val DID = Regex("^(?:ya|listo|recien|acabo de|termine de|hoy|ayer)\\b")
    private val UNDO = Regex("^(?:desmarca|desmarcame|borra la marca|saca la marca|no hice|al final no hice)\\b")
    private val HOW = Regex("(?:como (?:voy|vengo|ando) (?:hoy )?con (?:mis|los) habitos|que habitos (?:me (?:faltan|quedan)|tengo|hay)|mis habitos de hoy|como van mis habitos|que me falta de los habitos)")

    fun parse(text: String, all: Habits): Ask? {
        val p = Wake.words(text).joinToString(" "); if (p.length > 90 || "?" in text && !HOW.containsMatchIn(p)) return null
        if (HOW.containsMatchIn(p)) return Ask(null)
        val undo = UNDO.find(p); val m = undo ?: MARK.find(p) ?: DID.find(p) ?: return null
        val rest = p.substring(m.range.last + 1); val said = key(rest); if (said.isEmpty()) return null
        // Tiene que nombrarlo entero o casi, y no decir mucho más: «ya leí tu mensaje» no es un hábito.
        val hit = all.all.map { h -> val k = key(h.name); h to score(k, said) }.filter { it.second >= 0.99 || it.second >= 0.5 && MARK.containsMatchIn(p) }.maxByOrNull { it.second } ?: return null
        if (!MARK.containsMatchIn(p) && undo == null && said.size > key(hit.first.name).size + 1) return null
        val n = NUMBER.find(rest)?.value?.let { it.toIntOrNull() ?: WORDS[it] } ?: 1
        return Ask(hit.first, undo != null, "ayer" in p.split(' '), if (hit.first.goal > 1) n.coerceIn(1, hit.first.goal) else 1)
    }
    private val WORDS = mapOf("dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5); private val NUMBER = Regex("\\b(?:\\d{1,2}|dos|tres|cuatro|cinco)\\b")

    private val DRAWN = listOf("agua" to "agua|hidrat|mate|te ", "libro" to "leer|lectura|libro|estudi|pagina", "correr" to "correr|caminar|trotar|pasos|bici|andar", "pesa" to "gym|gimnasio|entren|ejercicio|mover|pesas|flexion|abdominal|estirar|yoga", "luna" to "dormir|sueno|acostar|siesta", "flor" to "medit|respir|calma|rezar|orar",
        "casa" to "orden|limpi|cama|platos|cocina|lavar", "lapiz" to "escrib|diario|dibuj|nota", "comida" to "comer|fruta|verdura|desayun|cenar|almorz|azucar|dieta", "musica" to "musica|guitarra|piano|cantar|tocar", "plata" to "ahorr|plata|gasto|dinero", "pata" to "perro|gato|pasear", "sol" to "levantar|madrug|despert|sol",
        "codigo" to "program|codigo|ingles|curso", "corazon" to "llamar|familia|abraz|agradec|amig", "mano" to "sin |dejar|no |fumar|redes|celular|pantalla", "cerebro" to "aprend|pensar|memoria|concentr|foco")
    /** El dibujo que mejor le queda a un nombre. «Sin» o «dejar» mandan: «Sin comer azúcar» no es comer. */
    fun icon(name: String): String { val p = Wake.words(name).joinToString(" ") + " "; if (Regex("^(sin|dejar|no) ").containsMatchIn(p)) return "mano"; return DRAWN.firstOrNull { (_, w) -> Regex("\\b(?:$w)").containsMatchIn(p) }?.first ?: "estrella" }

    /** «Lunes a viernes a las 8:30» no hace falta: la hora sola, como 8:30, 21 o 21.15. */
    fun minute(s: String): Int { val m = Regex("^\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*$").find(s) ?: return -1; val h = m.groupValues[1].toInt(); val n = m.groupValues[2].ifEmpty { "0" }.toInt(); return if (h in 0..23 && n in 0..59) h * 60 + n else -1 }

    /** El próximo aviso: cuándo, contando los minutos desde ahora, y de qué hábitos. Null si no hay ninguno. */
    fun next(all: Habits, today: Long, minute: Int): Pair<Int, List<Habit>>? {
        for (d in 0..7) { val l = all.all.filter { it.at >= 0 && it.due(today + d) && (d > 0 || it.at > minute && !all.done(it, today)) }
            if (l.isNotEmpty()) { val at = l.minOf { it.at }; return d * 1440 + at - minute to l.filter { it.at == at } } }
        return null
    }
}
