package app.ada.movil.core

import app.ada.movil.core.llm.Cloud
import app.ada.movil.core.llm.CloudError
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

/** Algo que dejó Duet para contar. [text] es lo que se dice en voz alta; nunca es una orden. */
data class Aviso(val id: String, val key: String, val kind: Kind, val title: String, val text: String, val status: Status? = null, val options: List<String> = emptyList(), val priority: Int = 1,
    val until: Long? = null, val at: Long = 0, /** Tal como lo escribe la base, para marcar solo lo que se leyó. */ val stamp: String = "", val told: Boolean = false, val seen: Boolean = false,
    val steps: List<Step> = emptyList(), val next: String = "", val why: String = "") {
    enum class Kind { SUGERENCIA, IMPORTANTE, PENDIENTE, TAREA, RESUMEN, RESPUESTA }
    /** En el orden en que se muestran: primero lo que necesita a la persona. */
    enum class Status(val label: String, val color: Int) {
        LISTO_RESPONDER("Necesita tu respuesta", 0xFFFFC46B.toInt()), LISTO_REVISAR("Listo para revisar", 0xFFFF8FC0.toInt()), FRENADA("Frenada", 0xFFFF9B85.toInt()), TRABAJANDO("Trabajando", 0xFFB78CFF.toInt()),
        ESPERANDO("Esperando a alguien", 0xFF86C5F4.toInt()), PROXIMA("Próxima", 0xFFBAAFC6.toInt()), RESUELTA("Resuelta", 0xFF8FD6A8.toInt());
        val needs get() = this == LISTO_RESPONDER || this == LISTO_REVISAR || this == FRENADA
    }
    /** [state]: 2 hecho, 1 en curso, 0 sin empezar. */
    data class Step(val text: String, val state: Int)

    fun alive(now: Long) = until == null || until > now
    fun json(): JSONObject = JSONObject().put("id", id).put("clave", key).put("tipo", kind.name.lowercase()).put("titulo", title).put("texto", text).put("estado", status?.name?.lowercase() ?: JSONObject.NULL).put("opciones", JSONArray(options)).put("prioridad", priority)
        .put("vence", until?.let { Instant.ofEpochMilli(it).toString() } ?: JSONObject.NULL).put("creado", Instant.ofEpochMilli(at).toString()).put("actualizado", stamp).put("anunciado", if (told) "si" else JSONObject.NULL).put("visto", if (seen) "si" else JSONObject.NULL)
        .put("pasos", JSONArray(steps.map { JSONObject().put("texto", it.text).put("estado", STEP[it.state]) })).put("proximo_paso", next).put("motivo", why)

    companion object {
        private val STEP = listOf("pendiente", "en_curso", "hecho")
        private fun time(s: String?) = s?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
        /** Lo que falta o viene raro no rompe nada: sin título ni texto, no hay aviso. */
        fun of(j: JSONObject): Aviso? {
            fun s(k: String) = if (j.isNull(k)) "" else j.optString(k).trim()
            val title = s("titulo").take(80); val text = s("texto").take(600).ifEmpty { title }; if (text.isEmpty() || s("id").isEmpty()) return null
            val kind = Kind.entries.firstOrNull { it.name.equals(s("tipo"), true) } ?: Kind.PENDIENTE
            return Aviso(s("id"), s("clave").ifEmpty { s("id") }, kind, title.ifEmpty { text.take(80) }, text, Status.entries.firstOrNull { it.name.equals(s("estado"), true) },
                j.optJSONArray("opciones")?.let { a -> List(a.length()) { a.optString(it).trim().take(40) }.filter { it.isNotEmpty() }.take(3) }.orEmpty(), j.optInt("prioridad", 1).coerceIn(0, 2), time(s("vence").ifEmpty { null }), time(s("creado")) ?: 0, s("actualizado"), s("anunciado").isNotEmpty(), s("visto").isNotEmpty(),
                j.optJSONArray("pasos")?.let { a -> (0 until minOf(a.length(), 20)).mapNotNull { i -> a.optJSONObject(i)?.let { p -> p.optString("texto").trim().take(160).ifEmpty { null }?.let { Step(it, STEP.indexOf(p.optString("estado")).coerceAtLeast(0)) } } } }.orEmpty(), s("proximo_paso").take(200), s("motivo").take(300))
        }
        fun list(a: JSONArray) = (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let(::of) }
    }
}

/** Qué contar y cómo, sin saber de dónde vino. */
object Duet {
    /** Uno por clave, el más nuevo; sin los vencidos ni los ya vistos; los importantes primero. Las tareas se quedan aunque se hayan visto. */
    fun fresh(l: List<Aviso>, now: Long) = l.groupBy { it.key }.values.map { g -> g.maxBy { it.at } }.filter { it.alive(now) && (!it.seen || it.kind == Aviso.Kind.TAREA) }.sortedWith(compareByDescending<Aviso> { it.priority }.thenBy { it.at })
    /** Los que todavía no contó. Una tarea que sigue igual no es novedad. */
    fun news(l: List<Aviso>, now: Long) = fresh(l, now).filter { !it.told && !(it.kind == Aviso.Kind.TAREA && it.status?.needs != true && it.priority < 2) }
    fun tasks(l: List<Aviso>, now: Long) = fresh(l, now).filter { it.kind == Aviso.Kind.TAREA || it.status != null }.sortedBy { it.status?.ordinal ?: Aviso.Status.PROXIMA.ordinal }

