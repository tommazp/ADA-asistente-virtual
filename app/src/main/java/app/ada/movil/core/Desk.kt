package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Un recordatorio, o una rutina si tiene [steps]: frases que se cumplen como si las dijera la persona. [minute] -1: solo a pedido. [date]: el día, si es una sola vez. */
data class Plan(val id: String, val name: String, val minute: Int, val days: Set<Int> = emptySet(), val date: Long = -1, val steps: List<String> = emptyList(), val on: Boolean = true, /** Pospuesto hasta este momento, o 0. */ val later: Long = 0) {
    val routine get() = steps.isNotEmpty()
    private fun moment(day: Long, z: ZoneId) = LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(z).toInstant().toEpochMilli()
    /** La próxima vez después de [after], o null si no hay más. */
    fun next(after: Long, z: ZoneId = ZoneId.systemDefault()): Long? {
        if (!on) return null
        val snoozed = later.takeIf { it > after }; if (minute < 0) return snoozed
        val own = if (days.isEmpty()) (if (date >= 0) moment(date, z).takeIf { it > after } else null) else {
            val d = java.time.Instant.ofEpochMilli(after).atZone(z).toLocalDate().toEpochDay()
            (d..d + 7).firstOrNull { LocalDate.ofEpochDay(it).dayOfWeek.value in days && moment(it, z) > after }?.let { moment(it, z) } }
        return listOfNotNull(snoozed, own).minOrNull()
    }
    fun rhythm(today: Long = LocalDate.now().toEpochDay()): String = if (minute < 0) "Cuando me lo pidas" else When.days(days, date, today) + ", ${Habits.clock(minute)}"
}
data class Item(val text: String, val done: Boolean = false)
/** [kind]: vacío una nota, «diario» o «auto». */
data class Note(val id: String, val at: Long, val text: String, val kind: String = "")
data class Goal(val id: String, val name: String, val steps: List<Item>, val until: Long = -1)
class Did(val at: Long, val what: String)
/** Un mensaje para Duet que no salió. [reply]: a qué aviso contesta. */
data class Draft(val id: String, val text: String, val reply: String? = null, val at: Long = 0)

/** Recordatorios, rutinas, listas, notas y metas. No sabe nada de Android: se guarda como texto. */
class Desk(text: String = "", private val clock: () -> Long = System::currentTimeMillis) {
    private val plans = ArrayList<Plan>(); private val lists = LinkedHashMap<String, MutableList<Item>>(); private val notes = ArrayList<Note>(); private val goals = ArrayList<Goal>(); private val did = ArrayList<Did>(); private val drafts = ArrayList<Draft>()
    init { if (text.isNotBlank()) read(JSONObject(text)) }
    private fun id() = java.util.UUID.randomUUID().toString()

    @get:Synchronized val allPlans: List<Plan> get() = plans.toList()
    @get:Synchronized val allLists: Map<String, List<Item>> get() = lists.mapValues { it.value.toList() }
    @get:Synchronized val allNotes: List<Note> get() = notes.sortedByDescending { it.at }
    @get:Synchronized val allGoals: List<Goal> get() = goals.toList()
    @get:Synchronized val log: List<Did> get() = did.toList()
    @get:Synchronized val allDrafts: List<Draft> get() = drafts.toList()

    @Synchronized fun put(p: Plan): Plan { val n = if (p.id.isEmpty()) p.copy(id = id()) else p; val i = plans.indexOfFirst { it.id == n.id }; if (i < 0) { require(plans.size < 200) { "Ya hay 200 recordatorios." }; plans += n } else plans[i] = n; return n }
    @Synchronized fun plan(id: String) = plans.firstOrNull { it.id == id }
    @Synchronized fun removePlan(id: String) { plans.removeAll { it.id == id } }
    /** Los que sonaron entre [from] y [to]; los de una sola vez que ya sonaron se van. */
    @Synchronized fun due(from: Long, to: Long): List<Plan> { val l = plans.filter { p -> p.next(from)?.let { it <= to } == true }
        l.forEach { p -> val i = plans.indexOf(p); val n = p.copy(later = 0); if (!p.routine && p.days.isEmpty() && n.next(to) == null) plans.removeAt(i) else plans[i] = n }; return l }
    fun next(now: Long): Long? = allPlans.mapNotNull { it.next(now) }.minOrNull()
    fun routine(said: String): Plan? { val w = HabitTalk.key(said); if (w.isEmpty()) return null; return allPlans.filter { it.routine }.map { it to minOf(HabitTalk.score(HabitTalk.key(it.name), w), HabitTalk.score(w, HabitTalk.key(it.name))) }.filter { it.second >= 0.99 }.maxByOrNull { it.second }?.first }

