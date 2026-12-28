package app.ada.movil.core

/** Un archivo de la charla viaja como «archivo:id|nombre», en el mismo lugar que las imágenes. */
object Attach {
    private const val KEY = "archivo:"
    private const val OPEN = "\n\n⟦archivo "
    /** Cuántas letras de todos los archivos juntos van con el mensaje; el resto se lee con leer_archivo. */
    const val ROOM = 7000

    fun ref(id: String, name: String) = "$KEY$id|" + name.replace('\n', ' ').replace('|', '-')
    fun isFile(s: String) = s.startsWith(KEY)
    /** Algo que no es una imagen: un archivo o una canción. */
    fun isRef(s: String) = isFile(s) || Song.isRef(s)
    fun id(ref: String) = ref.removePrefix(KEY).substringBefore('|')
    fun name(ref: String) = ref.substringAfter('|')

    /** Lo que ve la IA: el mensaje y, abajo, lo que dicen los archivos. */
    fun join(said: String, files: List<Triple<String, String, String>>): String = said + files.joinToString("") { (ref, about, text) ->
        val room = ROOM / files.size; val cut = text.take(room)
        "$OPEN${id(ref)}: ${name(ref)}, $about⟧\n" + cut + if (text.length > room) "\n[Sigue. Van $room de ${text.length} letras: lo demás se lee con leer_archivo.]" else ""
    }
    /** Lo que ve la persona: solo lo que escribió. */
    fun said(text: String) = text.substringBefore(OPEN)
}

/** El nombre de una charla, sacado de lo primero que se dijo. */
object Titles {
    const val EMPTY = "Charla nueva"
    private val LEAD = Regex("^(che|eh|bueno|dale|hola|ada|por favor|porfa|una pregunta|decime|contame|quiero saber|quería saber|necesito que|podés|me podés|podrías)\\b[\\s,.:;]*", RegexOption.IGNORE_CASE)
    fun of(said: String): String {
        var t = Attach.said(said).replace(Regex("\\s+"), " ").trim(' ', '¿', '¡', '.', ',', '"')
        while (true) { val n = t.replace(LEAD, "").trim(' ', '¿', '¡'); if (n == t || n.length < 4) break; t = n }
        if (t.none { it.isLetterOrDigit() }) return EMPTY
        val s = if (t.length <= 38) t else t.take(38).substringBeforeLast(' ').ifEmpty { t.take(38) } + "…"
        return s.trimEnd('?', '!', '.', ',').replaceFirstChar { it.uppercase() }
    }

    /** La charla que se nombra: por título, y si no, por las palabras que comparten. */
    fun <T> pick(all: List<T>, wanted: String, title: (T) -> String): T? {
        val q = Wake.words(wanted).filter { it !in SKIP }; if (q.isEmpty()) return null
        return all.map { c -> c to Wake.words(title(c)).let { w -> q.count { x -> w.any { it == x || x.length > 4 && it.take(5) == x.take(5) } } } }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
    }
    private val SKIP = setOf("la", "el", "de", "del", "charla", "chat", "sobre", "donde", "que", "hablamos", "en", "los", "las", "una", "un", "otra", "otro")

    private val NEW = Regex("(empeza(me|r)?|empecemos|abri(me|r)?|arranca|arranquemos|hace(me)?|crea(me)?|inicia|quiero)? ?(un|una|otra|otro)? ?((charla|chat|conversacion) (nuev[oa]|desde cero|de cero)|nuev[oa] (charla|chat|conversacion))")
    private val GO = Regex("(abri(me)?|volve(mos)?|volvamos|anda|pasa(te)?|cambia(te)?|segui(mos)?|sigamos) (a |en |con )?(la charla|el chat|la conversacion) (de |del |sobre |donde hablamos de )?(.+)")
    /** «Charla nueva» → vacío; «volvé a la charla del viaje» → «viaje»; otra cosa → null. */
    fun order(said: String): String? { val t = Wake.words(said).joinToString(" "); if (NEW.matches(t)) return ""; return GO.matchEntire(t)?.groupValues?.last()?.removePrefix("la ")?.removePrefix("los ")?.takeIf { it.isNotBlank() } }
}

/** Lo que salió mal, para contarlo en un informe. No guarda lo que se habló ni ninguna clave. */
object Faults {
    class Fault(val at: Long, val kind: String, val what: String)
    private const val MAX = 400
    private val SECRET = Regex("(?i)(bearer\\s+\\S+|sk-[\\w-]{8,}|AIza[\\w-]{10,}|AQ\\.[\\w.-]{8,}|gsk_\\w{8,}|nvapi-[\\w-]{8,}|tvly-[\\w-]{8,}|sb_\\w{8,}|eyJ[\\w.-]{16,}|[A-Za-z0-9_-]{32,})")

