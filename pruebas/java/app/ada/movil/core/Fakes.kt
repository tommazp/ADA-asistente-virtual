package app.ada.movil.core

import app.ada.movil.core.llm.*
import com.sun.net.httpserver.HttpServer
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** Un servicio de mentira: contesta lo que se le encola y anota lo que recibe. */
class FakeServer : AutoCloseable {
    class Got(val path: String, val headers: Map<String, String>, val raw: String) { val body get() = JSONObject(raw); fun messages() = body.getJSONArray("messages").objects() }
    class Say(val code: Int, val body: String, val headers: Map<String, String> = emptyMap(), val delay: Long = 0)
    val got = ArrayList<Got>(); val answers = ArrayDeque<Say>()
    private val pool = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = pool
        createContext("/") { x ->
            got += Got(x.requestURI.toString(), x.requestHeaders.map { it.key.lowercase() to it.value.first() }.toMap(), x.requestBody.readBytes().decodeToString())
            val a = answers.removeFirst(); if (a.delay > 0) runCatching { Thread.sleep(a.delay) }
            runCatching { a.headers.forEach { (k, v) -> x.responseHeaders.add(k, v) }; val b = a.body.toByteArray(); x.sendResponseHeaders(a.code, b.size.toLong()); x.responseBody.use { it.write(b) } }
        }
        start()
    }
    val url = "http://127.0.0.1:${server.address.port}"
    fun say(code: Int, body: String, vararg h: Pair<String, String>, delay: Long = 0) { answers += Say(code, body, h.toMap(), delay) }
    override fun close() { server.stop(0); pool.shutdownNow() }
}

class MemoryStore : ChatStore {
    val all = ArrayList<Msg>(); var sum: Summary? = null
    override fun messages() = all.filter { it.at > (sum?.until ?: 0) }
    override fun add(list: List<Msg>) { all += list }
    override fun summary() = sum
    override fun summarize(s: Summary) { sum = s }
}

class FakeTools : Tools {
    val ran = ArrayList<String>()
    override fun definitions() = JSONArray().put(JSONObject().put("name", "linterna").put("description", "d").put("eager_input_streaming", true)
        .put("input_schema", JSONObject().put("type", "object").put("properties", JSONObject().put("on", JSONObject().put("type", "boolean")))))
    override fun run(name: String, input: JSONObject): String { ran += "$name$input"; if (input.has("mal")) throw IllegalArgumentException("dato malo"); return if (name == "estado_del_telefono") "Batería 80 %, sin cargar. Volumen 40 %. Pantalla desbloqueada." else "Hecho" }
}

class FakeEar : Stream {
    val heard = StringBuilder(); val status = ArrayList<String>(); var cancel = false
    override fun onText(delta: String) { heard.append(delta) }
    override fun onStatus(status: String) { this.status += status }
    override fun cancelled() = cancel
}

/** Respuestas en el formato de OpenAI. */
object Oa {
    private fun chunk(delta: JSONObject, finish: String? = null) = "data: " + JSONObject().put("choices", JSONArray().put(JSONObject().put("index", 0).put("delta", delta).put("finish_reason", finish ?: JSONObject.NULL))) + "\n\n"
    fun text(s: String) = s.split(Regex("(?<= )")).joinToString("") { chunk(JSONObject().put("content", it)) } + chunk(JSONObject(), "stop") + "data: [DONE]\n\n"
    fun full(s: String) = chunk(JSONObject().put("content", s)) + chunk(JSONObject(), "length") + "data: [DONE]\n\n"
    fun cut(s: String) = chunk(JSONObject().put("content", s))
    fun call(name: String, args: String, id: String = "c1", sig: String? = null): String {
        fun d(f: JSONObject, first: Boolean) = JSONObject().put("tool_calls", JSONArray().put(JSONObject().put("index", 0).put("function", f).apply { if (first) { put("id", id).put("type", "function"); sig?.let { put("extra_content", JSONObject("""{"google":{"thought_signature":"$it"}}""")) } } }))
        val m = args.length / 2
        return chunk(d(JSONObject().put("name", name).put("arguments", args.take(m)), true)) + chunk(d(JSONObject().put("arguments", args.drop(m)), false)) + chunk(JSONObject(), "tool_calls") + "data: [DONE]\n\n"
    }
}
