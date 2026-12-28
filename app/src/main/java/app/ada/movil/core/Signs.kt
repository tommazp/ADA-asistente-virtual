package app.ada.movil.core

/**
 * Lo que ADA dice con palabras se muestra con símbolos: «96 por ciento» es 96%, «23 grados» es 23° y «2 más 2» es 2 + 2.
 * Es solo para la vista: la voz sigue leyendo el texto original.
 */
object Signs {
    private val small = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve",
        "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro", "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve").withIndex().associate { it.value to it.index } + mapOf("un" to 1, "veintiún" to 21)
    private val tens = mapOf("treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90)
    private const val DIGITS = "\\d+(?:[.,]\\d+)*"
    private val WORDS = "(?:" + tens.keys.joinToString("|") + ")(?: y (?:un|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve))?|cien|" + small.keys.sortedByDescending { it.length }.joinToString("|")
    private val ANY = "(?:$DIGITS|$WORDS)"
    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private const val START = "(?<![\\p{L}\\d.,])"; private const val END = "(?![\\p{L}\\d])"

    /** El número en cifras. */
    private fun digits(w: String): String { val s = w.lowercase(); if (s[0].isDigit()) return w; if (s == "cien") return "100"; small[s]?.let { return "$it" }
        val p = s.split(" y "); return "${tens.getValue(p[0]) + (p.getOrNull(1)?.let { small.getValue(it) } ?: 0)}" }

    private val COMMA = rx("$START(\\d+) coma (\\d+)$END")
    private val PERCENT = rx("$START($ANY) por ?ciento$END")
    private val BELOW = rx("$START($ANY) grados(?: cent[ií]grados| celsius)? bajo cero$END")
    private val DEGREES = rx("$START($ANY) grados?(?: (cent[ií]grados|celsius|fahrenheit))?$END(?! de (?:libertad|separaci[oó]n))")
    private val RANGE = rx("$START(\\d+) de (m[ií]nima|m[aá]xima)$END")
    // «Las 5 menos 10» es una hora, no una resta.
    private const val HOUR = "(?<!\\blas )(?<!\\bla )"
    private val MATH = rx("$START$HOUR($ANY)([%°]?) (más|menos|dividido(?: por| en| entre)?) (?=($ANY)[%°]?$END)")
    private val TIMES = rx("$START($DIGITS)([%°]?) (?:multiplicado )?por (?=$DIGITS[%°]?$END)")
    private val RIGHT = rx("(?<=[+−×÷] )($WORDS)$END")
    private val EQUALS = rx("(?<=[+−×÷] )($DIGITS[%°]?) (?:es igual a|igual a|es|son|da|dan) ($ANY)$END(?! menos| más)")
    private val MINUS = rx("(?<!\\b(?:al|lo|o|de) )(?<![\\p{L}\\d°%])menos (?=\\d+(?:,\\d+)?°)")
    private val SQUARE = rx("(?<=\\d) (?:elevado )?al (cuadrado|cubo)$END"); private val ROOT = rx("\\bra[ií]z cuadrada de (?=\\d)")
    private val MONEY = rx("$START($DIGITS(?: mil| mill[oó]n| millones)?)(?: de)? (pesos|d[oó]lares|euros)$END(?! (?:mexican|chilen|uruguay|colomb|domini|cuban|canad|austral))")
    private val UNITS = listOf("kil[oó]metros? por hora" to "km/h", "metros? por segundo" to "m/s", "kil[oó]metros? cuadrados?" to "km²", "metros? cuadrados?" to "m²", "metros? c[uú]bicos?" to "m³", "kil[oó]metros?" to "km", "cent[ií]metros?" to "cm", "mil[ií]metros?" to "mm", "kilogramos?" to "kg", "mililitros?" to "ml", "miligramos?" to "mg")
        .map { (w, s) -> rx("(?<=\\d) $w$END") to " $s" }
    /** Código y direcciones: ahí no se toca nada. */
    private val KEEP = Regex("`[^`]*`|https?://\\S+")

    fun show(t: String): String {
        if (t.isBlank()) return t
        val out = StringBuilder(); var at = 0
        for (m in KEEP.findAll(t)) { out.append(change(t.substring(at, m.range.first))).append(m.value); at = m.range.last + 1 }
        return out.append(change(t.substring(at))).toString()
    }

    private fun change(t: String): String {
        var s = COMMA.replace(t) { "${it.groupValues[1]},${it.groupValues[2]}" }
        s = PERCENT.replace(s) { digits(it.groupValues[1]) + "%" }
        s = BELOW.replace(s) { "−" + digits(it.groupValues[1]) + "°" }
        s = DEGREES.replace(s) { digits(it.groupValues[1]) + if (it.groupValues[2].startsWith("f", true)) " °F" else "°" }
        s = RANGE.replace(s) { "${it.groupValues[1]}° de ${it.groupValues[2]}" }
        s = MATH.replace(s) { val g = it.groupValues; digits(g[1]) + g[2] + when (g[3].lowercase().take(3)) { "más" -> " + "; "men" -> " − "; else -> " ÷ " } }
        s = TIMES.replace(s) { it.groupValues[1] + it.groupValues[2] + " × " }
        s = RIGHT.replace(s) { digits(it.groupValues[1]) }
        s = EQUALS.replace(s) { "${it.groupValues[1]} = ${digits(it.groupValues[2])}" }
        s = MINUS.replace(s, "−"); s = SQUARE.replace(s) { if (it.groupValues[1].equals("cubo", true)) "³" else "²" }; s = ROOT.replace(s, "√")
        s = MONEY.replace(s) { val n = it.groupValues[1]; when (it.groupValues[2].lowercase()[0]) { 'p' -> "$$n"; 'd' -> "US$ $n"; else -> "$n €" } }
        for ((r, w) in UNITS) s = r.replace(s, w)
        return s
    }
}