    /** El nombre de una lista que ya está, o el que se dijo. */
    @Synchronized fun listName(said: String): String { val w = plain(said); return lists.keys.firstOrNull { plain(it) == w || plain(it).trimEnd('s') == w.trimEnd('s') } ?: said.trim().replaceFirstChar { it.uppercase() }.take(40) }
    @Synchronized fun add(list: String, items: List<String>): Int { val l = lists.getOrPut(listName(list)) { ArrayList() }; var n = 0
        items.map { it.trim().trimEnd('.').take(120) }.filter { it.isNotEmpty() }.forEach { t -> val i = l.indexOfFirst { plain(it.text) == plain(t) }; val x = Item(t.replaceFirstChar { it.uppercase() }); if (i < 0 && l.size < 300) { l += x; n++ } else if (i >= 0 && l[i].done) { l[i] = x; n++ } }; return n }
    /** Tacha o destacha. Devuelve el nombre de lo tachado, o null si no estaba. */
    @Synchronized fun strike(list: String?, item: String, done: Boolean = true): String? { val w = plain(item)
        for ((_, l) in if (list == null) lists.entries.map { it.key to it.value } else listOf(list to (lists[listName(list)] ?: return null))) { val i = l.indexOfFirst { it.done != done && plain(it.text) == w }.let { if (it >= 0) it else l.indexOfFirst { x -> x.done != done && w.length > 2 && (w in plain(x.text) || plain(x.text) in w) } }; if (i >= 0) { l[i] = l[i].copy(done = done); return l[i].text } }; return null }
    @Synchronized fun drop(list: String, item: String) { lists[list]?.removeAll { it.text == item } }
    @Synchronized fun clear(list: String, onlyDone: Boolean) { if (onlyDone) lists[list]?.removeAll { it.done } else lists.remove(list) }
    fun readList(said: String): String { val n = listName(said); val l = allLists[n]?.filter { !it.done } ?: return "Todavía no hay ninguna lista de ${n.lowercase()}."
        return if (l.isEmpty()) "En ${n.lowercase()} no queda nada." else "En ${n.lowercase()} ${if (l.size == 1) "queda" else "quedan"} ${join(l.map { it.text.replaceFirstChar { c -> c.lowercase() } })}." }

    @Synchronized fun note(text: String, kind: String = ""): Note { val n = Note(id(), clock(), text.trim().take(4000), kind); if (kind == "auto") notes.removeAll { it.kind == "auto" }; notes += n; while (notes.size > 1000) notes.removeAt(0); return n }
    @Synchronized fun removeNote(id: String) { notes.removeAll { it.id == id } }
    fun findNotes(q: String): List<Note> { val w = Wake.words(q).filter { it.length > 2 }; return allNotes.filter { n -> n.kind != "auto" && w.all { it in plain(n.text) } } }

    @Synchronized fun put(g: Goal) { val n = if (g.id.isEmpty()) g.copy(id = id()) else g; val i = goals.indexOfFirst { it.id == n.id }; if (i < 0) goals += n else goals[i] = n }
    @Synchronized fun removeGoal(id: String) { goals.removeAll { it.id == id } }

    @Synchronized fun did(what: String) { val t = clock(); did += Did(t, what.take(160)); did.removeAll { t - it.at > 30 * 86_400_000L }; while (did.size > 400) did.removeAt(0) }
    @Synchronized fun draft(text: String, reply: String?): Draft { val d = Draft(id(), text, reply, clock()); drafts += d; while (drafts.size > 30) drafts.removeAt(0); return d }
    @Synchronized fun edit(id: String, text: String) { val i = drafts.indexOfFirst { it.id == id }; if (i >= 0) drafts[i] = drafts[i].copy(text = text) }
    @Synchronized fun removeDraft(id: String) { drafts.removeAll { it.id == id } }

    /** Para que la IA sepa qué hay anotado, sin mandarle todo. */
    fun brief(now: Long): String = buildList {
        allPlans.filter { !it.routine }.mapNotNull { p -> p.next(now)?.let { it to p } }.sortedBy { it.first }.take(8).forEach { add("- Recordatorio: ${it.second.name} (${it.second.rhythm()})") }
        allPlans.filter { it.routine }.take(6).forEach { add("- Rutina: ${it.name} (${it.rhythm()})") }
        allLists.filter { l -> l.value.any { !it.done } }.entries.take(6).forEach { (n, l) -> add("- Lista $n: ${l.count { !it.done }} sin tachar") }
        allGoals.take(5).forEach { g -> add("- Meta: ${g.name}, ${g.steps.count { it.done }} de ${g.steps.size} pasos" + (g.steps.firstOrNull { !it.done }?.let { ". Sigue: ${it.text}" } ?: "") + if (g.until >= 0) ". Para el ${LocalDate.ofEpochDay(g.until).run { "$dayOfMonth/$monthValue" }}" else "") }
    }.joinToString("\n")

