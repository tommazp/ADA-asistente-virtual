package app.ada.movil.core

import app.ada.movil.core.llm.*
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.net.URL

/** Un error que se le puede leer en voz alta a la persona. */
open class AdaError(message: String, val fatal: Boolean = false) : Exception(message)
class Cancelled : Exception()

/** Lo que ADA puede hacer en el teléfono. */
interface Tools {
    fun definitions(): JSONArray
    /** Devuelve el resultado para la IA; lanza [IllegalArgumentException] si los datos no sirven. */
    fun run(name: String, input: JSONObject): String
    /** Las imágenes que dejó lo último que se hizo; al pedirlas, se vacía. */
    fun pictures(): List<Picture> = emptyList()
}

/** Una imagen para mostrar en la charla. [look]: la IA también tiene que verla. */
class Picture(val name: String, val look: Boolean = false)

class Reply(val text: String, val links: List<Pair<String, String>>, val images: List<String> = emptyList())

/**
 * Claude por la Messages API, en streaming.
 *
 * Se llama por HTTP directo porque el SDK oficial para Java (58 MB) está pensado
 * para servidores. Sus bloques de razonamiento solo valen dentro del mismo turno y
 * sin tocar nada de lo anterior: por eso [Answer.raw] viaja aparte y no se guarda.
 */
