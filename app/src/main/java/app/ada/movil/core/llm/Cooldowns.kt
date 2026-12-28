package app.ada.movil.core.llm

import org.json.JSONObject

/** Recuerda hasta cuándo no conviene llamar a cada IA. Sobrevive a que Android reinicie la app. */
class Cooldowns(private val load: () -> String, private val save: (String) -> Unit, private val clock: () -> Long = System::currentTimeMillis) {
    class Block(val kind: Kind, val until: Long)
    private val map = LinkedHashMap<String, Block>()

    init {
        runCatching { JSONObject(load()) }.getOrNull()?.let { j -> j.keys().forEach { k -> runCatching { j.getJSONObject(k).let { map[k] = Block(Kind.valueOf(it.getString("k")), it.getLong("u")) } } } }
    }

    /** Clave: «gemini» para todo el servicio o «gemini|modelo» para uno solo. */
    @Synchronized fun get(key: String): Block? = map[key]?.takeIf { it.until > clock() }

    @Synchronized fun block(key: String, kind: Kind, ms: Long) { map[key] = Block(kind, if (ms == FOREVER) FOREVER else clock() + ms); store() }

    /** Cambió la clave o se probó y anda: se empieza de cero. */
    @Synchronized fun clear(id: String) { map.keys.removeAll { it == id || it.startsWith("$id|") }; store() }

    /** Lo que frena a un servicio entero: su bloqueo propio o, si todos sus modelos lo están, el que termina antes. */
    fun of(p: String, models: List<String>): Block? = get(p) ?: models.map { get("$p|$it") }.let { b -> if (b.isEmpty() || b.any { it == null }) null else b.filterNotNull().minBy { it.until } }

    private fun store() = save(JSONObject().apply { map.filter { it.value.until > clock() }.forEach { (k, b) -> put(k, JSONObject().put("k", b.kind.name).put("u", b.until)) } }.toString())

    companion object { const val FOREVER = Long.MAX_VALUE }
}
