package app.ada.movil.core.llm

import app.ada.movil.core.Wake
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

enum class Kind {
    /** Demasiados pedidos seguidos. */ RATE,
    /** Se terminó la cuota del día. */ DAILY,
    /** Clave mala o sin permiso. */ AUTH,
    /** La cuenta no tiene saldo. */ CREDIT,
    /** La charla no entra. */ CONTEXT,
    /** El modelo ya no existe o no está habilitado. */ MODEL,
    SERVER, TIMEOUT, NETWORK, BAD,
}

/** Por qué una IA no contestó. [wait]: milisegundos hasta que vuelva a estar disponible, si se sabe. */
class Failure(val kind: Kind, val wait: Long? = null, detail: String = "", /** Lo que contestó el servicio, sin claves; solo para mostrarlo al probar. */ val said: String? = null) : Exception("$kind $detail")

/** Lo que dice si la respuesta no entró entera. */
internal const val MORE = "… Me quedé sin lugar. Decime «seguí» y sigo de ahí."

class Request(val system: String, val messages: List<Msg>, val tools: JSONArray, val model: String, val plain: Boolean = false, val maxTokens: Int? = null, /** Que razone todo lo que haga falta, aunque tarde. */ val deep: Boolean = false, val effort: Effort = Effort.FAST, /** Imágenes a la vista, en base 64, por nombre. */ val images: Map<String, String> = emptyMap())
class Answer(val text: String, val calls: List<Call>, val links: List<Pair<String, String>> = emptyList(), val raw: JSONArray? = null)

interface Stream {
    fun onText(delta: String)
    fun onStatus(status: String)
    fun cancelled(): Boolean
}

/** Una IA. Contesta un paso o lanza [Failure]; quién sigue lo decide [Router]. */
interface Provider {
    val spec: Spec
    val models: List<String>
    /** Modelo para resumir la charla. */
    val light: String get() = if (spec.shared) models.first() else models.last()
    fun chat(r: Request, out: Stream): Answer
    fun abort()
}

/** Lo que se sabe de cada servicio. */
class Spec(
    val id: String,
    val label: String,
    val base: String,
    val models: List<String>,
    /** Cuánto se le manda como mucho: el historial usa la mitad. */
    val window: Int,
    val maxTokens: Int = 2048,
    val trains: Boolean,
    /** Qué pasa con los datos, para Ajustes. */
    val data: String,
    val limit: String,
    val keyUrl: String,
    /** Exige que las acciones pasadas lleven su propia firma. */
    val signed: Boolean = false,
    /** La cuota del día es de la cuenta y no de cada modelo. */
    val shared: Boolean = false,
    val zone: String = "UTC",
    /** Entiende «low», «medium» y «high». */
    val graded: Boolean = false,
    val nativeSearch: Boolean = false,
    val paid: Boolean = false,
)

