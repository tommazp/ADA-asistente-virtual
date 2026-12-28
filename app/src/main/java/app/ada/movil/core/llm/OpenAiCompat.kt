package app.ada.movil.core.llm

import app.ada.movil.core.Claude
import app.ada.movil.core.objects
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** Las conexiones abiertas de una IA, para poder cortarlas desde otro hilo. */
internal class Wires {
    private val open: MutableSet<HttpURLConnection> = ConcurrentHashMap.newKeySet()
    fun abort() = open.forEach { c -> runCatching { c.disconnect() } }

    fun <T> post(url: String, headers: Map<String, String>, body: JSONObject, connect: Int, read: Int, zone: String, now: Long, use: (InputStream) -> T): T {
        val c = URL(url).openConnection() as HttpURLConnection
        open += c; var ok = false
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.instanceFollowRedirects = false
            c.connectTimeout = connect; c.readTimeout = read
            c.setRequestProperty("content-type", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code != 200) throw Errors.classify(code, c.errorStream?.use { it.readBytes().decodeToString() } ?: "", c::getHeaderField, now, zone)
            return c.inputStream.use(use).also { ok = true }
        } catch (e: SocketTimeoutException) {
            // No llegar a conectar es un problema de red; conectar y que no conteste, del servicio.
            throw Failure(if (e.message?.contains("connect", true) == true) Kind.NETWORK else Kind.TIMEOUT)
        } catch (e: IOException) {
            throw Failure(Kind.NETWORK, null, e.javaClass.simpleName)
        } catch (e: JSONException) {
            throw Failure(Kind.SERVER, null, "respuesta dañada")
        } finally {
            // Si salió bien queda abierta: el próximo pedido se ahorra volver a conectar.
            open -= c; if (!ok) c.disconnect()
        }
    }
}