class Claude(
    private val key: String,
    model: String,
    private val base: String = Specs.of("claude").base,
    private val stamp: (Long) -> String = { it.toString() },
    private val connect: Int = 5_000,
    private val read: Int = 25_000,
    private val clock: () -> Long = System::currentTimeMillis,
) : Provider {
    override val spec = Specs.of("claude")
    override val models = listOf(model)
    override val light = "claude-haiku-5-5"
    private val wires = Wires()
    /** Donde corren las búsquedas de Claude; dura lo que el turno. */
    private var container: String? = null
    override fun abort() = wires.abort()

    private class Paused(val content: JSONArray, val text: String, val links: List<Pair<String, String>>) : Exception()

    override fun chat(r: Request, out: Stream): Answer {
        if (r.plain || r.messages.none { it.raw != null }) container = null
        val messages = Wire.claude(if (r.plain) r.messages.map { it.copy(raw = null) } else r.messages, stamp, r.images)
        // Las búsquedas largas llegan en partes: se sigue hasta que termina.
        val parts = JSONArray(); val said = ArrayList<String>(); val links = ArrayList<Pair<String, String>>()
        repeat(MAX_PARTS) {
            try {
                val a = once(r, messages, out)
                a.raw?.objects0()?.forEach { parts.put(it) }
                return Answer((said + a.text).filter { it.isNotEmpty() }.joinToString("\n"), a.calls, (links + a.links).map { it.second to it.first }, parts.takeIf { a.raw != null })
            } catch (p: Paused) {
                messages.put(JSONObject().put("role", "assistant").put("content", p.content)); parts.put(p.content); said += p.text; links += p.links
            }
        }
        throw Failure(Kind.SERVER, null, "demasiadas pausas")
    }

    private fun once(r: Request, messages: JSONArray, out: Stream): Answer {
        // Haiku no admite modelo de respaldo.
        val fallbacks = !r.model.contains("haiku")
        val body = JSONObject().put("model", r.model).put("max_tokens", r.maxTokens ?: spec.maxTokens).put("stream", true).put("messages", messages)
            .put("output_config", JSONObject().put("effort", when (r.effort) { Effort.FAST -> "low"; Effort.MEDIUM -> "medium"; Effort.HIGH -> "high" })).put("cache_control", JSONObject().put("type", "ephemeral"))
        if (r.system.isNotEmpty()) body.put("system", r.system)
        if (r.tools.length() > 0) body.put("tools", JSONArray().put(JSONObject().put("type", "web_search_20260318").put("name", "web_search").put("max_uses", 5)).also { a -> r.tools.objects().forEach { a.put(it) } })
        if (fallbacks) body.put("fallbacks", "default")
        container?.let { body.put("container", it) }
        val headers = HashMap(mapOf("anthropic-version" to "2026-10-21", "x-api-key" to key))
        if (fallbacks) headers["anthropic-beta"] = "server-side-fallback-2026-07-01"
        return wires.post("$base/v1/messages", headers, body, connect, if (r.effort == Effort.HIGH) read * 3 else if (r.effort == Effort.MEDIUM) read * 2 else read, spec.zone, clock()) { read(it, out) }
    }

    private fun read(input: InputStream, out: Stream): Answer {
        val blocks = sortedMapOf<Int, JSONObject>()
        val partial = HashMap<Int, StringBuilder>()
        val text = StringBuilder()
        val links = ArrayList<Pair<String, String>>()
        var stop: String? = null
        var done = false
        input.bufferedReader().use { r ->
            while (!done) {
                val data = nextEvent(r) ?: break
                if (out.cancelled()) throw IOException("cancelado")
                val e = JSONObject(data)
                when (e.optString("type")) {
                    "message_start" -> e.getJSONObject("message").optJSONObject("container")?.optString("id")?.let { if (it.isNotEmpty()) container = it }
                    "content_block_start" -> {
                        val i = e.getInt("index"); val b = e.getJSONObject("content_block")
                        blocks[i] = b
                        when (b.optString("type")) {
                            "text" -> {
                                if (text.isNotEmpty() && !text.last().isWhitespace() && previousIsNotText(blocks, i)) { text.append('\n'); out.onText("\n") }
                                val first = b.optString("text")
                                if (first.isNotEmpty()) { text.append(first); out.onText(first) }
                            }
                            "server_tool_use" -> if (b.optString("name") == "web_search") out.onStatus("Buscando en internet…")
                            "tool_use" -> { partial[i] = StringBuilder(); out.onStatus("Haciéndolo…") }
                        }
                        if (b.optString("type") == "server_tool_use") partial[i] = StringBuilder()
                    }
                    "content_block_delta" -> {
                        val i = e.getInt("index"); val d = e.getJSONObject("delta"); val b = blocks[i] ?: continue
                        when (d.optString("type")) {
                            "text_delta" -> { val s = d.getString("text"); b.put("text", b.optString("text") + s); text.append(s); out.onText(s) }
                            "input_json_delta" -> partial.getOrPut(i) { StringBuilder() }.append(d.getString("partial_json"))
                            "thinking_delta" -> b.put("thinking", b.optString("thinking") + d.getString("thinking"))
                            "signature_delta" -> b.put("signature", d.getString("signature"))
                            "citations_delta" -> {
                                val cit = d.getJSONObject("citation")
                                b.put("citations", (b.optJSONArray("citations") ?: JSONArray()).put(cit))
                                val u = cit.optString("url")
                                if (u.startsWith("https://") || u.startsWith("http://")) links += u to (if (cit.isNull("title")) "" else cit.optString("title")).ifBlank { URL(u).host }
                            }
                        }
                    }
                    "content_block_stop" -> {
                        val i = e.getInt("index"); val raw = partial.remove(i)
                        if (raw != null && raw.isNotEmpty()) blocks[i]?.put("input", try { JSONObject(raw.toString()) } catch (x: JSONException) { throw Failure(Kind.SERVER, null, "herramienta dañada") })
                    }
                    "message_delta" -> {
                        val d = e.getJSONObject("delta")
                        if (!d.isNull("stop_reason")) stop = d.getString("stop_reason")
                        d.optJSONObject("container")?.optString("id")?.let { if (it.isNotEmpty()) container = it }
                    }
                    "message_stop" -> done = true
                    "error" -> throw Failure(Kind.SERVER, null, e.optJSONObject("error")?.optString("type") ?: "")
                }
            }
        }
        if (!done) throw IOException("stream cortado")
        val content = sendable(blocks.values.toList())
        val calls = content.objects().filter { it.optString("type") == "tool_use" }.map { Call(it.getString("id"), it.getString("name"), (it.optJSONObject("input") ?: JSONObject()).toString()) }
        return when (stop) {
            "tool_use" -> Answer(text.toString().trim(), calls, links, JSONArray().put(content))
            "pause_turn" -> throw Paused(content, text.toString().trim(), links)
            // No se le pide a otra IA lo que esta decidió no contestar.
            "refusal" -> { val no = "Con eso no te puedo ayudar."; out.onText(if (text.isEmpty()) no else " $no"); Answer("$text $no".trim(), emptyList()) }
            "model_context_window_exceeded" -> throw Failure(Kind.CONTEXT)
            "max_tokens" -> if (text.isBlank()) throw Failure(Kind.SERVER, null, "respuesta vacía ($stop)") else { out.onText(MORE); Answer((text.toString() + MORE).trim(), emptyList(), links) }
            else -> if (text.isBlank()) throw Failure(Kind.SERVER, null, "respuesta vacía ($stop)") else Answer(text.toString().trim(), emptyList(), links)
        }
    }

    private fun previousIsNotText(blocks: Map<Int, JSONObject>, i: Int) = blocks[i - 1]?.optString("type") != "text"
    private fun JSONArray.objects0() = (0 until length()).map { getJSONArray(it) }

    companion object {
        private const val MAX_PARTS = 5

        internal fun nextEvent(r: BufferedReader): String? {
            val data = StringBuilder()
            while (true) {
                val line = r.readLine() ?: return null
                if (line.isEmpty()) { if (data.isNotEmpty()) return data.toString() }
                else if (line.startsWith("data:")) { if (data.isNotEmpty()) data.append('\n'); data.append(line.substring(5).trimStart()) }
            }
        }

        /** Si respondió un modelo de respaldo, lo anterior al cambio no se puede reenviar completo. */
        internal fun sendable(blocks: List<JSONObject>): JSONArray {
            val cut = blocks.indexOfLast { it.optString("type") == "fallback" }
            val done = blocks.filter { it.optString("type").endsWith("_tool_result") }.map { it.optString("tool_use_id") }.toSet()
            val out = JSONArray()
            blocks.forEachIndexed { i, b ->
                val type = b.optString("type")
                if (type == "text" && b.optString("text").isEmpty()) return@forEachIndexed
                val drop = i < cut && (type in setOf("thinking", "redacted_thinking", "tool_use") || (type == "server_tool_use" && b.optString("id") !in done))
                if (!drop) out.put(b)
            }
            return out
        }
    }
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