    /** Sin claves, correos, teléfonos ni lo que estaba entre comillas (nombres, mensajes, búsquedas). */
    fun safe(s: String) = s.replace(SECRET, "[clave]").replace(Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+"), "[correo]").replace(Regex("«[^»]*»|\"[^\"]{3,}\""), "«…»")
        .replace(Regex("https?://([^/\\s]+)\\S*"), "$1").replace(Regex("\\+?\\d[\\d -]{7,}\\d"), "[número]").replace(Regex("\\s+"), " ").trim().take(300)

    fun line(f: Fault) = "${f.at}\t${f.kind.replace('\t', ' ')}\t${safe(f.what)}"
    fun parse(text: String): List<Fault> = text.lines().mapNotNull { l -> val p = l.split('\t'); if (p.size < 3) null else p[0].toLongOrNull()?.let { Fault(it, p[1], p[2]) } }.takeLast(MAX)

    class Group(val kind: String, val what: String, val times: Int, val last: Long)
    fun group(all: List<Fault>): List<Group> = all.filter { it.kind != WISH }.groupBy { it.kind + "|" + it.what }.values.map { g -> Group(g[0].kind, g[0].what, g.size, g.maxOf { it.at }) }.sortedByDescending { it.last }

    const val WISH = "Para mejorar"; const val AI = "Inteligencia artificial"; const val VOICE = "Voz"; const val EAR = "Oído"; const val ACTION = "Acciones"; const val CRASH = "Cierre inesperado"; const val SLOW = "Lentitud"; const val COPY = "Copia y equipos"; const val OTHER = "Otros"

    /** Qué conviene tocar, según lo que se repite. */
    fun advice(all: List<Fault>, days: Int = 7, now: Long = System.currentTimeMillis()): List<String> {
        val l = all.filter { now - it.at < days * 86_400_000L }; fun n(kind: String, vararg has: String) = l.count { f -> f.kind == kind && (has.isEmpty() || has.any { it in f.what }) }
        return listOfNotNull(
            "Se llegó seguido al límite de una inteligencia artificial: conviene conectar otra gratis en Conexiones.".takeIf { n(AI, "RATE", "DAILY") >= 5 },
            "Una clave no funciona: hay que revisarla en Conexiones.".takeIf { n(AI, "AUTH") > 0 },
            "Una cuenta se quedó sin saldo.".takeIf { n(AI, "CREDIT") > 0 },
            "La conexión falló varias veces: conviene probar con otra red.".takeIf { n(AI, "NETWORK") >= 5 },
            "Las respuestas tardan en sonar: sirve bajar el esfuerzo, activar «la más rápida» o elegir una voz rápida.".takeIf { n(SLOW) >= 3 },
            "Me callé sola varias veces: conviene bajar hasta dónde escucho, o apagar «Interrumpirme hablando» si pasa con el parlante fuerte.".takeIf { n(EAR, "Me callé") >= 3 },
            "El micrófono se cortó varias veces: puede haber otra app usándolo.".takeIf { n(EAR, "micrófono") >= 3 },
            "La voz elegida falla: conviene bajarla de nuevo o elegir otra.".takeIf { n(VOICE) >= 3 },
            "La app se cerró sola: este informe ayuda a encontrar por qué.".takeIf { n(CRASH) > 0 },
        )
    }

    fun report(all: List<Fault>, facts: List<Pair<String, String>>, date: (Long) -> String): String = buildString {
        append("# Informe de errores y mejoras\n\nHecho el ${date(System.currentTimeMillis())}. No incluye lo que hablamos ni ninguna clave.\n\n## Cosas a mejorar\n")
        val wish = all.filter { it.kind == WISH }; val tips = advice(all)
        if (wish.isEmpty() && tips.isEmpty()) append("No hay nada anotado por ahora.\n")
        wish.forEach { append("- Pedido el ${date(it.at)}: ${it.what}\n") }; tips.forEach { append("- $it\n") }
        append("\n## Errores\n"); val g = group(all)
        if (g.isEmpty()) append("No hay errores anotados.\n")
        g.groupBy { it.kind }.forEach { (k, v) -> append("\n### $k\n"); v.take(40).forEach { append("- ${it.what.trimEnd('.', ' ')}. ${if (it.times == 1) "Una vez" else "${it.times} veces"}, la última el ${date(it.last)}\n") } }
        append("\n## Teléfono y ajustes\n"); facts.forEach { (a, b) -> append("- $a: $b\n") }
    }
}
