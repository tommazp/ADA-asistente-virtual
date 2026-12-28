package app.ada.movil.core

import kotlin.math.sqrt

/**
 * Reconoce de quién es una voz, para no confundir a la persona con una canción, un video o la propia ADA.
 * Aprende solo: cada vez que alguien la llama por su nombre y le pide algo, guarda cómo suena esa voz (unos números,
 * nunca el audio). Mientras no conoce a nadie no descarta nada.
 */
class Who(private val measure: (FloatArray) -> FloatArray?, saved: String = "", private val save: (String) -> Unit = {}) {
    private class Person(val samples: ArrayList<FloatArray>, var times: Int)
    private val people = ArrayList<Person>()
    /** Cómo suena la voz de ADA. */
    @Volatile private var hers: FloatArray? = null
    /** Cuántos tramos descartó por ser de otra voz. */
    @Volatile var dropped = 0; private set

    init { runCatching { saved.split('|').filter { it.isNotEmpty() }.forEach { p -> val (n, s) = p.split(':', limit = 2); people += Person(ArrayList(s.split(';').map(::unpack)), n.toInt()) } }.onFailure { people.clear() } }

    /** ¿Ya conoce a alguien lo suficiente como para comparar? */
    val ready: Boolean @Synchronized get() = people.any { it.samples.size >= ENOUGH }
    /** Cuántas voces conoce. */
    val known: Int @Synchronized get() = people.count { it.samples.size >= ENOUGH }

    /** La persona la llamó y dijo esto: así suena. */
    @Synchronized fun learn(audio: FloatArray) {
        if (audio.size < LEARN) return
        val v = measure(audio) ?: return; if (hers?.let { near(it, v) > OWN } == true) return
        val p = people.maxByOrNull { like(it, v) }?.takeIf { like(it, v) > SAME }
            ?: Person(ArrayList(), 0).also { n -> if (people.size >= MANY) people.remove(people.minByOrNull { it.times }); people += n }
        p.samples += v; p.times++; if (p.samples.size > KEEP) p.samples.removeAt(1)
        save(people.joinToString("|") { "${it.times}:" + it.samples.joinToString(";", transform = ::pack) })
    }

    /** Un rato de la voz con la que está hablando ADA. */
    fun hers(audio: FloatArray?) { hers = audio?.takeIf { it.size >= LEARN }?.let(measure) }

    @Synchronized fun forget() { people.clear(); save("") }

    /**
     * ¿Es seguro que no es alguien conocido? Con muy poco audio no se puede saber, y entonces no se descarta.
     * [only]: solo vale quien más la usa. [risky]: puede ser ADA o algo que suena en el teléfono.
     */
    @Synchronized fun stranger(audio: FloatArray, risky: Boolean, only: Boolean): Boolean {
        if (!risky && !only || audio.size < SHORT || !ready && hers == null) return false
        // En un tramo largo la persona puede haber hablado solo al final, encima de la música.
        val parts = if (audio.size > 3 * LAST / 2) listOf(audio, audio.copyOfRange(audio.size - LAST, audio.size)) else listOf(audio)
        val limit = if (audio.size < RATE) LOW - 0.04f else LOW
        val all = people.filter { it.samples.size >= ENOUGH }.let { l -> if (only) listOfNotNull(l.maxByOrNull { it.times }) else l }
        for (a in parts) {
            val v = measure(a) ?: return false; val me = hers?.let { near(it, v) } ?: 0f; val best = all.maxOfOrNull { like(it, v) }
            if (risky && me > OWN && me > (best ?: 0f)) continue
            if (best == null || best >= limit) return false
        }
        dropped++; return true
    }

    /**
     * ¿Es solamente ADA, volviendo por el micrófono? Si alguien le habla encima, la mezcla se le parece bastante menos:
     * ante la duda dice que no, y decide lo que se entendió.
     */
    @Synchronized fun isHer(audio: FloatArray): Boolean {
        val h = hers ?: return false; if (audio.size < SHORT) return false
        val v = measure(audio) ?: return false; val me = near(h, v)
        if (me < HER || (people.maxOfOrNull { like(it, v) } ?: 0f) > me / 2) return false
        dropped++; return true
    }

