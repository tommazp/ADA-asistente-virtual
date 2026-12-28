package app.ada.movil.core

/** Compara nombres por cómo suenan, para entender «potifi» o «guasap». */
object Names {
    private fun sound(s: String) = Wake.plain(s).replace(" ", "").replace("ph", "f").replace("wh", "gu").replace("w", "gu").replace("sh", "ch").replace("ts", "s").replace("k", "c").replace("qu", "c").replace("z", "s").replace("v", "b").replace("ll", "y").replace("h", "").replace(Regex("y$"), "i").replace(Regex("(.)\\1"), "$1")
    /** 0 iguales, 1 nada que ver. */
    fun gap(a: String, b: String): Double {
        val x = sound(a); val y = sound(b); if (x.length < 4 || y.length < 4) return 1.0
        var p = IntArray(y.length + 1) { it }
        for (i in x.indices) { val n = IntArray(y.length + 1); n[0] = i + 1; for (j in y.indices) n[j + 1] = minOf(p[j + 1] + 1, n[j] + 1, p[j] + if (x[i] == y[j]) 0 else 1); p = n }
        return p[y.length].toDouble() / maxOf(x.length, y.length)
    }
}
