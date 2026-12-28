package app.ada.movil.core

/** Los llamados que la persona le enseña: qué frases valen, cómo se escriben y cuándo son la misma. */
object Calls {
    /** Cuántas veces se repite cada uno. */
    const val TAKES = 4
    /** Con menos que esto no alcanza para reconocerlo. */
    const val ENOUGH = 2

    /** Qué pedirle en cada repetición, para que quede en varios tonos. */
    fun tone(take: Int) = when (take) {
        0 -> "Decilo como te sale siempre, a tu velocidad"; 1 -> "Otra vez, igual de rápido"; 2 -> "Ahora más fuerte, como si estuvieras lejos"; else -> "La última, bajito y apurado"
    }

    private val COMMON = setOf("hola", "bueno", "dale", "gracias", "claro", "perfecto", "mira", "escucha", "perdon", "disculpa", "permiso", "entonces", "despues", "ahora", "buenas", "amor", "hermano", "boludo", "boluda", "mama", "papa", "nada")
    private val SMALL = setOf("que", "como", "me", "te", "se", "la", "el", "lo", "a", "en", "un", "una", "de", "y", "es", "no", "si", "ya", "por", "con", "mi", "tu", "al", "va", "vos", "yo", "eso", "esta", "este", "che", "eh", "bien", "hay", "hace", "son", "ahi", "todo", "nada")

    private fun named(w: List<String>) = w.any(Wake::isName)

    /** Por qué esa frase no sirve de llamado, o null si sirve. */
    fun problem(text: String): String? {
        val w = Wake.words(text)
        return when {
            w.isEmpty() -> "No la agarré bien. Otra vez, un poco más claro."
            w.size > 6 -> "Es muy larga. Que sean pocas palabras, como cuando llamás a alguien."
            Wake.isStop(text) || Wake.isGoodbye(text, true) -> "Esa la uso para callarme o despedirme. Probá con otra."
            named(w) -> null
            // Sin su nombre tiene que ser algo que no se diga todo el tiempo.
            w.size == 1 && (w[0].length < 6 || w[0] in COMMON) || w.all { it in SMALL || it in COMMON } -> "Eso se dice todo el tiempo y me despertaría sola. Sumale mi nombre."
            else -> null
        }
    }

    /** «¿Que onda, hada?» → «Que onda, ADA». */
    fun pretty(text: String): String = Regex("[\\p{L}\\p{N}]+").replace(text.trim().trim('.', ',', '¿', '?', '¡', '!', '…', ' ')) { if (Wake.isName(Wake.plain(it.value))) "ADA" else it.value }
        .replaceFirstChar { it.uppercase() }.take(60)

    private fun close(a: String, b: String) = a == b || Wake.isName(a) && Wake.isName(b) || a.length > 2 && b.length > 2 && (a.take(3) == b.take(3) || a.takeLast(3) == b.takeLast(3))
    /** ¿Es la misma frase, aunque el oído haya escrito alguna palabra distinta? */
    fun same(label: String, text: String) = same(Wake.words(label), Wake.words(text))
    fun same(a: List<String>, b: List<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a.count { x -> b.any { close(x, it) } } * 2 >= a.size && b.count { x -> a.any { close(x, it) } } * 2 >= b.size
    }

    /** «Computadoras, atención» por «computadora, atención»: una letra de más en una frase larga. */
    fun typo(a: List<String>, b: List<String>): Boolean {
        val x = a.joinToString(""); val y = b.joinToString(""); val most = if (a.size > 1 && a.size == b.size) (x.length + 2) / 9 else x.length / 10
        if (most == 0 || kotlin.math.abs(x.length - y.length) > most) return false
        var row = IntArray(y.length + 1) { it }
        for (i in x.indices) { val n = IntArray(y.length + 1); n[0] = i + 1; for (j in y.indices) n[j + 1] = minOf(row[j] + if (x[i] == y[j]) 0 else 1, row[j + 1] + 1, n[j] + 1); row = n }
        return row[y.length] <= most
    }

    /** Lo que se escribe distinto cada vez también vale, si sigue siendo un llamado y no otra cosa. */
    fun phrases(heard: List<Pair<String, String>>): List<List<String>> =
        heard.flatMap { (label, all) -> all.split(OR).map { label to it } }.filter { (label, text) -> problem(text) == null && same(label, text) }.map { Wake.words(it.second) }.distinct()
    /** Separa las distintas formas en que se oyó una misma grabación. */
    const val OR = '|'
    /**
     * Cuando habla rápido el oído escribe cualquier cosa, pero suele ser siempre la misma: si salió en dos grabaciones del mismo
     * llamado, y no es algo que se diga todos los días, también vale. Tiene que ser la frase justa, sin nada más.
     */
    fun mishearings(heard: List<Pair<String, String>>): Set<List<String>> = heard.groupBy { it.first }.filterKeys { it.isNotEmpty() }.values.flatMap { takes ->
        takes.flatMap { (label, all) -> all.split(OR).filter { problem(it) == null && !same(label, it) }.map(Wake::words).distinct() }.groupingBy { it }.eachCount().filter { it.value >= 2 && it.key.size >= 2 }.keys }.toSet()
}