object Specs {
    val all = listOf(
        Spec("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", listOf("gemini-3.8-flash", "gemini-3.5-flash-lite"), 32_000, 4096,
            trains = true, data = "Google usa lo que le mandás en el plan gratis para mejorar sus productos.", limit = "El límite se ve en tu cuenta de AI Studio.",
            keyUrl = "https://aistudio.google.com/api-keys", signed = true, zone = "America/Los_Angeles", graded = true),
        Spec("groq", "Groq", "https://api.groq.com/openai/v1", listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b"), 8_000, 1024,
            trains = false, data = "No guarda tus pedidos, salvo para investigar fallas o abusos.", limit = "Unos 100 pedidos por día con cada modelo.",
            keyUrl = "https://console.groq.com/keys", graded = true),
        Spec("cloudflare", "Cloudflare", "https://api.cloudflare.com/client/v4/accounts/{cuenta}/ai/v1", listOf("@cf/google/gemma-4-26b-a4b-it", "@cf/openai/gpt-oss-120b"), 24_000,
            trains = false, data = "No guarda ni usa tus pedidos para entrenar.", limit = "10.000 unidades por día: unos 300 pedidos.",
            keyUrl = "https://dash.cloudflare.com/?to=/:account/ai/workers-ai", shared = true),
        Spec("nvidia", "NVIDIA (Nemotron)", "https://integrate.api.nvidia.com/v1", listOf("nvidia/nemotron-3.5-lightning-30b-a3b", "nvidia/nemotron-3-ultra-550b-a55b"), 24_000,
            trains = true, data = "NVIDIA registra lo que le mandás y lo usa para mejorar sus productos. Pide no mandarle datos personales.", limit = "Es de prueba: suele permitir unos 40 pedidos por minuto.",
            keyUrl = "https://build.nvidia.com/settings/api-keys", shared = true),
        Spec("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", listOf("google/gemma-4-31b-it:free", "nvidia/nemotron-3.5-lightning:free", "nvidia/nemotron-3-ultra-550b-a55b:free"), 24_000,
            trains = true, data = "Los modelos gratis los presta otra empresa, que puede guardar o usar lo que le mandás.", limit = "50 pedidos por día.",
            keyUrl = "https://openrouter.ai/settings/keys", shared = true),
        Spec("claude", "Claude", "https://api.anthropic.com", listOf("claude-opus-5-6"), 100_000, 16_000,
            trains = false, data = "No usa tus pedidos para entrenar.", limit = "Es pago: cada pedido descuenta saldo.",
            keyUrl = "https://platform.claude.com/settings/keys", nativeSearch = true, paid = true),
    )
    fun of(id: String) = all.first { it.id == id }
}

/** Qué modelos entienden imágenes. */
object Sight {
    private val EYES = Regex("gemini|gemma-4|^claude|-vl-|omni")
    fun sees(model: String) = EYES.containsMatchIn(model.substringAfterLast('/').let { if ("gemma" in it || "gemini" in it || it.startsWith("claude")) it else model })
}

/** «Pensalo bien»: para una pregunta difícil conviene Nemotron Ultra, que tarda más. */
object Deep {
    private const val MODEL = "nemotron-3-ultra"
    fun isDeep(model: String) = MODEL in model
    private val ASK = Regex("\\b(pensalo|pensa|pensame|piensa|piensalo|razonalo|razona|analizalo|analiza|analizame|investigalo|estudialo)( esto| eso)?( muy)? (bien|a fondo|tranquila|con calma|en detalle|en profundidad)\\b|\\b(usa|usando|con|preguntale a|modo) (el )?(nemotron|nemotron ultra|modo profundo|profundo)\\b")
    fun asked(text: String) = ASK.containsMatchIn(Wake.words(text).joinToString(" "))
}

/** Entiende los errores de cada servicio, que usan los mismos códigos para cosas distintas. */
object Errors {
    private val DAY = Regex("per[ _-]?day|daily|\\b[RT]PD\\b", RegexOption.IGNORE_CASE)
    private val LONG = Regex("context.{0,20}(length|window|limit)|(prompt|input|request|message)s?( is| are)? too (long|large)|maximum context|too many tokens|reduce the length|input token count", RegexOption.IGNORE_CASE)
    private val KEY = Regex("API_KEY_INVALID|api key (not valid|expired|not found)|invalid.{0,10}(api|auth) key|pass a valid api key", RegexOption.IGNORE_CASE)
    private val RETRY = Regex("\"retryDelay\"\\s*:\\s*\"([^\"]+)\"")