    private val LINK = Regex("(?:https?://|www\\.)\\S+?(?=[.,;:!?)]*(?:\\s|$))"); private val LONG = Regex("\\d[\\d .-]{8,}\\d")
    /** Para la voz: sin direcciones ni números largos. */
    fun spoken(a: Aviso): String = a.text.replace(LINK, "un enlace que te dejé escrito").replace(LONG, "un número que te dejé escrito").trim().let { if (it.last() in ".!?") it else "$it." } +
        if (a.options.isEmpty() || a.text.trimEnd().endsWith("?") && a.options.size == 1) "" else " ¿" + (if (a.options.size == 1) a.options[0] else a.options.dropLast(1).joinToString(", ") + " o " + a.options.last().replaceFirstChar { it.lowercase() }).replaceFirstChar { it.uppercase() } + "?"

    /** Varias cosas, dichas: cuántas son y las dos que más importan. */
    fun tell(l: List<Aviso>, all: Boolean = false): String = when {
        l.isEmpty() -> "Duet no dejó nada nuevo."
        l.size == 1 -> spoken(l[0])
        all -> l.take(8).joinToString(" ") { spoken(it) }
        else -> "Duet te dejó ${count(l.size)} cosas. Primero, ${spoken(l[0]).replaceFirstChar { it.lowercase() }} Y ${spoken(l[1]).replaceFirstChar { it.lowercase() }}" + if (l.size > 2) " ¿Te cuento ${if (l.size == 3) "la otra" else "las otras ${count(l.size - 2)}"}?" else ""
    }
    fun tasksSaid(l: List<Aviso>): String { val open = l.filter { it.status != Aviso.Status.RESUELTA }; val need = open.filter { it.status?.needs == true }
        return if (open.isEmpty()) "No hay ninguna tarea abierta." else if (need.isEmpty()) "Hay ${count(open.size, true)} en marcha y ninguna te necesita. La primera es ${open[0].title}."
        else "${if (need.size == 1) "Una tarea te necesita" else "${count(need.size).replaceFirstChar { it.uppercase() }} tareas te necesitan"}. ${if (need.size == 1) "Es" else "La primera es"} ${need[0].title}: ${spoken(need[0]).replaceFirstChar { it.lowercase() }}" }
    internal fun count(n: Int, one: Boolean = false) = when (n) { 1 -> if (one) "una" else "una"; 2 -> "dos"; 3 -> "tres"; 4 -> "cuatro"; 5 -> "cinco"; 6 -> "seis"; 7 -> "siete"; 8 -> "ocho"; 9 -> "nueve"; else -> "$n" }

    private val ASK = Regex("^(?:(?:che|ada|hola|bueno|a ver) )*(?:que (?:hay|me dejo|dejo|tiene|cuenta|dice|novedades hay|novedades tiene|me mando) (?:de |para mi )?(?:nuevo )?(?:de )?(?:duet|chamigo)|(?:hay )?(?:algo|novedades|avisos)(?: nuevo| nuevos)? de (?:duet|chamigo)|contame lo de (?:duet|chamigo)|leeme los avisos)(?: hoy| ahora| por favor)*$")
    private val TASKS = Regex("^(?:(?:che|ada|hola|bueno|a ver) )*(?:que|cuales) (?:tareas|pendientes|tengo pendiente|tengo pendientes|cosas tengo pendientes|son mis tareas)(?: tengo| hay| quedan| me quedan)?(?: hoy| ahora| pendientes| pendiente)?$")
    fun asksNews(t: String) = ASK.matches(Wake.words(t).joinToString(" "))
    fun asksTasks(t: String) = TASKS.matches(Wake.words(t).joinToString(" "))
    /** «¿Cómo va lo del viaje?»: la tarea de la que habla, o null. */
    fun about(t: String, l: List<Aviso>): Aviso? { val p = Wake.words(t).joinToString(" "); val m = Regex("^(?:che |ada )*como (?:va|viene|anda|sigue)(?: lo)?(?: del?| la| el| con)? (.+)$").find(p) ?: return null
        val w = HabitTalk.key(m.groupValues[1]); if (w.isEmpty()) return null; return l.map { it to HabitTalk.score(w, HabitTalk.key(it.title)) }.filter { it.second >= 0.99 }.maxByOrNull { it.second }?.first }
    fun progress(a: Aviso) = "${a.title}: ${(a.status?.label ?: "en marcha").replaceFirstChar { it.lowercase() }}. ${a.text}" + if (a.next.isNotEmpty()) " Lo que sigue es ${a.next.trimEnd('.').replaceFirstChar { it.lowercase() }}." else ""
    /** Qué opción eligió, dicha con sus palabras o por su número. */
    fun option(t: String, a: Aviso): String? { val w = Wake.words(t).filter { it !in setOf("la", "el", "opcion", "por", "favor", "que", "decile", "mejor", "dale", "ada") }.joinToString(" "); if (w.isEmpty()) return null
        a.options.firstOrNull { o -> Wake.words(o).filter { it !in setOf("la", "el", "que") }.joinToString(" ") == w }?.let { return it }
        return mapOf("uno" to 0, "1" to 0, "primera" to 0, "primero" to 0, "dos" to 1, "2" to 1, "segunda" to 1, "segundo" to 1, "tres" to 2, "3" to 2, "tercera" to 2, "tercero" to 2, "ultima" to a.options.size - 1)[w]?.let { a.options.getOrNull(it) } }
}

