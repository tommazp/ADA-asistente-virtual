package app.ada.movil.core

/** A quién se le puede pasar un pedido. */
enum class To(val label: String, val pkg: String) {
    DUET("Duet", "com.anthropic.aibo"), CLAUDE("Claude", "com.anthropic.claude"), CODE("Claude Code", "com.anthropic.claude")
}

class Order(val to: To, val text: String)

/** Reconoce «hacé que Duet…», «preguntale a Claude…», «Claude Code, …» sin pasar por ninguna IA. */
object Orders {
    private val CHAMIGO = setOf("chamigo", "chamigos", "chamico", "shamigo", "yamigo", "llamigo", "chamego", "duet", "duett", "duets", "duete", "dued", "dwet", "duwet", "aduet")
    /** Así escribe el oído «Duet» a veces. Son palabras comunes, así que solo cuentan detrás de «que» o «a». */
    private val NEAR = setOf("duel", "due", "dueto", "duer", "duat", "duelo", "dual")
    private val SPLIT = setOf("che amigo", "cha amigo", "cha migo", "ya migo", "sha migo", "che migo", "du et", "duo et", "do et", "du at", "do it", "due et")
    private val CLAUDE = setOf("claude", "claud", "clod", "clode", "clau", "cloud", "clot", "clout")
    private val CODE = setOf("code", "coud", "coude", "cod", "kod", "coul", "cold", "codigo")
    /** Lo único que puede haber antes del nombre para que sea un encargo directo. */
    private val LEAD = setOf(
        "che", "ada", "hada", "dale", "bueno", "ok", "por", "favor", "podes", "podrias", "quiero", "necesito", "que", "a", "al", "le", "me",
        "hace", "haz", "has", "hacer", "haga", "deci", "decile", "decirle", "digas", "dile", "pedi", "pedile", "pedirle", "pidas", "pidele", "pregunta", "preguntale", "preguntarle",
        "preguntes", "manda", "mandale", "mandarle", "avisa", "avisale", "encarga", "encargale", "contale", "un", "mensaje",
    )
    private val ASKING = setOf("pregunta", "preguntale", "preguntarle", "preguntes")
    private val LOOSE = setOf("eso", "esto", "esa", "ese", "aquello", "ahi", "mismo", "anterior")
    private val VERBS = setOf("agende", "agregue", "me", "mande", "ponga", "busque", "anote", "cree", "haga", "revise", "borre", "cambie", "pase", "prepare", "escriba", "conteste", "responda", "lea", "arme", "saque", "cancele", "te")
    private val WORD = Regex("[\\p{L}\\p{N}]+")

