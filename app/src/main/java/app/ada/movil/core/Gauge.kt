package app.ada.movil.core

/** Números de la voz para el diagnóstico: cuánto tarda cada parte y cuántas veces pasó cada cosa. Nunca guarda qué se dijo. */
object Gauge {
    const val WAIT = "Desde que terminás de hablar hasta que lo doy por terminado"
    const val STT = "Transcribir lo que dijiste"
    const val TOKEN = "Primera palabra de la IA"
    const val SOUND = "Primer sonido de mi voz"
    const val TOTAL = "Desde que terminás de hablar hasta que me oís"
    const val HUSH = "Desde que me hablás encima hasta que me callo"
    const val LAG = "Atraso del oído"
    const val BARGES = "Interrupciones"; const val FALSE = "Me callé por nada"; const val NODS = "«Ajá» y «sí» que dejé pasar"; const val OWN = "Veces que me oí a mí misma y lo descarté"; const val TURNS = "Pedidos hablados"; const val OTHERS = "Voces y música que no eran para mí"; const val FAILS = "Fallas de la voz"

    private val times = LinkedHashMap<String, ArrayDeque<Long>>(); private val counts = LinkedHashMap<String, Int>()
    @Synchronized fun time(what: String, ms: Long) { if (ms < 0 || ms > 120_000) return; times.getOrPut(what) { ArrayDeque() }.run { addLast(ms); if (size > 40) removeFirst() } }
    @Synchronized fun count(what: String) { counts[what] = (counts[what] ?: 0) + 1 }
    @Synchronized fun of(what: String) = counts[what] ?: 0
    @Synchronized fun clear() { times.clear(); counts.clear() }
    /** Lo habitual y lo peor de cada cosa. */
    @Synchronized fun lines(): List<Pair<String, String>> =
        listOf(WAIT, STT, TOKEN, SOUND, TOTAL, HUSH, LAG).mapNotNull { k -> times[k]?.sorted()?.let { k to "${sec(it[it.size / 2])} habitual, ${sec(it.last())} la peor" } } +
        listOf(TURNS, BARGES, FALSE, NODS, OWN, OTHERS, FAILS).map { it to "${counts[it] ?: 0}" }
    private fun sec(ms: Long) = "%.1f s".format(java.util.Locale("es", "AR"), ms / 1000.0)
}
