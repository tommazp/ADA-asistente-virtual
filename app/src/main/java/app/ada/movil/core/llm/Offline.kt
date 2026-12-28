package app.ada.movil.core.llm

import app.ada.movil.core.Fast
import app.ada.movil.core.Tools
import app.ada.movil.core.Wake
import org.json.JSONObject

/** Órdenes simples que ADA cumple sola cuando ninguna IA puede contestar. */
object Offline {
    /** null si no es una de las que entiende. [clock] y [date]: la hora y el día ya dichos en palabras. */
    fun answer(text: String, tools: Tools, clock: () -> String, date: () -> String): String? {
        val w = Fast.fix(Wake.words(text)); val t = w.joinToString(" ")
        // Con más de un pedido junto o una frase larga, mejor no adivinar.
        if (w.size > 12 || "no" in w || "manana" in w) return null
        fun run(name: String, vararg data: Pair<String, Any>) = try { tools.run(name, JSONObject().apply { data.forEach { put(it.first, it.second) } }) } catch (e: IllegalArgumentException) { e.message ?: "No pude hacerlo." }
        return when {
            Regex("que hora (es|son)|(decime|dame) la hora").containsMatchIn(t) -> clock()
            Regex("que (dia|fecha) es|a cuanto estamos").containsMatchIn(t) -> date()
            "volumen" in w || Regex("^(subi|baja|subilo|bajalo)$").matches(t) -> {
                val now = { Regex("Volumen (\\d+)").find(run("estado_del_telefono"))?.groupValues?.get(1)?.toInt() ?: 50 }
                val n = number(w)
                val to = when {
                    w.any { it in setOf("maximo", "tope", "todo") } -> 100
                    w.any { it in setOf("saca", "silencia", "minimo", "cero") } -> 0
                    n != null -> n
                    w.any { it.startsWith("sub") || it.startsWith("aument") } -> now() + 20
                    w.any { it.startsWith("baj") } -> now() - 20
                    else -> return null
                }
                run("volumen", "porcentaje" to to.coerceIn(0, 100))
            }
            "linterna" in w || "luz" in w && "celular" in w -> when {
                w.any { it.startsWith("apag") || it == "saca" } -> run("linterna", "encendida" to false)
                w.any { it.startsWith("pren") || it.startsWith("encen") || it == "pone" } -> run("linterna", "encendida" to true)
                else -> null
            }
            "bateria" in w -> run("estado_del_telefono").substringBefore(". Volumen") + "."
            ("temporizador" in w || "timer" in w) -> {
                val n = number(w) ?: if (w.any { it == "media" }) null else return null
                val unit = when { w.any { it.startsWith("hora") } -> 3600; w.any { it.startsWith("minuto") } -> 60; w.any { it.startsWith("segundo") } -> 1; else -> return null }
                run("poner_temporizador", "segundos" to if (n == null) unit / 2 else n * unit)
            }
            "musica" in w || "cancion" in w || "tema" in w -> when {
                w.any { it.startsWith("paus") || it.startsWith("para") || it.startsWith("cort") } -> run("musica", "accion" to "pausar")
                w.any { it.startsWith("siguiente") || it.startsWith("proxim") || it.startsWith("pasa") } -> run("musica", "accion" to "siguiente")
                w.any { it.startsWith("anterior") } -> run("musica", "accion" to "anterior")
                w.any { it.startsWith("segui") || it.startsWith("reanud") || it == "dale" } -> run("musica", "accion" to "reproducir")
                else -> null
            }
            else -> null
        }
    }

    private val QUICK = listOf(
        "que hora (es|son)", "(decime|dame) la hora", "que (dia|fecha) es( hoy)?", "a cuanto estamos",
        "(subi|baja|subime|bajame|pone|poneme)( el)? volumen( (a|al|en))?( \\w+)?( por ciento)?", "volumen( (a|al|en))? \\w+( por ciento)?",
        "(prende|prendeme|apaga|apagame|encende)( a)?( la)? linterna", "cuanta bateria (tengo|queda|me queda|tiene)( el celular)?",
        "(pausa|para|corta|frena)( la)? musica", "(pasa|siguiente|proxima)( la| de)?( siguiente)? (cancion|tema)",
        "(pone|poneme)( un)? (temporizador|timer) (de|por|en) \\w+( y \\w+)? (segundos|minutos?|horas?)",
    ).joinToString("|", "^((che|ada|por favor) )*(", ")( por favor)?$").let(::Regex)
    /** Órdenes cortas y sin dudas: las hace al instante, sin preguntarle a ninguna IA. */
    fun isQuick(text: String) = QUICK.matches(Fast.fix(Wake.words(text)).joinToString(" "))

    private val UNITS = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince",
        "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve")
    private val TENS = mapOf("treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90, "cien" to 100)

    /** «treinta y cinco», «35». El reconocedor escribe los números con letras. */
    internal fun number(w: List<String>): Int? {
        for (i in w.indices) {
            w[i].toIntOrNull()?.let { return it }
            val u = if (w[i] == "un" || w[i] == "una") if (w.getOrNull(i + 1)?.let { it.startsWith("minuto") || it.startsWith("hora") } == true) 1 else -1 else UNITS.indexOf(w[i])
            if (u >= 0) return u
            TENS[w[i]]?.let { t -> return t + if (w.getOrNull(i + 1) == "y") UNITS.indexOf(w.getOrElse(i + 2) { "" }).takeIf { it in 1..9 } ?: 0 else 0 }
        }
        return null
    }
}