    /** null si no es un encargo, o si depende de lo que venían hablando y hay que redactarlo entero. */
    fun parse(text: String): Order? {
        val found = WORD.findAll(text).toList(); val w = found.map { Wake.plain(it.value) }
        for (i in 0 until minOf(w.size, 9)) {
            val pair = if (i + 1 < w.size) "${w[i]} ${w[i + 1]}" else ""
            // «Decile a Claude Code» suele llegar como «de gi a Cloud Code»: el nombre doble alcanza si lo de antes son restos cortos.
            val code = w[i] in CLAUDE && w.getOrNull(i + 1) in CODE
            if (!code && w[i].length <= 3 && w[i] !in LEAD && (1..4).any { k -> w.getOrNull(i + k) in CLAUDE && w.getOrNull(i + k + 1) in CODE && w.getOrNull(i + k + 2) == "que" && w.subList(i, i + k).all { it.length <= 3 && it != "no" } }) continue
            val (to, n) = when {
                w[i] in CHAMIGO -> To.DUET to 1
                w[i] in NEAR && i > 1 && w[i - 1] in setOf("que", "a") && w.getOrNull(i + 1) in setOf("que", "si") + VERBS -> To.DUET to 1
                pair in SPLIT && (i > 0 && w[i - 1] in setOf("que", "a")) -> To.DUET to 2
                w[i] in CLAUDE && w.getOrNull(i + 1).let { it in CHAMIGO || it in NEAR } -> To.DUET to 2
                w[i] in CLAUDE && w.getOrNull(i + 1) in CODE -> To.CODE to 2
                w[i] in CLAUDE && (w[i].startsWith("cla") || i > 0 && w[i - 1] in setOf("que", "a")) -> To.CLAUDE to 1
                w[i] in LEAD -> continue
                else -> return null
            }
            var from = i + n
            if (w.getOrNull(from) == "por" && w.getOrNull(from + 1) == "favor") from += 2
            if (w.getOrNull(from) == "para" && w.getOrNull(from + 1) == "que") from += 2
            else if (w.getOrNull(from) == "que" && Regex("(?i)que").matches(found[from].value)) from++
            val asks = w.subList(0, i).any { it in ASKING }
            if (asks && w.getOrNull(from) == "si") from++
            if (from >= w.size) return null
            val rest = w.subList(from, w.size)
            // «agendalo», «mandale eso»: Duet no sabe de qué se habla; que lo redacte la IA con la charla a la vista.
            if (rest.any { it in LOOSE } || rest[0] in setOf("lo", "la", "los", "las") || Regex(".{3,}[aei]l[oa]s?").matches(rest[0])) return null
            // «Claude es bueno para…» habla de Claude, no le habla a Claude.
            if (i == 0 && (rest[0] in setOf("es", "esta", "era", "fue", "tiene", "puede", "no", "me", "y", "dijo", "hizo") || to == To.CLAUDE && !Regex("^\\s*[,:.]").containsMatchIn(text.substring(found[i + n - 1].range.last + 1)))) return null
            val said = text.substring(found[from].range.first).trim()
            // El signo de apertura queda antes de la primera palabra.
            val open = text.substring(found[from - 1].range.last + 1, found[from].range.first).filter { it == '¿' || it == '¡' }
            return Order(to, open + said.replaceFirstChar { it.uppercase() })
        }
        return null
    }

    private val YES = setOf("si", "dale", "claro", "ok", "okay", "obvio", "seguro", "confirmo", "confirmado", "hacelo", "mandalo", "mandaselo", "aceptar", "acepto", "correcto", "exacto", "adelante", "perfecto", "listo", "bueno", "sip", "sii", "permitir", "autorizo")
    private val NO = setOf("no", "nop", "cancela", "cancelar", "cancelalo", "para", "espera", "nunca", "dejalo", "deja", "rechazar", "todavia", "mejor")
    /** true, false o null si no quedó claro. Ante la duda entre las dos, es que no. */
    fun yes(text: String): Boolean? {
        val w = Wake.words(text); if (w.isEmpty() || w.size > 8) return null
        if (w.any { it in NO }) return false
        return if (w.any { it in YES }) true else null
    }
    /** Solo si no agrega nada más: «sí, pero a las cinco» no es un sí para tocar un botón. */
    fun plainYes(text: String): Boolean? = yes(text)?.takeIf { Wake.words(text).all { w -> w in YES || w in NO || w in setOf("que", "decile", "dile", "por", "favor", "ada", "gracias", "a", "chamigo", "duet", "muchas") } }
    fun names(text: String, to: To): Boolean { val w = Wake.words(text); return if (to == To.DUET) w.any { it in CHAMIGO } || SPLIT.any { it in w.joinToString(" ") } else w.any { it in CLAUDE } || to == To.CODE && "programa" in w.joinToString(" ") }
    fun always(text: String) = "siempre" in Wake.words(text)

    fun isQuestion(text: String) = '?' in text || Regex("confirm|aprob|autoriz|permiso|queres que|quieres que|decime si|avisame si|necesito que me|approve|should i|would you like").containsMatchIn(Wake.plain(text))
}
