package app.ada.movil.core

/** Lo que ADA contesta sin tener que pensarlo. */
object Phrases {
    fun greetings(name: String): List<String> {
        val n = name.trim()
        val c = if (n.isEmpty()) "" else ", $n"
        return listOf("Decime$c.", "¿Qué onda$c? ¿Qué necesitás?", "Te escucho$c.", "Acá estoy$c. ¿Qué hacemos?", "¿Qué hacés$c? Contame.", "Epa$c, ¿en qué andamos?", "Dale$c, tirame.", "Presente$c. ¿Qué precisás?", "¿Sí$c? Soy toda oídos.", "¿Todo bien$c? Decime.")
    }

    fun byes(name: String): List<String> { val c = name.trim().let { if (it.isEmpty()) "" else ", $it" }; return listOf("Bye bye$c.", "Chau$c, nos vemos.", "Dale$c, acá voy a estar.") }
    /** Escuchó el pedido con el teléfono bloqueado: dice que sí, y qué falta. */
    fun locked(name: String): List<String> { val c = name.trim().let { if (it.isEmpty()) "" else ", $it" }
        return listOf("Dale$c, pero primero desbloqueá el celu.", "Bueno, de una. Antes desbloqueá el celular$c.", "Lo tengo. Desbloqueame el celu y arranco.", "Dale, ya te ayudo con eso. Primero desbloqueá el celular$c.", "Ya te escuché$c. Desbloqueá el celu y seguimos.") }

    const val SENT = "Listo, ya se lo mandé a Duet."
    /** Lo que dice siempre igual: queda guardado y suena sin esperar. */
    fun fixed(name: String) = greetings(name) + byes(name) + locked(name) + SENT

    /** Solo cuando de verdad va a tardar: está buscando algo o lo piensa hace rato. Quedan guardadas, así suenan al instante. */
    val WAITING = listOf("Esperame un chiquito.", "Esperá un tantito.", "Esperame, ya te digo.", "Pará un toque.", "Bancame un toque.", "Aguantame un cachito.",
        "Dame un toque, que lo busco.", "Ahí me fijo, bancame.", "Un segundito, ya te averiguo.", "Pará que me fijo.", "Aguantá, que ya lo tengo.", "Dame un ratito y te digo.")

    fun next(options: List<String>, last: String?): String = options.filter { it != last }.ifEmpty { options }.random()

    private val OPENING = Regex("^[¡¿]?\\s*(?:(?:m+h*m+|eh+|a ver|aver|dejame ver|veamos|bueno,? a ver)(?:[,.…:!]+\\s*|\\s*\\n\\s*))+", RegexOption.IGNORE_CASE)
    /** «A ver, mañana llueve» → «Mañana llueve»: va derecho a la respuesta. */
    fun direct(s: String): String { val m = OPENING.find(s) ?: return s; val i = m.range.last + 1; val k = s.substring(i).indexOfFirst { it.isLetter() }; return if (k < 0) s.substring(i) else s.substring(i).replaceRange(k, k + 1, s[i + k].uppercase()) }
}

/** De a cuánto se corta la respuesta para decirla, en letras: el primer tramo, el segundo y los demás. */
class Bites(val first: Int = 12, val second: Int = 60, val rest: Int = 140)

/** Corta la respuesta en frases a medida que llega, para empezar a hablar enseguida. */
class SentenceCutter(private val bites: Bites = Bites(), private val emit: (String) -> Unit) {
    private val buf = StringBuilder()
    /** Cuántos tramos van desde el último corte obligado. */
    private var count = 0

    /** Lo que va entre ``` es código o un dibujo de letras: se ve, pero no se lee en voz alta. */
    private val wait = StringBuilder(); private var code = false
    private fun sift(text: String) {
        wait.append(text)
        while (true) { val i = wait.indexOf("```"); if (i < 0) break; if (!code) buf.append(wait, 0, i).append('\n'); code = !code; wait.delete(0, i + 3) }
        val keep = wait.takeLast(2).takeLastWhile { it == '`' }.length; if (!code) buf.append(wait, 0, wait.length - keep); wait.delete(0, wait.length - keep)
    }

