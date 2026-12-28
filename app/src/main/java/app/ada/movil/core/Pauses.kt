package app.ada.movil.core

/**
 * Empareja las pausas de la voz: las cortas quedan igual y las largas se achican,
 * así no se frena en cada coma ni en cada punto. Un punto sigue durando más que una coma.
 * Recibe PCM de 16 bits a medida que llega; el silencio sigue contando de una frase a la otra.
 */
class Pauses(rate: Int) {
    private val frame = rate / 100 * 2
    private var rest = ByteArray(0)
    private var quiet = 0; private var kept = 0; private var started = false
    /** Lo último que se sacó: va antes de que vuelva la voz, para no comerle el principio a la palabra. */
    private val held = ArrayDeque<ByteArray>()

    fun push(b: ByteArray): ByteArray {
        val all = rest + b; val out = java.io.ByteArrayOutputStream(all.size); var i = 0
        while (i + frame <= all.size) { one(all.copyOfRange(i, i + frame), out); i += frame }
        rest = all.copyOfRange(i, all.size)
        return out.toByteArray()
    }

    private fun one(f: ByteArray, out: java.io.ByteArrayOutputStream) {
        if (loud(f)) {
            held.forEach(out::write); held.clear()
            quiet = 0; kept = 0; started = true; out.write(f); return
        }
        quiet++
        if (kept < target(quiet)) { kept++; out.write(f) } else { held.addLast(f); if (held.size > LEAD) held.removeFirst() }
    }

    /** Cuántos centésimos quedan de una pausa de [n]. */
    private fun target(n: Int): Int = when { !started -> 0; n <= SHORT -> n; else -> minOf(LONGEST, SHORT + (n - SHORT) * 3 / 10) }

    private fun loud(f: ByteArray): Boolean {
        for (i in 0 until f.size - 1 step 2) if (kotlin.math.abs((f[i].toInt() and 255) or (f[i + 1].toInt() shl 8)) >= FLOOR) return true
        return false
    }

    private companion object { const val FLOOR = 300; const val SHORT = 9; const val LONGEST = 21; const val LEAD = 3 }
}
