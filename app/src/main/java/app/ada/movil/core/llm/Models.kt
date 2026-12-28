package app.ada.movil.core.llm

/** Cuánto piensa antes de contestar. */
enum class Effort(val label: String, val about: String) {
    FAST("Rápido", "Contesta de una. Lo mejor para hablar."),
    MEDIUM("Medio", "Piensa un poco. Tarda algo más."),
    HIGH("Alto", "Piensa a fondo. Puede tardar bastante."),
}

/** Lo elegido a mano. [tag] vacío: que ADA elija sola. */
class Choice(val tag: String = "", val effort: Effort = Effort.FAST)

/** Un modelo para elegir. */
class Model(val provider: String, val id: String, val name: String, val about: String) { val tag = "$provider|$id" }

object Models {
    private val KNOWN = mapOf(
        "gemini-3.8-flash" to ("Gemini 3.8 Flash" to "Equilibrado para el día a día"),
        "gemini-3.5-flash-lite" to ("Gemini 3.5 Flash-Lite" to "Liviano y rápido"),
        "openai/gpt-oss-120b" to ("GPT-OSS 120B" to "Capaz y muy rápido, en Groq"),
        "openai/gpt-oss-20b" to ("GPT-OSS 20B" to "Más chico, para cosas simples, en Groq"),
        "@cf/google/gemma-4-26b-a4b-it" to ("Gemma 4 26B" to "Para charlar, en Cloudflare"),
        "@cf/openai/gpt-oss-120b" to ("GPT-OSS 120B" to "Más capaz, en Cloudflare"),
        "nvidia/nemotron-3.5-lightning-30b-a3b" to ("Nemotron 3.5 Lightning" to "El más rápido de NVIDIA"),
        "nvidia/nemotron-3-ultra-550b-a55b" to ("Nemotron 3 Ultra" to "El más inteligente de NVIDIA, y tarda más"),
        "claude-opus-5-6" to ("Claude Opus 5.6" to "El más capaz. Es pago"),
        "claude-sonnet-5-6" to ("Claude Sonnet 5.6" to "Equilibrado. Es pago"),
        "claude-haiku-5-5" to ("Claude Haiku 5.5" to "El más barato de Claude. Es pago"),
    )

    fun of(provider: String, id: String): Model {
        KNOWN[id]?.let { return Model(provider, id, it.first, it.second) }
        // Los gratis de OpenRouter cambian solos: el nombre sale del identificador.
        val bare = id.substringAfterLast('/').substringBefore(':')
        val name = KNOWN.entries.firstOrNull { it.key.substringAfterLast('/') == bare || it.key.substringAfterLast('/').startsWith("$bare-") }?.value?.first
            ?: bare.split('-', '_').filter { it !in setOf("it", "instruct") }.joinToString(" ") { w -> if (w.matches(Regex("\\d+b|a\\d+b"))) w.uppercase() else w.replaceFirstChar { it.uppercase() } }
        return Model(provider, id, name, "Gratis, en ${Specs.of(provider).label}")
    }

    /** Lo que ese modelo permite elegir; vacío si no se puede. Sin modelo elegido, las tres. */
    fun efforts(provider: String?, id: String = ""): List<Effort> = when {
        provider == null || provider in setOf("gemini", "groq", "claude") -> Effort.entries
        // Nemotron piensa o no piensa: no tiene punto medio.
        provider == "nvidia" -> listOf(Effort.FAST, Effort.HIGH)
        else -> emptyList()
    }

    /** El esfuerzo que de verdad se usa con ese modelo, si se elige. */
    fun effort(provider: String?, wanted: Effort): Effort? = efforts(provider).let { l -> if (l.isEmpty()) null else if (wanted in l) wanted else Effort.HIGH }
}