    fun classify(code: Int, body: String, header: (String) -> String?, now: Long, zone: String): Failure {
        // Solo un recorte, y nunca se muestra ni se anota entero: algunos servicios repiten parte de la clave.
        fun f(k: Kind, wait: Long? = null) = Failure(k, wait, "HTTP $code", said(body))
        return when {
            code == 429 -> {
                val after = header("retry-after")?.let { it.toDoubleOrNull()?.times(1000)?.toLong() }
                val reset = epoch(body)?.let { it - now }?.takeIf { it > 0 }
                when {
                    // Gemini también dice «quota» en el límite por minuto: solo cuenta si nombra el día.
                    DAY.containsMatchIn(body) -> f(Kind.DAILY, after ?: reset ?: (midnight(now, zone) - now))
                    after != null -> f(Kind.RATE, after)
                    else -> f(Kind.RATE, RETRY.find(body)?.let { duration(it.groupValues[1]) } ?: reset ?: resets(header) ?: 60_000)
                }
            }
            code == 402 || (code == 400 && "credit balance" in body) -> f(Kind.CREDIT)
            code == 401 || (code == 400 && KEY.containsMatchIn(body)) -> f(Kind.AUTH)
            code == 413 || (code in listOf(400, 422) && LONG.containsMatchIn(body)) -> f(Kind.CONTEXT)
            code == 403 -> f(Kind.AUTH)
            code == 404 || (code == 400 && Regex("model.{0,60}(not found|decommissioned|does not exist|not supported)", RegexOption.IGNORE_CASE).containsMatchIn(body)) -> f(Kind.MODEL)
            // Una red de hotel o de bar desvía el pedido a su página de ingreso.
            code in 300..399 -> f(Kind.NETWORK)
            code == 408 || code >= 500 -> f(Kind.SERVER)
            else -> f(Kind.BAD)
        }
    }

    private val MESSAGE = Regex("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    /** El motivo en una línea. Se tapa todo lo largo que pueda ser parte de una clave. */
    internal fun said(body: String): String? = MESSAGE.find(body)?.groupValues?.get(1)?.replace(Regex("\\\\[nrt]|\\s+"), " ")?.replace("\\", "")
        ?.replace(Regex("\\S*[A-Za-z0-9_*.-]{16,}\\S*"), "…")?.trim()?.take(140)?.ifEmpty { null }

    fun midnight(now: Long, zone: String): Long = ZoneId.of(zone).let { z -> Instant.ofEpochMilli(now).atZone(z).toLocalDate().plusDays(1).atStartOfDay(z).toInstant().toEpochMilli() }

    /** «2m59.56s», «7.6s», «450ms». */
    fun duration(s: String): Long? {
        val parts = Regex("([0-9.]+)(ms|h|m|s)").findAll(s).toList()
        if (parts.isEmpty()) return null
        return parts.sumOf { (n, u) -> (n.toDoubleOrNull() ?: 0.0) * when (u) { "ms" -> 1.0; "s" -> 1000.0; "m" -> 60_000.0; else -> 3_600_000.0 } }.toLong()
    }
    private operator fun MatchResult.component1() = groupValues[1]
    private operator fun MatchResult.component2() = groupValues[2]

    private fun resets(header: (String) -> String?): Long? = listOf("requests", "tokens")
        .filter { header("x-ratelimit-remaining-$it")?.toDoubleOrNull() == 0.0 }
        .mapNotNull { header("x-ratelimit-reset-$it")?.let(::duration) }.maxOrNull()

    /** OpenRouter manda la hora exacta dentro del error. */
    private fun epoch(body: String): Long? = runCatching {
        JSONObject(body).getJSONObject("error").getJSONObject("metadata").getJSONObject("headers").getString("X-RateLimit-Reset").toLong()
    }.getOrNull()
}

/** OpenRouter cambia seguido qué modelos presta gratis. */
object FreeModels {
    /** Los [preferred] que sigan estando y, si faltan, los gratis más nuevos que aceptan herramientas. */
    fun pick(list: String, preferred: List<String>, now: Long): List<String> {
        val free = JSONObject(list).getJSONArray("data").let { a -> List(a.length()) { a.getJSONObject(it) } }.filter { m ->
            val p = m.optJSONArray("supported_parameters")
            m.optString("id").endsWith(":free") && p != null && (0 until p.length()).any { p.optString(it) == "tools" } && m.optLong("context_length") >= 32_000 &&
                (m.isNull("expiration_date") || runCatching { java.time.LocalDate.parse(m.optString("expiration_date").take(10)).toEpochDay() * 86_400_000 > now }.getOrDefault(false))
        }
        val ids = free.sortedByDescending { it.optLong("created") }.map { it.getString("id") }
        return (preferred.filter { it in ids } + ids).distinct().take(maxOf(2, preferred.size))
    }
}
