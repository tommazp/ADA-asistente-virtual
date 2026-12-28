package app.ada.movil.core

import java.text.Normalizer

/** Decide, a partir de lo que se transcribió, si estaban llamando a ADA. */
object Wake {
    /** [command] es lo que se dijo después del nombre; vacío si solo la llamaron. */
    data class Hit(val command: String)

    private val NAMES = setOf("ada", "hada", "adda", "ahda", "adah")
    private val NEAR = setOf("ara", "ala", "ava", "eda", "hala", "alla", "dada", "nada", "cada", "aba", "hda", "ah")
    private val ARTICLES = setOf("el", "un", "la", "una", "del", "al", "las", "los")
    private val FUSED = Regex("(che|chi|ey|ei|eu|hey|oye|toye|hola|ola|dale|buenas)h?ada")
    private val OPENERS = setOf(
        "che", "chi", "she", "ey", "ei", "hey", "eh", "oye", "oi", "oime", "hola", "ola", "buenas", "buen", "buenos",
        "dale", "cuchame", "escuchame", "escuchadme", "cuchadme", "escucha", "atendeme", "mira", "veni", "despertate",
        "eu", "ea", "opa", "amiga", "disculpa", "perdon", "ok", "okay", "bueno", "epa", "holis", "vos",
        // «Qué onda, ADA», «¿cómo andás, ADA?», «ADA, ¿estás ahí?»…
        "onda", "tal", "andas", "haces", "aloha", "alo", "holaa", "wena", "despierta", "levantate", "prendete", "activate", "aparece", "contestame",
        "respondeme", "hablame", "ayudame", "necesito", "querida", "genia", "reina", "maestra", "crack", "oiga", "psst", "pst", "wacha", "guacha", "tardes", "dias",
    )
    /** Lo que acompaña a un llamado sin serlo: «qué» onda, «cómo» andás, «a ver». */
    private val FILLERS = setOf("que", "como", "a", "ver", "aver", "muy", "estas", "ahi", "te", "mi", "hay", "va", "todo", "bien", "buena", "dia", "noches", "una", "cosa", "che")

    fun isName(word: String) = word in NAMES

    /** Las frases que la persona le enseñó, en palabras. */
    @Volatile var taught: List<List<String>> = emptyList()
    /** Cómo le escribe mal el oído esos mismos llamados, siempre igual. */
    @Volatile var misheard: Set<List<String>> = emptySet()
    /** ¿Dijo una de las enseñadas, y nada más? */
    fun learned(text: String): Boolean = (taught.isNotEmpty() || misheard.isNotEmpty()) && words(text).let { w -> w in taught || w in misheard || taught.any { Calls.typo(it, w) } }
    /** Se parece a uno enseñado: solo cuenta si además suena como las grabaciones. */
    fun resembles(text: String): Boolean = taught.any { Calls.same(it, words(text)) }

    /** Como [detect], y además entiende los llamados enseñados aunque no la nombren. Solo cuando está esperando que la llamen. */
    fun called(text: String): Hit? {
        detect(text)?.let { return it }
        if (taught.isEmpty() && misheard.isEmpty()) return null
        val found = WORD.findAll(text).toList(); val w = found.map { plain(it.value) }
        if (learned(text)) return Hit("")
        // «Eh, computadora atención»: lo que va adelante no dice nada.
        val lead = w.takeWhile { it in OPENERS || it in FILLERS }.size
        for (k in 1..minOf(lead, w.size - 2, 3)) { val r = w.drop(k); if (r in taught || r in misheard) return Hit("") }
        // Con un pedido pegado hace falta que el llamado sea largo: «qué onda con eso» lo dice cualquiera.
        val t = taught.filter { it.size >= 3 && w.size > it.size && w.subList(0, it.size) == it }.maxByOrNull { it.size } ?: return null
        return Hit(text.substring(found[t.size - 1].range.last + 1).trimStart(' ', ',', '.', ':', ';', '-', '…', '!', '?').trim())
    }
    private val STOP = setOf(
        "para", "basta", "callate", "silencio", "stop", "cortala", "listo", "suficiente", "para para", "ya esta",
        "para ada", "basta ada", "callate ada", "silencio ada", "para hada", "basta hada", "callate hada",
    )
    private val BYE = setOf(
        "nada", "nada nada", "nada mas", "gracias", "muchas gracias", "listo", "listo gracias", "no gracias",
        "nada gracias", "chau", "chau ada", "gracias ada", "eso es todo", "no nada", "dale gracias",
    )
    private val WORD = Regex("[\\p{L}\\p{N}]+")