/** Qué hacer con un mensaje para Duet según lo que contestó la persona. */
object Confirm {
    enum class Said { YES, NO, CHANGE, UNCLEAR }
    private val EDIT = Regex("\\b(?:cambi\\w*|agreg\\w*|sac(?:a|ale|alo|ar)|pone(?:le)?|mejor|en vez|en lugar|corregi\\w*|borra(?:le)?|que diga|deci(?:le)?|sumale|pero|acorta\\w*|mas (?:corto|largo|formal))\\b")
    private val NO = setOf("no", "cancela", "cancelalo", "cancelar", "dejalo", "deja", "nada", "olvidate", "olvidalo", "no lo mandes", "no mandes nada", "mejor no", "no gracias")
    /** Solo un sí sin nada más manda. «Si querés cambiá el final» es un cambio, no un sí. */
    fun hear(t: String): Said { val p = Wake.words(t).filter { it != "ada" }.joinToString(" ")
        return when { p.isEmpty() -> Said.UNCLEAR; p in NO -> Said.NO; Orders.plainYes(t) == true && !EDIT.containsMatchIn(p) -> Said.YES; Orders.plainYes(t) == false && !EDIT.containsMatchIn(p) -> Said.NO; EDIT.containsMatchIn(p) || p.split(' ').size > 3 -> Said.CHANGE; else -> Said.UNCLEAR } }
    const val PROMPT = "Reescribís un mensaje que una persona le va a mandar a su asistente Duet. Te doy el mensaje y el cambio que pidió. Devolvé solo el mensaje final, en primera persona de quien lo manda, en español rioplatense, corto y claro, sin comillas ni explicaciones. No agregues nada que no te hayan dicho."
    /** Para que un encargo dicho a las apuradas quede como un mensaje que se entiende solo. */
    const val WRITE = "Una persona le pide a su asistente de voz que le pase algo a otro asistente, Duet. Escribí el mensaje para Duet en primera persona, como si lo escribiera ella, en español rioplatense con voseo, corto y claro. Conservá todos los datos y no agregues ninguno. Ejemplo: «me averigüe el horario del micro a Rosario» pasa a «Averiguame el horario del micro a Rosario». Devolvé solo el mensaje, sin comillas ni explicaciones."
    /** Lo que devolvió la IA, si sirve; si no, lo de antes. */
    fun clean(said: String?, before: String): String = said?.trim()?.trim('«', '»', '"')?.trim()?.takeIf { it.length in 2..2000 && it.length < before.length * 4 + 200 } ?: before
    fun request(text: String, change: String) = "Mensaje:\n$text\n\nCambio pedido:\n$change"
}

/** El puente: lee lo que Duet dejó en la base de la persona y le deja lo que ella confirmó. */
class Bridge(private val cloud: () -> Cloud, private val clock: () -> Long = System::currentTimeMillis) {
    class Sent(val text: String, val at: Long, val status: String, val answer: String)
    @Volatile private var after = 0L
    /** Tras un problema de la base no insiste a cada rato. */
    fun waiting() = clock() < after
    fun retry() { after = 0 }
    private fun <T> run(f: Cloud.() -> T): T = try { cloud().f() } catch (e: CloudError) { after = clock() + if ("schema.sql" in e.message.orEmpty() || e.login) 6 * 3_600_000L else 10 * 60_000L; throw e }

    fun read(): List<Aviso> = run { Aviso.list(news()) }
    fun told(a: Aviso) = run { mark(a.id, a.stamp, "anunciado") }
    fun seen(a: Aviso) = run { mark(a.id, a.stamp, "visto") }
    /** Solo se llama con algo que la persona ya confirmó. */
    fun send(text: String, to: String?) = run { toDuet(text.take(2000), to) }
    fun sent(): List<Sent> = run { val a = sentToDuet(); (0 until a.length()).map { i -> a.getJSONObject(i).let { Sent(it.getString("texto"), OffsetDateTime.parse(it.getString("creado")).toInstant().toEpochMilli(), it.optString("estado"), if (it.isNull("respuesta")) "" else it.optString("respuesta")) } } }
    /** Anota de quién es la base. False: ya la reclamó otra cuenta. */
    fun own() = run { claim() }
}