/** Un solo cliente para todas las IA que hablan el formato de chat de OpenAI. */
class OpenAiCompat(
    override val spec: Spec,
    private val key: String,
    private val base: String = spec.base,
    override val models: List<String> = spec.models,
    private val stamp: (Long) -> String = { it.toString() },
    private val connect: Int = 5_000,
    private val read: Int = 25_000,
    private val clock: () -> Long = System::currentTimeMillis,
) : Provider {
    private val wires = Wires()
    override fun abort() = wires.abort()

    override fun chat(r: Request, out: Stream): Answer {
        val body = JSONObject().put("model", r.model).put("stream", true).put("max_tokens", r.maxTokens ?: spec.maxTokens)
            .put("messages", Wire.openAi(r.system, r.messages, stamp, { r.plain || (spec.signed && it.provider != "${spec.id}|${r.model}") }, r.images))
        if (r.tools.length() > 0) body.put("tools", Wire.openAiTools(r.tools))
        // Nemotron razona siempre, salvo que se le pida que no: para charlar, que conteste de una.
        if (spec.id == "nvidia") body.put("chat_template_kwargs", JSONObject().put("enable_thinking", r.deep || r.effort != Effort.FAST))
        if (spec.graded) body.put("reasoning_effort", when (r.effort) { Effort.FAST -> "low"; Effort.MEDIUM -> "medium"; Effort.HIGH -> "high" })
        return wires.post("$base/chat/completions", mapOf("authorization" to "Bearer $key", "accept" to "text/event-stream"), body, connect, if (r.deep || r.effort == Effort.HIGH) read * 3 else if (r.effort == Effort.MEDIUM) read * 2 else read, spec.zone, clock()) { read(it, out) }
    }

    /** Le hace escuchar un audio corto y devuelve lo que contesta. */
    fun hear(model: String, wav: ByteArray, ask: String): String {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", ask)).put(JSONObject().put("type", "input_audio").put("input_audio", JSONObject().put("data", java.util.Base64.getEncoder().encodeToString(wav)).put("format", "wav")))
        val body = JSONObject().put("model", model).put("stream", true).put("max_tokens", 3000).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        if (spec.graded) body.put("reasoning_effort", "low")
        val quiet = object : Stream { override fun onText(delta: String) {}; override fun onStatus(status: String) {}; override fun cancelled() = false }
        return wires.post("$base/chat/completions", mapOf("authorization" to "Bearer $key", "accept" to "text/event-stream"), body, connect, read, spec.zone, clock()) { read(it, quiet) }.text
    }

    private class Part(var id: String = "", var name: String = "", val args: StringBuilder = StringBuilder(), var extra: String? = null)

    private fun read(input: InputStream, out: Stream): Answer {
        val text = StringBuilder(); val parts = ArrayList<Part>(); var finish: String? = null
        val think = ThinkFilter { text.append(it); out.onText(it) }
        input.bufferedReader().use { r ->
            while (true) {
                val data = Claude.nextEvent(r) ?: break
                if (out.cancelled()) throw IOException("cancelado")
                if (data.trim() == "[DONE]") { finish = finish ?: "stop"; break }
                val e = JSONObject(data)
                e.optJSONObject("error")?.let { err -> throw Errors.classify(err.optInt("code", 502), data, { null }, clock(), spec.zone) }
                val c = e.optJSONArray("choices")?.optJSONObject(0) ?: continue
                val d = c.optJSONObject("delta")
                if (d != null && !d.isNull("content")) d.optString("content").let { if (it.isNotEmpty()) think.push(it) }
                d?.optJSONArray("tool_calls")?.objects()?.forEach { t ->
                    val id = if (t.isNull("id")) "" else t.optString("id")
                    // Algunos servicios mandan todas las acciones con el mismo índice y solo cambia el id.
                    val i = t.optInt("index", if (id.isEmpty()) parts.size - 1 else parts.size)
                    var p = parts.getOrNull(i)
                    if (p == null || (id.isNotEmpty() && p.id.isNotEmpty() && id != p.id)) { if (parts.isEmpty()) out.onStatus("Haciéndolo…"); p = Part(); parts += p }
                    if (id.isNotEmpty()) p.id = id
                    t.optJSONObject("function")?.let { f ->
                        if (!f.isNull("name") && p.name.isEmpty()) p.name = f.optString("name")
                        if (!f.isNull("arguments")) p.args.append(f.get("arguments").toString())
                    }
                    t.optJSONObject("extra_content")?.let { p.extra = it.toString() }
                }
                if (!c.isNull("finish_reason")) finish = c.optString("finish_reason").ifEmpty { finish }
            }
        }
        think.end()
        if (finish == null) throw IOException("stream cortado")
        val calls = parts.filter { it.name.isNotEmpty() }.mapIndexed { i, p -> Call(p.id.ifEmpty { "ada_${clock()}_$i" }, p.name, p.args.toString().trim(), p.extra) }
        if (finish == "content_filter" && text.isBlank()) { val no = "Con eso no te puedo ayudar."; out.onText(no); return Answer(no, emptyList()) }
        if (text.isBlank() && calls.isEmpty()) throw Failure(Kind.SERVER, null, "respuesta vacía ($finish)")
        // Llegó al tope: que no parezca que terminó.
        if (finish == "length" && calls.isEmpty()) { out.onText(MORE); text.append(MORE) }
        return Answer(text.toString().trim(), calls)
    }
}

/** Algunos modelos abiertos escriben su razonamiento entre etiquetas; eso no se lee en voz alta. */
internal class ThinkFilter(private val emit: (String) -> Unit) {
    private val buf = StringBuilder(); private var inside = false
    fun push(s: String) {
        buf.append(s)
        while (true) {
            val tag = if (inside) "</think>" else "<think>"
            val i = buf.indexOf(tag)
            if (i >= 0) { if (!inside && i > 0) emit(buf.substring(0, i)); buf.delete(0, i + tag.length); inside = !inside; continue }
            // Se guarda el final si puede ser el comienzo de una etiqueta.
            val keep = (minOf(tag.length - 1, buf.length) downTo 1).firstOrNull { tag.startsWith(buf.substring(buf.length - it)) } ?: 0
            if (buf.length > keep) { if (!inside) emit(buf.substring(0, buf.length - keep)); buf.delete(0, buf.length - keep) }
            return
        }
    }
    fun end() { if (!inside && buf.isNotEmpty()) emit(buf.toString()); buf.clear() }
}