    @Synchronized fun json(): String = JSONObject().put("v", 1)
        .put("plans", JSONArray(plans.map { p -> JSONObject().put("id", p.id).put("name", p.name).put("minute", p.minute).put("days", JSONArray(p.days.sorted())).put("date", p.date).put("steps", JSONArray(p.steps)).put("on", p.on).put("later", p.later) }))
        .put("lists", JSONArray(lists.map { (n, l) -> JSONObject().put("name", n).put("items", items(l)) }))
        .put("notes", JSONArray(notes.map { JSONObject().put("id", it.id).put("at", it.at).put("text", it.text).put("kind", it.kind) }))
        .put("goals", JSONArray(goals.map { JSONObject().put("id", it.id).put("name", it.name).put("until", it.until).put("steps", items(it.steps)) }))
        .put("did", JSONArray(did.map { JSONArray(listOf(it.at, it.what)) }))
        .put("drafts", JSONArray(drafts.map { JSONObject().put("id", it.id).put("text", it.text).put("reply", it.reply ?: JSONObject.NULL).put("at", it.at) })).toString()
    private fun items(l: List<Item>) = JSONArray(l.map { JSONObject().put("t", it.text).put("d", it.done) })
    private fun items(a: JSONArray?) = a?.objects()?.map { Item(it.getString("t"), it.optBoolean("d")) }.orEmpty()
    private fun read(o: JSONObject) {
        o.optJSONArray("plans")?.objects()?.forEach { p -> plans += Plan(p.getString("id"), p.getString("name"), p.optInt("minute", -1).coerceIn(-1, 1439), p.optJSONArray("days")?.let { a -> List(a.length()) { a.getInt(it) }.filter { it in 1..7 }.toSet() }.orEmpty(), p.optLong("date", -1), p.optJSONArray("steps")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(), p.optBoolean("on", true), p.optLong("later")) }
        o.optJSONArray("lists")?.objects()?.forEach { lists[it.getString("name")] = items(it.optJSONArray("items")).toMutableList() }
        o.optJSONArray("notes")?.objects()?.forEach { notes += Note(it.getString("id"), it.optLong("at"), it.getString("text"), it.optString("kind")) }
        o.optJSONArray("goals")?.objects()?.forEach { goals += Goal(it.getString("id"), it.getString("name"), items(it.optJSONArray("steps")), it.optLong("until", -1)) }
        o.optJSONArray("did")?.let { a -> for (i in 0 until a.length()) a.getJSONArray(i).let { did += Did(it.getLong(0), it.getString(1)) } }
        o.optJSONArray("drafts")?.objects()?.forEach { drafts += Draft(it.getString("id"), it.getString("text"), if (it.isNull("reply")) null else it.getString("reply"), it.optLong("at")) }
    }

    companion object {
        internal fun plain(s: String) = Wake.words(s).filter { it !in setOf("el", "la", "los", "las", "un", "una", "de", "del", "lista") }.joinToString(" ")
        fun join(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + (if (Wake.plain(l.last()).let { it.startsWith("i") || it.startsWith("hi") && !it.startsWith("hie") }) " e " else " y ") + l.last()
    }
}

/** Entiende cuándo: «mañana a las 9 y media», «en veinte minutos», «los lunes a la noche». */
object When {
    class Hit(/** Momento exacto, si es una sola vez. */ val at: LocalDateTime?, val minute: Int, val days: Set<Int>, /** Lo que quedó sin las palabras de tiempo. */ val rest: String, /** No dijo la hora. */ val guessed: Boolean)
    private val DAYS = listOf("lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo"); private val MONTHS = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private const val N = "(?:\\d{1,2}|(?:veinti|treinta|cuarenta|cincuenta|veinte|un|uno|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince|dieci)[a-z]*(?: y (?:un[oa]?|dos|tres|cuatro|cinco|seis|siete|ocho|nueve))?)"
    private const val D = "(?:lunes|martes|miercoles|jueves|viernes|sabados?|domingos?)"
    private val IN = Regex("\\b(?:en|dentro de) (?:(un rato|un ratito|media hora)|($N) (minutos?|horas?|dias?)( y media| y cuarto)?)\\b")
    private val AT = Regex("\\b(?:a|para|desde) las? ($N)(?: (y media|y cuarto|menos cuarto|y $N|\\d{2}|en punto))?( horas)?(?: (?:de|a|por) la (manana|tarde|noche|madrugada)| (am|pm))?\\b")
    private val PART = Regex("\\b(?:(?:a|por|de) la (manana|tarde|noche|madrugada)|(al mediodia)|(a medianoche))\\b")
    private val EVERY = Regex("\\b(?:todos los dias|cada dia|de (lunes|martes) a (viernes|sabado|domingo)|(?:todos )?los fines de semana|(?:todos |cada )?(?:los )?($D(?:(?:,? y | )(?:los )?$D)*))\\b")
    private val ON = Regex("\\b(?:(pasado manana)|(manana)|(hoy|esta noche|esta tarde)|(?:el )?(?:proximo )?($D)(?: que viene)?|el ($N) de (${MONTHS.joinToString("|")})|el (\\d{1,2}))\\b")