    fun push(text: String) {
        sift(text)
        while (true) {
            val i = cut() ?: return
            flushTo(i)
        }
    }

    fun end() { if (!code) buf.append(wait); wait.clear(); code = false; flushTo(buf.length); count = 0 }

    /** El primer tramo sale enseguida; los demás se juntan, porque de corrido suenan más naturales. */
    private fun enough() = when (count) { 0 -> bites.first; 1 -> bites.second; else -> bites.rest }

    private fun cut(): Int? {
        // Hasta no saber si arranca con un «a ver», no larga nada.
        if (count == 0 && buf.length < 14) return null
        for (i in 0 until buf.length - 1) {
            val c = buf[i]
            // Los renglones cortos de una lista van juntos: cada tramo suelto es una pausa.
            if (c == '\n' && i >= enough()) return i + 1
            if (c in ".!?…" && buf[i + 1].isWhitespace() && i >= enough() && !abbreviation(i)) return i + 1
        }
        // Si la frase es muy larga, sigue en la coma: esperar al punto dejaría un silencio.
        val far = if (count == 0) maxOf(60, enough()) else maxOf(200, enough() + 60)
        for (i in far until buf.length - 1) if (buf[i] in ",;:" && buf[i + 1].isWhitespace()) return i + 1
        return null
    }

    private fun abbreviation(i: Int): Boolean {
        val w = buf.substring(0, i).takeLastWhile { it.isLetter() }.lowercase()
        return buf[i] == '.' && w in setOf("sr", "sra", "dr", "dra", "ej", "av", "aprox", "etc", "núm", "p", "a", "m", "ee", "uu", "vs", "lic", "ing", "prof", "gral", "pág", "tel", "art", "cap", "min", "máx")
    }

    private fun flushTo(i: Int) {
        val raw = join(buf.substring(0, i)); buf.delete(0, i); val s = clean(if (count == 0) Phrases.direct(raw) else raw)
        if (s.any { it.isLetterOrDigit() }) { count++; emit(spoken(s)) }
    }

    /** Los renglones se leen seguidos, cada uno con su punto. */
    private fun join(s: String) = if ('\n' !in s.trim()) s else s.split('\n').map { clean(it) }.filter { x -> x.any { it.isLetterOrDigit() } }.joinToString(" ") { if (it.last() in ".!?…,;:") it else "$it." }

    companion object {
        /** Los signos que frenan la voz de más se cambian por una coma. */
        fun spoken(s: String) = s.replace(Regex("\\s*[;—–]\\s*|\\s+-\\s+"), ", ").replace(Regex("\\s*\\(([^)]*)\\)"), ", $1,")
            .replace(Regex("(\\.\\.\\.|…)(?=\\s)"), ",").replace(Regex(",\\s*(?=[,.!?])"), "").trim(' ', ',').let { if (s.trimEnd().endsWith(",") || s.trimEnd().endsWith(";")) "$it," else it }

        private val STAMP = Regex("^\\s*\\[[^\\]\\n]{4,90}\\d{1,2}:\\d{2}[^\\]\\n]{0,50}]\\s*")
        /** A veces la IA copia la fecha que llega adelante de cada mensaje. */
        fun unstamp(s: String) = s.replace(STAMP, "").replace(CUT, "")
        /** Va al final de lo que se llegó a oír cuando la cortan. */
        const val CUT_MARK = "[acá me interrumpió]"
        private val CUT = Regex("\\s*\\[acá me interrumpi[^\\]]*]?")
        private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}\\x{200D}\\x{E0020}-\\x{E007F}]+")
        private fun bare(s: String) = unstamp(s).replace(EMOJI, "").replace(Regex(" +(?=[,.!?])"), "")

        /** Saca lo que se lee bien en pantalla pero suena mal en voz alta. */
        fun clean(s: String) = bare(s.replace(Regex("```[\\s\\S]*?(```|$)"), " "))
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("(https?://|www\\.)\\S+"), "")
            .replace(Regex("(?m)^\\s*(#{1,6}|[-*•]|\\d+\\.)\\s+"), "")
            .replace(Regex("[*_`#]+"), "")
            .replace(Regex("\\s+"), " ").trim()
    }
}