    fun plain(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    fun words(s: String): List<String> = WORD.findAll(plain(s)).map { it.value }.toList()

    fun detect(text: String): Hit? {
        val found = WORD.findAll(text).toList()
        val w = found.map { plain(it.value) }
        for (i in 0 until minOf(7, w.size)) {
            // «Che, qué onda, cómo andás, ADA»: un llamado largo, siempre que hasta ahí sea todo saludo.
            if (i >= 4 && (w.subList(0, i).any { it !in OPENERS && it !in FILLERS } || w.subList(0, i).none { it in OPENERS })) return null
            val fused = FUSED.matches(w[i])
            // "Che, Ada" dicho rápido a veces se transcribe "Che. Ah."
            val swallowed = i == 1 && w[0] == "che" && w[1] == "ah"
            if (w[i] !in NAMES && !fused && !swallowed) continue
            val last = i == w.lastIndex
            if (!fused && i > 0) {
                // "el hada…" es un cuento, no una llamada; "El Ada" a secas es un "Ey, Ada" mal oído.
                if (w[i - 1] in ARTICLES && !(last && i == 1 && w[0] == "el" && w[1] == "ada")) return null
                // Cualquier frase corta que termine en su nombre la llama; si sigue hablando,
                // hace falta que empiece como un llamado.
                if (!last && w.subList(0, i).none { it in OPENERS }) return null
            }
            // «Chau, ADA», «muchas gracias, ADA»: la nombra para despedirse, no para llamarla.
            if (last && i > 0 && (isStop(text) || isGoodbye(text, true))) return Hit(text.substring(0, found[i].range.first).trim(' ', ',', '.', '!'))
            return Hit(text.substring(found[i].range.last + 1).trimStart(' ', ',', '.', ':', ';', '-', '…', '!', '?').trim())
        }
        return null
    }

    /** Solo el llamado, sin nada más: «Ada», «Che, Ada», «Eu, Ada». */
    fun summons(text: String): Boolean {
        if (learned(text)) return true
        if (detect(text)?.command?.none { it.isLetterOrDigit() } != true) return false
        val w = words(text).dropLast(1); return w.all { it in OPENERS || it in NAMES || it in FILLERS } && (w.isEmpty() || w.any { it in OPENERS || it in NAMES })
    }

    /** Lo que dijo la persona, sin el saludo de ADA que se haya colado adelante. */
    fun afterEcho(heard: String, spoken: String): String {
        val found = WORD.findAll(heard).toList(); val s = words(spoken)
        if (found.isEmpty() || s.isEmpty()) return heard
        fun own(m: MatchResult) = plain(m.value).let { w -> s.any { it == w || w.length > 2 && it.length > 2 && it.take(3) == w.take(3) } }
        if (found.count(::own) >= found.size * 0.6) return ""
        val k = found.takeWhile(::own).size
        return if (k >= minOf(2, s.size)) heard.substring(found[k - 1].range.last + 1).trimStart(' ', ',', '.', '!', '?') else heard
    }

    /** Las palabras que se oyeron y que ella no está diciendo: si hay varias, le están hablando encima. */
    private fun near(a: String, b: String) = a == b || a.length > 2 && b.length > 2 && a.take(3) == b.take(3) || a.length > 3 && b.length > 3 && a.takeLast(4) == b.takeLast(4)
    /** Qué parte de lo oído aparece, seguida y en el mismo orden, en lo que ella estaba diciendo: 1 es puro eco. Las palabras cortitas están en cualquier frase, así que pesan poco. */
    fun weight(w: String) = if (w.length <= 3) 0.25 else 1.0
    fun echoShare(heard: String, spoken: String): Double {
        val h = words(heard); val s = words(spoken); if (h.isEmpty() || s.isEmpty()) return 0.0
        val wide = h.size + h.size / 2 + 1; var best = 0.0
        for (from in 0..maxOf(0, s.size - wide)) {
            val w = s.subList(from, minOf(s.size, from + wide)); var row = DoubleArray(w.size + 1)
            for (x in h) { val n = DoubleArray(w.size + 1); for (j in w.indices) n[j + 1] = if (near(x, w[j])) row[j] + weight(x) else maxOf(row[j + 1], n[j]); row = n }
            best = maxOf(best, row[w.size])
        }
        return best / h.sumOf(::weight)
    }

    private val NODS = setOf("si", "aja", "ah", "aha", "mm", "mmm", "mhm", "hm", "claro", "ok", "okay", "dale", "bien", "bueno", "perfecto", "genial", "buenisimo", "barbaro", "obvio", "exacto", "tal", "cual", "ya", "sisi", "eh", "uh", "oh", "wow", "uy", "mira", "vos", "jaja", "ja", "jajaja", "entiendo", "re", "entendi")
    /** «Ajá», «sí, claro»: la persona acompaña lo que ella dice, no la quiere cortar. */
    fun nods(text: String): Boolean { val w = words(text); return w.isNotEmpty() && w.size <= 4 && w.all { it in NODS } }
    private val BREAKS = setOf("espera", "esperame", "perdon", "perdona", "momento", "aguanta", "pero", "no", "pero no", "no no", "un momento", "un segundo", "para un poco", "que", "como", "ey", "eu", "che")
    private val HUSH = Regex("[a-z]{0,2}a?(ll|y|ly)ates?")
    /** «Callate» dicho encima de su voz suele llegar mordido: «cayates», «tayate». Solo vale mientras habla. */
    fun hushes(text: String) = words(text).let { w -> w.size in 1..2 && w.any { it.length in 5..8 && HUSH.matches(it) } }
    /** Una o dos palabras que alcanzan para pedir la palabra. */
    fun breaks(text: String) = words(text).joinToString(" ") in BREAKS

    fun fresh(heard: String, spoken: String): List<String> {
        val s = words(spoken)
        return words(heard).filter { w -> s.none { it == w || w.length > 2 && it.length > 2 && it.take(3) == w.take(3) || w.length > 3 && it.length > 3 && it.takeLast(4) == w.takeLast(4) } }
    }

    /** Algo parecido a su nombre: solo cuenta si además la voz se parece a la grabada. */
    fun almost(text: String): Boolean = words(text).take(4).any { it in NEAR || it in NAMES || FUSED.matches(it) }

    /** «Gracias, bye bye», «listo, chau»: null si no se despide; si no, lo que pidió antes de despedirse. */
    fun leaving(text: String): String? = Bye.leaving(text)

    fun isStop(text: String) = words(text).joinToString(" ") in STOP
    /** [mid]: ya venían charlando, así que «buenas noches» no es un saludo de llegada. */
    fun isGoodbye(text: String, mid: Boolean = false) = words(text).joinToString(" ") in BYE || leaving(text) == "" || Bye.thanks(text) || mid && Bye.night(text)

    /** ¿El micrófono está oyendo a la propia ADA por el parlante? */
    fun isEcho(heard: String, spoken: String): Boolean {
        val h = words(heard)
        if (h.isEmpty() || spoken.isEmpty()) return false
        val s = words(spoken).toSet()
        return h.count { it in s } >= h.size * 0.6
    }
}