    private fun num(s: String): Int? = s.toIntOrNull() ?: if (s == "un" || s == "una") 1 else Numbers.of(s.split(' '))
    private fun day(s: String) = DAYS.indexOfFirst { it.trimEnd('s') == s.trimEnd('s') } + 1

    /** null si no dice ningún momento. */
    fun find(text: String, now: LocalDateTime): Hit? {
        // Se busca sin tildes, con cada letra en su lugar, y se corta sobre lo que se dijo de verdad.
        val plain = StringBuilder(); text.forEach { c -> val p = Wake.plain(c.toString()); plain.append(if (p.length == 1) p else " ") }
        var t = Regex("(\\d{1,2})[:.](\\d{2})").replace(plain) { "${it.groupValues[1]} ${it.groupValues[2]}" }
        val gone = BooleanArray(text.length)
        fun take(r: Regex): MatchResult? { val m = r.find(t) ?: return null; for (i in m.range) gone[i] = true; t = t.replaceRange(m.range, "\u0000".repeat(m.value.length)); return m }
        fun rest() = buildString { text.forEachIndexed { i, c -> if (!gone[i]) append(c) } }.replace(Regex("\\s+"), " ").replace(Regex("\\s+([,.])"), "$1").trim(' ', ',', '.')
        take(IN)?.let { m -> val u = m.groupValues[3]; val n = num(m.groupValues[2]); val x = m.groupValues[4].trim()
            val min = if (m.groupValues[1].isNotEmpty()) 30L else (n ?: return null).toLong() * (if (u.startsWith("hora")) 60 else if (u.startsWith("dia")) 1440 else 1) + (if (u.startsWith("hora")) (if (x == "y media") 30 else if (x == "y cuarto") 15 else 0) else 0)
            if (min == 0L) return null; val at = now.plusMinutes(min); return Hit(at, at.hour * 60 + at.minute, emptySet(), rest(), false) }
        // «Los lunes» se repite; «el lunes» y «lunes» solos, no.
        val every = EVERY.find(t)?.takeIf { m -> m.groupValues[3].isEmpty() || Regex("^(?:todos|cada|los)\\b").containsMatchIn(m.value) }?.also { m -> for (i in m.range) gone[i] = true; t = t.replaceRange(m.range, "\u0000".repeat(m.value.length)) }
        val days = every?.let { m -> when { m.groupValues[1].isNotEmpty() -> (day(m.groupValues[1])..day(m.groupValues[2])).toSet(); "fines" in m.value -> setOf(6, 7); m.groupValues[3].isNotEmpty() -> Regex(D).findAll(m.groupValues[3]).map { day(it.value) }.toSet(); else -> Habit.ALL } }.orEmpty()
        val at = take(AT); val part = take(PART); val on = if (days.isEmpty()) take(ON) else null
        if (every == null && at == null && part == null && on == null) return null
        val which = at?.groupValues?.get(4)?.ifEmpty { null } ?: part?.groupValues?.get(1)?.ifEmpty { null } ?: on?.groupValues?.get(3)?.takeIf { it.startsWith("esta") }?.removePrefix("esta ")
        var h: Int; var min = 0
        if (at != null) { h = num(at.groupValues[1])?.takeIf { it in 0..24 }?.rem(24) ?: return null
            min = at.groupValues[2].let { x -> when (x) { "", "en punto" -> 0; "y media" -> 30; "y cuarto" -> 15; "menos cuarto" -> -15; else -> num(x.removePrefix("y "))?.takeIf { it in 0..59 } ?: return null } }
            val pm = at.groupValues[5] == "pm" || which == "tarde" || which == "noche"
            if (h == 12 && (which == "noche" || at.groupValues[5] == "am")) h = 0 else if (pm && h in 1..11) h += 12
        } else h = if (part?.groupValues?.get(2)?.isNotEmpty() == true) 12 else if (part?.groupValues?.get(3)?.isNotEmpty() == true) 0 else when (which) { "tarde" -> 17; "noche" -> 21; "madrugada" -> 5; else -> 9 }
        var minute = (h * 60 + min + 1440) % 1440
        if (days.isNotEmpty()) return Hit(null, minute, days, rest(), at == null && part == null)
        val today = now.toLocalDate(); val g = on?.groupValues
        var date = when { g == null -> today; g[1].isNotEmpty() -> today.plusDays(2); g[2].isNotEmpty() -> today.plusDays(1); g[3].isNotEmpty() -> today
            g[4].isNotEmpty() -> today.plusDays(Math.floorMod(day(g[4]) - today.dayOfWeek.value, 7).let { if (it == 0) 7 else it }.toLong())
            else -> { val n = num(g[5].ifEmpty { g[7] }) ?: return null; val month = if (g[6].isNotEmpty()) MONTHS.indexOf(g[6]) + 1 else 0
                generateSequence(today) { it.plusDays(1) }.take(370).firstOrNull { it.dayOfMonth == n && (month == 0 || it.monthValue == month) } ?: return null } }
        // «A las 8», dicho a las 10 de la mañana, es a las 20; dicho a la noche, mañana.
        if (on == null && at != null && which == null && at.groupValues[5].isEmpty() && minute < 720 && date.atTime(minute / 60, minute % 60) <= now && date.atTime(minute / 60 + 12, minute % 60) > now) minute += 720
        var x = date.atTime(minute / 60, minute % 60)
        // «Hoy» sin hora y ya pasó: dentro de una hora.
        if (x <= now && at == null && part == null && g?.get(3)?.isNotEmpty() == true) x = now.plusHours(1).withSecond(0).withNano(0) else if (x <= now && (on == null || g?.get(3)?.isNotEmpty() == true)) x = x.plusDays(1)
        date = x.toLocalDate(); return Hit(x, x.hour * 60 + x.minute, emptySet(), rest(), at == null && part == null)
    }

