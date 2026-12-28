package app.ada.movil.core

/**
 * Los colores de ADA. El principal se elige; cada función tiene además el suyo.
 * [main]: lo encendido. [deep]: la otra punta del degradé. [glow]: el centro de las luces.
 */
class Tint(val id: String, val label: String, val main: Int, val deep: Int, val glow: Int) {
    /** Liso y con cuerpo, para que un dibujo blanco encima se vea bien: el del micrófono de la llamada. */
    val solid: Int = run { var c = mix(main, deep, 0.85f); var n = 0; while (contrast(c) < 3.6 && n++ < 40) c = mix(c, 0xFF1A0B2E.toInt(), 0.04f); c }

    companion object {
        val all = listOf(
            Tint("ada", "ADA, violeta y rosa", 0xFFD9A3F5.toInt(), 0xFF9264FF.toInt(), 0xFFFBE3EE.toInt()),
            Tint("rosa", "Rosa y violeta", 0xFFF29BD4.toInt(), 0xFF9B7BFF.toInt(), 0xFFFFE3F6.toInt()),
            Tint("violeta", "Violeta", 0xFFC3A2FF.toInt(), 0xFF6F7BFF.toInt(), 0xFFF0E6FF.toInt()),
            Tint("coral", "Atardecer", 0xFFFFA48F.toInt(), 0xFFE86BB8.toInt(), 0xFFFFEBE0.toInt()),
            Tint("cielo", "Cielo", 0xFF8FC8FF.toInt(), 0xFF7A7DFF.toInt(), 0xFFE6F4FF.toInt()),
            Tint("menta", "Menta", 0xFF86E3C3.toInt(), 0xFF56A8E8.toInt(), 0xFFE6FFF6.toInt()),
            Tint("ambar", "Ámbar, como antes", 0xFFEEBF54.toInt(), 0xFFE58A3C.toInt(), 0xFFFFF3D6.toInt()),
        )
        fun of(id: String) = all.firstOrNull { it.id == id } ?: all[0]
        /** El que está en uso, para lo que se dibuja a mano. */
        @Volatile var now = all[0]

        /** Los de los hábitos: se distinguen entre sí y se leen sobre fondo oscuro. */
        val HABITS = intArrayOf(0xFFF29BD4.toInt(), 0xFFB39BFF.toInt(), 0xFF7FB8FF.toInt(), 0xFF5FD6D0.toInt(), 0xFF7FDB8A.toInt(), 0xFFFFD166.toInt(), 0xFFFFA366.toInt(), 0xFFFF8080.toInt())
        val HABIT_NAMES = listOf("Rosa", "Violeta", "Azul", "Turquesa", "Verde", "Amarillo", "Naranja", "Rojo")
        fun habit(i: Int) = HABITS[Math.floorMod(i, HABITS.size)]

        /** Los colores de una portada: el que más se nota, aclarado para que se lea sobre negro. Null si es en blanco y negro. */
        fun from(px: IntArray): Tint? {
            val w = FloatArray(12); val r = FloatArray(12); val g = FloatArray(12); val b = FloatArray(12)
            for (c in px) { val x = (c ushr 16 and 255) / 255f; val y = (c ushr 8 and 255) / 255f; val z = (c and 255) / 255f; val hi = maxOf(x, y, z); val lo = minOf(x, y, z); val d = hi - lo; if (hi < 0.15f || d < 0.12f) continue
                val h = if (hi == x) ((y - z) / d + 6) % 6 else if (hi == y) (z - x) / d + 2 else (x - y) / d + 4
                val i = (h * 2).toInt().coerceIn(0, 11); val k = d * d * (0.4f + hi); w[i] += k; r[i] += x * k; g[i] += y * k; b[i] += z * k }
            if (w.sum() < px.size * 0.004f) return null
            fun color(i: Int) = 0xFF000000.toInt() or ((r[i] / w[i] * 255).toInt().coerceIn(0, 255) shl 16) or ((g[i] / w[i] * 255).toInt().coerceIn(0, 255) shl 8) or (b[i] / w[i] * 255).toInt().coerceIn(0, 255)
            val top = w.indices.maxByOrNull { w[it] }!!; val two = w.indices.filter { minOf(Math.floorMod(it - top, 12), Math.floorMod(top - it, 12)) in 2..6 && w[it] > w[top] * 0.12f }.maxByOrNull { w[it] }
            fun lift(c: Int, most: Double): Int { var x = c; var n = 0; while (contrast(x) > most && n++ < 60) x = mix(x, -1, 0.06f); return x }
            val main = lift(color(top), 2.2); val deep = lift(if (two != null) color(two) else mix(color(top), 0xFF6A5CFF.toInt(), 0.3f), 4.2)
            return Tint("tapa" + Integer.toHexString(main) + Integer.toHexString(deep), "", main, deep, mix(main, -1, 0.75f))
        }

        /** [k] de 0, todo [a], a 1, todo [b]. */
        fun mix(a: Int, b: Int, k: Float): Int {
            fun c(s: Int): Int { val x = a ushr s and 255; val y = b ushr s and 255; return (x + (y - x) * k).toInt().coerceIn(0, 255) shl s }
            return c(24) or c(16) or c(8) or c(0)
        }
        /** Contra el blanco. */
        fun contrast(c: Int): Double { fun l(s: Int): Double { val v = (c ushr s and 255) / 255.0; return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4) }; return 1.05 / (0.2126 * l(16) + 0.7152 * l(8) + 0.0722 * l(0) + 0.05) }
        fun alpha(c: Int, a: Int) = c and 0xFFFFFF or (a shl 24)
    }
}