    private fun like(p: Person, v: FloatArray) = p.samples.map { near(it, v) }.sortedDescending().take(3).average().toFloat()

    companion object {
        private const val RATE = 16000
        /** Con menos de esto la medida no es de fiar. */
        private const val SHORT = RATE * 7 / 10; private const val LEARN = RATE * 12 / 10; private const val LAST = RATE * 5 / 2
        /** Medido con personas, canciones y voces sintéticas: la misma voz da de 0,28 para arriba; una canción, menos de 0,17. */
        const val LOW = 0.22f; private const val SAME = 0.35f; private const val OWN = 0.4f; private const val HER = 0.55f
        private const val ENOUGH = 3; private const val KEEP = 12; private const val MANY = 4

        fun near(a: FloatArray, b: FloatArray): Float { if (a.size != b.size) return 0f; var xy = 0f; var xx = 1e-9f; var yy = 1e-9f; for (i in a.indices) { xy += a[i] * b[i]; xx += a[i] * a[i]; yy += b[i] * b[i] }; return xy / sqrt(xx * yy) }
        /** Un byte por número: alcanza y sobra para comparar. */
        internal fun pack(v: FloatArray): String { val m = v.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9f); return java.util.Base64.getEncoder().encodeToString(ByteArray(v.size) { (v[it] / m * 127).toInt().toByte() }) }
        internal fun unpack(s: String): FloatArray = java.util.Base64.getDecoder().decode(s).let { b -> FloatArray(b.size) { b[it].toFloat() } }
    }
}

/**
 * Cada teléfono trata distinto al micrófono, y en algunos el filtro del sistema estorba al de ADA. Prueba las maneras
 * de escuchar mientras ella habla, mide con cuál deja de oírse a sí misma y se queda con esa.
 */
class Tuner(saved: String = "", private val save: (String) -> Unit = {}) {
    enum class Way(val label: String) { BOTH("los dos filtros"), OWN("solo mi filtro"), CALL("filtro de llamadas") }
    private val scores = FloatArray(Way.entries.size) { -1f }
    @Volatile var way = Way.BOTH; private set
    private var next: Way? = null
    private var settled = false; private var seen = 0; private var good = 0

    init { saved.split(' ').let { p -> if (p.size == scores.size + 2) runCatching { p.drop(2).forEachIndexed { i, s -> scores[i] = s.toFloat() }; way = Way.valueOf(p[0]); settled = p[1] == "1" } } }

    /** Un pedacito mientras ella hablaba: ¿quedó en silencio, como corresponde? */
    @Synchronized fun note(silent: Boolean) {
        if (next != null) return
        seen++; if (seen > LEARNING && silent) good++
        if (seen < LEARNING + ENOUGH) return
        val s = good.toFloat() / ENOUGH; scores[way.ordinal] = s; seen = LEARNING; good = 0
        if (settled) { if (s < BAD) { settled = false; scores.fill(-1f); scores[way.ordinal] = s } else return }
        val left = Way.entries.firstOrNull { scores[it.ordinal] < 0 }
        val to = if (s >= FINE || left == null) { settled = true; Way.entries[scores.indices.maxByOrNull { scores[it] }!!] } else left
        if (to != way) next = to else store()
    }
    /** Cambia recién cuando nadie está hablando. Devuelve si cambió. */
    @Synchronized fun idle(): Boolean { val n = next ?: return false; way = n; next = null; seen = 0; good = 0; store(); return true }
    private fun store() = save("$way ${if (settled) 1 else 0} " + scores.joinToString(" "))
    @Synchronized fun about() = way.label + (scores[way.ordinal].let { if (it < 0) ", midiendo" else ", me callo bien el ${(it * 100).toInt()}% del tiempo" })

    private companion object {
        /** En pedacitos de 32 ms: lo que se da para que el filtro aprenda y lo que se mide después. */
        const val LEARNING = 125; const val ENOUGH = 250
        const val FINE = 0.75f; const val BAD = 0.35f
    }
}
