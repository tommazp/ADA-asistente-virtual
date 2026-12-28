package app.ada.movil.core

/**
 * Que hable de corrido. Una voz armada en el teléfono tarda un rato fijo por tramo, más otro poco por letra: si el tramo
 * que está sonando se termina antes de que esté el siguiente, se oye un silencio en cualquier lado. Mide cuánto tarda
 * este teléfono, y con eso dice de a cuánto conviene cortar y cuánto esperar antes de arrancar.
 */
class Runway(saved: String = "", private val save: (String) -> Unit = {}) {
    /** Lo fijo y lo que suma cada letra, en milisegundos. Hasta medir, los de un teléfono modesto. */
    var fixed = 1100.0; private set
    var perLetter = 22.0; private set
    /** Cuánto dura dicha cada letra. */
    var voice = 62.0; private set
    /** A qué velocidad se la reproduce: apurada, dura menos. */
    @Volatile var speed = 1.0
    private var n = 0.0; private var x = 0.0; private var y = 0.0; private var xx = 0.0; private var xy = 0.0

    init { runCatching { saved.split(' ').map { it.toDouble() }.let { (a, b, c) -> if (a in 20.0..8000.0 && b in 0.5..120.0 && c in 30.0..110.0) { fixed = a; perLetter = b; voice = c } } }; seed() }
    /** Lo que ya sabía pesa como dos tramos de distinto largo. */
    private fun seed() { for (k in listOf(25.0, 140.0)) add(k, cost(k)) }
    private fun add(a: Double, b: Double) { n = n * KEEP + 1; x = x * KEEP + a; y = y * KEEP + b; xx = xx * KEEP + a * a; xy = xy * KEEP + a * b }
    private fun cost(letters: Double) = fixed + perLetter * letters

    /** Un tramo de [letters] letras tardó [took] en armarse y dura [lasts], todo en milisegundos. */
    @Synchronized fun learn(letters: Int, took: Long, lasts: Long) {
        if (letters < 4 || took <= 0 || lasts <= 0) return
        // Una demora suelta no cambia todo.
        add(letters.toDouble(), took.toDouble().coerceAtMost(cost(letters.toDouble()) * 3))
        val d = n * xx - x * x; val b = if (d > n * n * 50) (n * xy - x * y) / d else perLetter
        perLetter = b.coerceIn(0.5, 120.0); fixed = ((y - perLetter * x) / n).coerceIn(20.0, 8000.0)
        if (letters > 25) voice += (lasts.toDouble() / letters - voice).coerceIn(-15.0, 15.0) * 0.2
        save("%.1f %.2f %.1f".format(java.util.Locale.ROOT, fixed, perLetter, voice))
    }

    /** El tramo más corto que, mientras suena, da tiempo a armar otro igual. */
    private fun steady(): Double { val gain = voice / speed * 0.92 - perLetter; return if (gain < 5) 220.0 else (fixed / gain).coerceIn(10.0, 220.0) }
    @Synchronized fun bites(): Bites { val s = steady() * 1.1; return Bites(s.coerceIn(12.0, 75.0).toInt(), (s * 1.2).coerceIn(50.0, 170.0).toInt(), (s * 1.6).coerceIn(110.0, 230.0).toInt()) }

    /**
     * Cuánto falta esperar para arrancar y no quedarse sin nada en el medio. [ready]: lo que ya está armado, en milisegundos de voz.
     * [next]: las letras de los tramos que siguen, y el primero se está armando hace [since]. [coming]: todavía va a llegar más texto.
     */
    @Synchronized fun hold(ready: Long, next: List<Int>, since: Long, coming: Boolean): Long {
        var at = -since.toDouble().coerceAtMost(next.firstOrNull()?.let { cost(it.toDouble()) } ?: 0.0); var have = ready.toDouble(); var wait = 0.0
        for (k in next.ifEmpty { if (coming) listOf(bites().second) else return 0 }) { at += cost(k.toDouble()); wait = maxOf(wait, at - have); have += voice / speed * k }
        return wait.toLong().coerceIn(0, MOST)
    }

    /** Cuánto dura decir [letters] letras. */
    fun lasts(letters: Int) = (voice / speed * letters).toLong()

    private companion object { const val KEEP = 0.85; /** Más que esto es peor que una pausa. */ const val MOST = 1800L }
}