    fun days(days: Set<Int>, date: Long, today: Long): String = if (days.isNotEmpty()) (if (days.size == 7) "Todos los días" else if (days == (1..5).toSet()) "De lunes a viernes" else if (days == setOf(6, 7)) "Los fines de semana" else "Los " + Desk.join(days.sorted().map { DAYS_SAID[it - 1] }))
        else when (date - today) { 0L -> "Hoy"; 1L -> "Mañana"; in 2L..6L -> "El " + DAYS_SAID[LocalDate.ofEpochDay(date).dayOfWeek.value - 1]; else -> LocalDate.ofEpochDay(date).let { "El ${it.dayOfMonth} de ${MONTHS[it.monthValue - 1]}" } }
    private val DAYS_SAID = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    /** «mañana a las nueve y media», para decirlo. */
    fun said(h: Hit, today: Long): String = days(h.days, h.at?.toLocalDate()?.toEpochDay() ?: -1, today).replaceFirstChar { it.lowercase() } + " a ${if (h.minute / 60 % 24 == 1) "la" else "las"} ${Habits.clock(h.minute)}"
}

/** Lo que se le pide y se resuelve al instante en el teléfono, sin ninguna IA. */
sealed class Ask {
    class Remind(val what: String, val time: When.Hit?) : Ask()
    /** «Todos los días a las 8 contame el clima y mi agenda». */
    class Routine(val steps: List<String>, val time: When.Hit) : Ask()
    class Jot(val text: String) : Ask()
    class Add(val list: String, val items: List<String>) : Ask()
    class ReadList(val list: String) : Ask()
    class Strike(val item: String, val list: String?) : Ask()
    class Parked(val where: String) : Ask()
    class Agenda(/** 0 hoy, 1 mañana. */ val day: Int) : Ask()
    class Style(val how: How) : Ask()
    class Use(val mode: Mode) : Ask()
    class Away(val on: Boolean) : Ask()
    class Run(val name: String) : Ask()
    class Timer(val name: String) : Ask()
    object WhereParked : Ask(); object Morning : Ask(); object History : Ask(); object Missed : Ask(); object Reminders : Ask(); object Notes : Ask(); object Breathe : Ask(); object Undo : Ask(); object Camera : Ask()
    class Weather(val day: Int) : Ask()
    class Diary(val text: String) : Ask()
    enum class How { AGAIN, SLOWER, SHORTER, WRITTEN }
}

/** Cómo está ADA según lo que la persona esté haciendo. [style] se suma a sus instrucciones. */
enum class Mode(val label: String, val about: String, val words: String, val style: String = "", val volume: Int = -1) {
    NORMAL("Normal", "Como siempre", "normal|comun|de siempre"),
    HOME("Casa", "Volumen medio y charla suelta", "casa|en casa", "La persona está en su casa, tranquila.", 60),
    STREET("Calle", "Más volumen y respuestas cortas", "calle|en la calle|afuera", "La persona está en la calle: contestá corto y claro.", 85),
    WORK("Trabajo", "Bajito, corto y sin sacarte charla", "trabajo|laburo|oficina|concentrado", "La persona está trabajando: contestá en una frase y no saques charla.", 30),
    NIGHT("Noche", "Bajito y sin avisos hablados", "noche|dormir", "Es de noche y la persona descansa: hablá corto y tranquila.", 20),
    CAR("Auto", "Botones grandes y respuestas de una frase", "auto|manejando|manejar|coche", "La persona está manejando: contestá en una sola frase, sin listas ni nada que haya que mirar, y no hagas preguntas salvo que sea imprescindible.", 90),
    STUDY("Estudio", "Te tomo preguntas de tu apunte", "estudio|estudiar", "La persona está estudiando. Si te dio un apunte o un tema, tomale preguntas de a una, esperá su respuesta, decile qué estuvo bien y qué faltó según el apunte, y pasá a la siguiente. No des la respuesta antes de que lo intente."),
    KITCHEN("Cocina", "Los pasos de a uno, con «siguiente»", "cocina|cocinar|cocinando", "La persona está cocinando con las manos ocupadas. Si es una receta, decí primero los ingredientes y después un solo paso por respuesta. Cuando diga «siguiente», pasá al próximo; «repetí» lo repite. Si un paso lleva tiempo, ofrecé el temporizador.");
    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: NORMAL }
}

