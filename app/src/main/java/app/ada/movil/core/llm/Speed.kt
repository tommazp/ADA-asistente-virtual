package app.ada.movil.core.llm

/** Recuerda cuánto tarda cada IA en decir la primera palabra y evita empezar por una que viene lenta. */
class Speed(private val load: () -> List<String>, private val save: (List<String>) -> Unit, private val clock: () -> Long = System::currentTimeMillis) {
    private class Mark(val ms: Long, val at: Long)

    private fun all(): Map<String, Mark> = load().mapNotNull { l -> l.split("=").takeIf { it.size == 3 }?.let { (a, b, c) -> a to Mark(b.toLongOrNull() ?: return@mapNotNull null, c.toLongOrNull() ?: return@mapNotNull null) } }.toMap().filterValues { clock() - it.at in 0..FRESH }

    @Synchronized fun note(id: String, ms: Long) {
        val m = all().toMutableMap(); val old = m[id]
        m[id] = Mark(if (old == null) ms else (old.ms + ms) / 2, clock()); save(m.map { "${it.key}=${it.value.ms}=${it.value.at}" })
    }

    /** Respeta el orden elegido, salvo que la primera venga lenta y otra gratis sea claramente más rápida o todavía no se haya probado. */
    @Synchronized fun order(ids: List<String>, paid: (String) -> Boolean): List<String> {
        val first = ids.firstOrNull() ?: return ids; val m = all(); val now = m[first]?.ms ?: return ids
        if (now < SLOW) return ids
        val free = ids.drop(1).filterNot(paid)
        val best = free.filter { m[it] != null }.minByOrNull { m[it]!!.ms }?.takeIf { m[it]!!.ms < now * 0.7 } ?: free.firstOrNull { m[it] == null } ?: return ids
        return listOf(best) + (ids - best)
    }

    companion object { const val SLOW = 1200L; private const val FRESH = 6 * 3_600_000L }
}
