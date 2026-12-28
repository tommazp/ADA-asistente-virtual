package app.ada.movil.core

/** Cómo anda el teléfono en este momento. Lo que el sistema no deja ver queda en null. */
class Vitals(val ramFree: Long, val ramAll: Long, val low: Boolean, val diskFree: Long, val diskAll: Long, val battery: Int, val charging: Boolean, val degrees: Float?, /** De 0 a 6, la escala de Android. */ val heat: Int, /** Miliamperes que entran o salen. */ val draw: Int?, /** A cuánto de su velocidad va cada núcleo. */ val cores: List<Float>, /** Milisegundos desde que se prendió. */ val up: Long) {
    val ram get() = share(ramAll - ramFree, ramAll); val disk get() = share(diskAll - diskFree, diskAll); val speed get() = if (cores.isEmpty()) null else cores.average().toFloat()
    private fun share(a: Long, b: Long) = if (b <= 0) 0f else (a.toFloat() / b).coerceIn(0f, 1f)

    /** Qué le pasa y qué conviene hacer. Primero lo que más lo frena. */
    fun verdict(): Pair<String, String> = when {
        heat >= 3 || (degrees ?: 0f) >= 43f -> "Está caliente" to "Cuando se calienta baja la velocidad solo. Sacalo del cargador y dejalo descansar un rato."
        disk >= 0.95f -> "Casi no queda espacio" to "Con el almacenamiento lleno todo se pone lento. Borrá videos, descargas o apps que no uses."
        low || ram >= 0.92f -> "La memoria está al límite" to "Cerrá las apps pesadas que no estés usando."
        up >= 7 * DAY -> "Anda bien, pero le vendría bien un descanso" to "Lleva ${up / DAY} días prendido. Reiniciarlo suele dejarlo más ágil."
        else -> "Anda bien" to "No hace falta cerrar nada." }

    /** Para decirlo en voz alta. */
    fun said() = "${verdict().first}. Memoria: libres ${size(ramFree)} de ${size(ramAll)}. Almacenamiento: libres ${size(diskFree)} de ${size(diskAll)}." + (degrees?.let { " Batería a ${"%.0f".format(it)} grados." } ?: "") + (speed?.let { " Procesador al ${(it * 100).toInt()} % de su velocidad." } ?: "") + " Prendido hace ${since(up)}. ${verdict().second}"

    companion object {
        const val DAY = 86_400_000L; private val ES = java.util.Locale("es", "AR")
        fun size(b: Long): String { val m = b / 1_048_576.0; return if (m < 1) "menos de 1 MB" else if (m < 1000) "${m.toInt()} MB" else "%.1f GB".format(ES, m / 1024).replace(",0 GB", " GB") }
        fun since(ms: Long): String { val m = ms / 60_000; return if (m < 1) "menos de un minuto" else if (m < 60) "$m min" else if (m < 1440) "${m / 60} h" + (if (m % 60 > 0 && m < 600) " ${m % 60} min" else "") else if (m < 2880) "1 día" else "${m / 1440} días" }
        /** Algunos teléfonos lo dan en miliamperes y otros en microamperes. */
        fun milli(raw: Int): Int? = if (raw == Int.MIN_VALUE || raw == 0) null else kotlin.math.abs(raw).let { if (it > 20_000) it / 1000 else it }

        private val STOP = Regex("^(forzar|force) (la |el )?(detencion|cierre|interrupcion|parada|stop)$"); private val YES = Regex("^(aceptar|ok|si|(forzar|force) (la |el )?(detencion|cierre|interrupcion|parada|stop))$"); private val NO = Regex("^(cancelar|cancel|no)$")
        private fun plain(t: String) = Screens.plain(t).trim()
        /** El botón «Forzar detención» de la página de la app [name]; menos de 0 si no es esa página o no está. */
        fun stop(l: List<UiItem>, name: String): Int = if (l.none { plain(it.label).contains(plain(name)) } || l.any { NO.matches(plain(it.label)) }) -1 else l.indexOfFirst { STOP.matches(plain(it.label)) }
        /** El «Aceptar» del cartel que pregunta si está seguro: solo si también ofrece cancelar. */
        fun sure(l: List<UiItem>): Int = if (l.none { NO.matches(plain(it.label)) }) -1 else l.indexOfLast { YES.matches(plain(it.label)) }
    }
}