object DeskTalk {
    private val REMIND = Regex("^(?:(?:che|ada|por favor|podes|podrias|quiero que|necesito que) )*(?:me )?(?:recorda me|recordame|recordarme|recuerdame|recuerdes|recordes|haceme acordar|acordame|avisame)\\b(?: queX a la hora de)?")
    private val JOT = Regex("^(?:(?:che|ada|por favor) )*(?:anota(?:me|te)?|apunta(?:me|te)?|toma nota)(?: esto| una nota| en (?:las )?notas)?(?: de)?(?: que)?\\b")
    private val ADD = Regex("^(?:(?:che|ada|por favor) )*(?:agrega(?:me|le)?|suma(?:me|le)?|pone(?:me)?|anota(?:me)?|mete)(?: a la lista)? (.+?) (?:a|en) (?:la |mi )?lista(?: de(?: las?| los)?)? ?(.*)$")
    private val STRIKE = Regex("^(?:(?:che|ada|por favor) )*(?:tacha(?:me)?|borra|saca|quita) (.+?)(?: de (?:la |mi )?lista(?: de(?: las?| los)?)? ?(.*))$|^(?:tacha(?:me)?|ya compre) (.+)$")
    private val LIST = Regex("^(?:que (?:hay|queda|falta|tengo) en|leeme|decime|mostrame)(?: la| mi)? lista(?: de(?: las?| los)?)? ?(.*)$")
    private fun rx(s: String) = Regex("^(?:(?:che|ada|bueno|a ver|por favor|dale) )*(?:$s)(?: por favor| ada| ahora)*$")
    private val PARKED = Regex("^(?:(?:che|ada|acordate que|anota que) )*(?:estacione|deje el auto|deje la moto)\\b(.*)$")
    private val WHERE = rx("(?:donde|adonde) (?:estacione|deje el auto|deje la moto|esta el auto)")
    private val TODAY = rx("que tengo (?:para )?(hoy|manana)|(?:mi |que hay en mi )?agenda de (hoy|manana)|mi agenda|que (?:hay|tengo) (?:en|agendado en) (?:la|mi) agenda(?: (?:para )?(hoy|manana))?|que hay agendado (?:para )?(hoy|manana)")
    private val WEATHER = rx("(?:que tiempo|que clima|como esta el (?:tiempo|clima)|como va a estar el (?:tiempo|clima)|que temperatura)(?: hace| hay| va a hacer| va a haber| esta)?(?: (?:hoy|manana|afuera))?|cuantos grados hace(?: afuera)?|(?:va a llover|llueve)(?: hoy| manana)?|el clima")
    private val DIARY = Regex("^(?:(?:che|ada) )*(?:anota|escribi|pone)(?:me)? en (?:el|mi) diario(?: que)? (.+)$")
    private val MORNING = rx("buen dia|buenos dias|resumen del dia|dame el resumen(?: del dia)?|como viene (?:mi|el) dia")
    private val DID = rx("que hiciste(?: hoy)?|mostrame (?:lo )?que hiciste|que estuviste haciendo")
    private val MISSED = rx("que me perdi|que (?:notificaciones|avisos|mensajes) (?:tengo|hay|me llegaron)|leeme las notificaciones|hay mensajes nuevos")
    private val REMINDERS = rx("(?:que|cuales) recordatorios (?:tengo|hay)|mis recordatorios|que me tenes que recordar")
    private val NOTES = rx("mis notas|leeme (?:mis|las) notas|que notas (?:tengo|hay)|que anote")
    private val BREATHE = rx("respiremos|vamos a respirar|ayudame a respirar|respiracion guiada|quiero respirar|necesito (?:calmarme|respirar)")
    private val CAMERA = rx("(?:abri|prende|usa) la camara en vivo|camara en vivo|mira con la camara|quiero mostrarte algo")
    private val UNDO = rx("deshace(?:lo)?|deshacer|volve atras(?: eso)?|deshace (?:eso|lo ultimo)")
    private val SLOWER = rx("(?:repeti|repetime|repetilo|decimelo|decilo)(?: eso)? (?:mas )?(?:despacio|lento)|mas despacio"); private val AGAIN = rx("(?:repeti|repetime|repetilo)(?: eso| lo ultimo| de nuevo)?|decimelo de nuevo|como dijiste|que dijiste")
    private val SHORTER = rx("resumilo|resumimelo|resumi eso|mas corto|decimelo mas corto|hacelo mas corto"); private val WRITTEN = rx("(?:mandamelo|dejamelo|pasamelo|damelo) (?:por )?escrito|escribimelo")
    private val AWAY = rx("(?:pone|activa|empeza)(?:me)? (?:el )?(?:modo )?vacaciones|estoy de vacaciones|estoy enferm[oa]|pausa(?:me)? (?:mis|los) habitos"); private val BACK = rx("(?:sali|saca|termina|terminaron)(?: de| del)?(?: el| las)?(?: modo)? vacaciones|volvi de (?:las )?vacaciones|ya estoy mejor|retoma(?:me)? (?:mis|los) habitos")
    private val RUN = Regex("^(?:(?:che|ada) )*(?:(?:hace|arranca|empeza|corre|activa|pone|dale con)(?: la| mi)? )?rutina(?: de(?: la| el)?| del)? (.+)$")
    private val TIMER = Regex("^(?:(?:che|ada) )*(?:arranca|empeza|vamos con|empecemos)(?: a| con| el tiempo de| el habito de)? (.+)$")
    private val MODE = Regex("^(?:(?:che|ada) )*(?:pone(?:te)?|activa|cambia|pasa|usa|entra)?(?: a| en| al| el)* ?modo (.+)$")
    private val DAILY = Regex("^(?:(?:che|ada|por favor|quiero que) )*(?:todos los|cada|los|de lunes|de martes)\\b"); private val DO = "(?:contame|decime|leeme|pone(?:me)?|dame|mostrame|activa|prende|apaga|abri|baja|subi|hace|cuentes|digas|leas|pongas)"
    private val SPLIT = Regex("\\s*,\\s*|\\s+y\\s+(?!media\\b|medio\\b)")

    fun parse(text: String, now: LocalDateTime): Ask? {
        val found = Regex("[\\p{L}\\p{N}]+").findAll(text).toList(); val w = found.map { Wake.plain(it.value) }; val t = w.joinToString(" "); if (t.isEmpty() || t.length > 400) return null
        // De la posición en las palabras a la posición en lo que se dijo, para guardar con tildes y mayúsculas.
        fun said(from: Int, to: Int = t.length): String { var p = 0; var a = -1; var b = -1; w.forEachIndexed { i, x -> if (p >= from && a < 0 && p < to) a = found[i].range.first; if (p + x.length <= to && p >= from) b = found[i].range.last; p += x.length + 1 }; return if (a < 0 || b < a) "" else text.substring(a, b + 1).trim() }
        // «En la lista de…» es de listas; lo demás de «poné» y «sacá» es de otros.
        ADD.find(t)?.let { m -> val r = m.groups[1]!!.range; val l = m.groups[2]!!.let { if (it.value.isBlank()) "Compras" else said(it.range.first, it.range.last + 1) }; return Ask.Add(l, said(r.first, r.last + 1).split(SPLIT).filter { it.isNotBlank() }) }
        STRIKE.find(t)?.let { m -> val g = m.groups[1] ?: m.groups[3]!!; val l = m.groups[2]?.takeIf { it.value.isNotBlank() }; return Ask.Strike(said(g.range.first, g.range.last + 1), l?.let { said(it.range.first, it.range.last + 1) }) }
        LIST.find(t)?.let { m -> val g = m.groups[1]!!; return Ask.ReadList(if (g.value.isBlank()) "Compras" else said(g.range.first, g.range.last + 1)) }
        REMIND.find(t)?.let { m -> val rest = said(m.range.last + 1); if (rest.isEmpty() || Regex("^(?:si|cuando|como|donde|quien|cual|lo que|que te)\\b").containsMatchIn(Wake.words(rest).joinToString(" "))) return null
            val h = When.find(rest, now); val what = clean(h?.rest ?: rest); if (what.isEmpty()) return null; return Ask.Remind(what, h) }
        // «Todos los días a las 8 recordame…»: el momento va antes.
        Regex("\\b(?:recordame|haceme acordar|avisame)(?: que| de)? (.+)$").find(t)?.let { m -> val h = When.find(said(0, m.range.first), now) ?: return@let; if (Wake.words(h.rest).size > 1) return@let; val what = clean(said(m.groups[1]!!.range.first)); if (what.isNotEmpty()) return Ask.Remind(what, h) }
        if (DAILY.containsMatchIn(t)) When.find(text, now)?.takeIf { it.days.isNotEmpty() && !it.guessed }?.let { h ->
            val rest = clean(h.rest); val p = Wake.words(rest).joinToString(" "); if (!Regex("^(?:(?:ada|quiero|que) )*$DO\\b").containsMatchIn(p)) return@let
            val steps = rest.split(SPLIT).map { clean(it.replace(Regex("^(?:quiero\\s+)?(?:que\\s+me\\s+)?(?:contame|decime|dame|cuentes|digas)\\s+", RegexOption.IGNORE_CASE), "")) }.filter { it.isNotEmpty() }; if (steps.isNotEmpty()) return Ask.Routine(steps, h) }
        when {
            WEATHER.matches(t) -> return Ask.Weather(if ("manana" in w) 1 else 0)
            WHERE.matches(t) -> return Ask.WhereParked
            MORNING.matches(t) -> return Ask.Morning; DID.matches(t) -> return Ask.History; MISSED.matches(t) -> return Ask.Missed; REMINDERS.matches(t) -> return Ask.Reminders; NOTES.matches(t) -> return Ask.Notes; BREATHE.matches(t) -> return Ask.Breathe; UNDO.matches(t) -> return Ask.Undo; CAMERA.matches(t) -> return Ask.Camera
            SLOWER.matches(t) -> return Ask.Style(Ask.How.SLOWER); AGAIN.matches(t) -> return Ask.Style(Ask.How.AGAIN); SHORTER.matches(t) -> return Ask.Style(Ask.How.SHORTER); WRITTEN.matches(t) -> return Ask.Style(Ask.How.WRITTEN)
            BACK.matches(t) -> return Ask.Away(false); AWAY.matches(t) -> return Ask.Away(true)
        }
        DIARY.find(t)?.let { m -> return Ask.Diary(said(m.groups[1]!!.range.first).replaceFirstChar { it.uppercase() }) }
        TODAY.matchEntire(t)?.let { m -> return Ask.Agenda(if ("manana" in m.value) 1 else 0) }
        PARKED.find(t)?.let { m -> if ("?" in text) return null; return Ask.Parked(said(m.range.first).ifEmpty { return null }) }
        MODE.find(t)?.let { m -> val x = m.groupValues[1].removePrefix("de ").removePrefix("el ").trim(); return Mode.entries.firstOrNull { e -> Regex("^(?:${e.words})$").matches(x) }?.let { Ask.Use(it) } }
        RUN.find(t)?.let { m -> val g = m.groups[1]!!; return Ask.Run(said(g.range.first, g.range.last + 1)) }
        TIMER.find(t)?.let { m -> val g = m.groups[1]!!; return Ask.Timer(said(g.range.first, g.range.last + 1)) }
        JOT.find(t)?.let { m -> val rest = said(m.range.last + 1); if (Wake.words(rest).size < 2 || Regex("^(?:eso|esto|lo|el numero|mi animo)\\b").containsMatchIn(Wake.words(rest).joinToString(" "))) return null; return Ask.Jot(rest.replaceFirstChar { it.uppercase() }) }
        return null
    }
    private fun clean(s: String) = s.replace(Regex("^(?:que|de|y|a)\\s+(?=\\p{L})", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+(?:que|de|y|por favor)$", RegexOption.IGNORE_CASE), "").trim(' ', ',', '.').replaceFirstChar { it.uppercase() }.take(200)
}
