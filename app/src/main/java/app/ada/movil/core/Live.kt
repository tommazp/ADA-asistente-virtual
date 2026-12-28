package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue

/**
 * Una charla en vivo con Gemini: escucha y habla sin pasar por texto.
 * El audio entra a 16 kHz y sale a 24 kHz, los dos de 16 bits y un canal.
 */
class Live(private val key: String, private val base: String = BASE, private val models: List<String> = MODELS, private val out: Out) {
    enum class Trouble { NETWORK, KEY, LIMIT, REFUSED, OVER }
    class Call(val id: String, val name: String, val input: JSONObject)
    interface Out {
        fun onReady() {}
        fun onSound(pcm: ByteArray) {}
        /** Lo que se le entendió a la persona, de a pedacitos. */
        fun onHeard(text: String) {}
        fun onSaid(text: String) {}
        /** Le hablaron encima: lo que falta sonar ya no va. */
        fun onCut() {}
        /** Terminó de contestar. */
        fun onTurn() {}
        fun onCalls(calls: List<Call>) {}
        fun onDropped(ids: List<String>) {}
        /** Se terminó sin que se lo pidieran. [ready]: había llegado a abrir. */
        fun onEnd(why: Trouble, ready: Boolean) {}
    }

    private val queue = LinkedBlockingQueue<String>(1200)
    @Volatile private var socket: WebSocket? = null
    @Volatile private var closed = false
    @Volatile var ready = false; private set

    /** Abre en su propio hilo. */
    fun start(setup: (String) -> JSONObject) = Thread({ run(setup) }, "ada-vivo").apply { isDaemon = true }.start()

    private fun run(setup: (String) -> JSONObject) {
        var why = Trouble.NETWORK
        for (m in models) {
            if (closed) return
            val s = WebSocket("$base?key=${java.net.URLEncoder.encode(key, "UTF-8")}"); socket = s
            try {
                s.open(); s.send(JSONObject().put("setup", setup(m)).toString())
                while (!closed) read(JSONObject(s.next()), s)
                return
            } catch (e: Exception) { why = trouble(e) } finally { s.close() }
            if (closed) return
            // Solo si no aceptó ese modelo tiene sentido probar con el otro.
            if (ready || why != Trouble.REFUSED) break
        }
        if (!closed) { closed = true; queue.clear(); queue.offer(END); out.onEnd(why, ready) }
    }

    private fun read(o: JSONObject, s: WebSocket) {
        if (o.has("setupComplete") && !ready) { ready = true; Thread({ write(s) }, "ada-vivo-manda").apply { isDaemon = true }.start(); out.onReady() }
        o.optJSONObject("serverContent")?.let { c ->
            // Primero el corte: lo que venga en el mismo mensaje ya es de lo nuevo.
            if (c.optBoolean("interrupted")) out.onCut()
            c.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let(out::onHeard)
            c.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let(out::onSaid)
            c.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { p -> for (i in 0 until p.length()) p.optJSONObject(i)?.optJSONObject("inlineData")?.let { d ->
                if (d.optString("mimeType").let { it.isEmpty() || it.startsWith("audio/pcm") }) out.onSound(Base64.getDecoder().decode(d.optString("data"))) } }
            if (c.optBoolean("turnComplete")) out.onTurn()
        }
        o.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { a -> out.onCalls((0 until a.length()).map { a.getJSONObject(it) }.map { Call(it.optString("id"), it.getString("name"), it.optJSONObject("args") ?: JSONObject()) }) }
        o.optJSONObject("toolCallCancellation")?.optJSONArray("ids")?.let { a -> out.onDropped((0 until a.length()).map(a::getString)) }
    }

    /** Mandar puede tardar: el micrófono no espera a la red. */
    private fun write(s: WebSocket) { try { while (!closed) { val m = queue.take(); if (m === END) return; s.send(m) } } catch (e: Exception) { s.close() } }
    // Con la cola llena la conexión no da más: se corta y sigue el modo de siempre.
    private fun put(o: JSONObject) { if (!closed && !queue.offer(o.toString())) socket?.close() }

    fun hear(pcm: FloatArray) = realtime("audio", JSONObject().put("data", Base64.getEncoder().encodeToString(bytes(pcm))).put("mimeType", "audio/pcm;rate=16000"))
    fun see(jpeg: String) = realtime("video", JSONObject().put("data", jpeg).put("mimeType", "image/jpeg"))
    fun tell(text: String) = realtime("text", text)
    /** Se apagó el micrófono: que no se quede esperando el final de la frase. */
    fun mute() = realtime("audioStreamEnd", true)
    private fun realtime(what: String, v: Any) = put(JSONObject().put("realtimeInput", JSONObject().put(what, v)))
    fun answer(results: List<Pair<Call, JSONObject>>) = put(JSONObject().put("toolResponse", JSONObject().put("functionResponses", JSONArray(results.map { (c, r) -> JSONObject().put("id", c.id).put("name", c.name).put("response", r) }))))

    fun close() { if (closed) return; closed = true; queue.clear(); queue.offer(END); val s = socket; Thread({ s?.bye() }, "ada-vivo-cierra").start() }

    companion object {
        const val BASE = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        val MODELS = listOf("gemini-4-live", "gemini-live-1")
        const val RATE = 24_000
        /** Las que se ofrecen: nombre en Google y cómo suena. */
        val VOICES = listOf("Aoede" to "Fresca", "Sulafat" to "Cálida", "Leda" to "Joven", "Laomedeia" to "Alegre", "Achernar" to "Suave", "Callirrhoe" to "Relajada", "Puck" to "Animada", "Achird" to "Amistosa")
        private const val END = ""

        fun bytes(f: FloatArray) = ByteArray(f.size * 2).also { b -> for (i in f.indices) { val v = (f[i] * 32767f).toInt().coerceIn(-32768, 32767); b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() } }

        fun setup(model: String, voice: String, system: String, tools: JSONArray = JSONArray(), search: Boolean = false, /** Cuánto silencio es haber terminado. */ silence: Int = 650): JSONObject {
            val t = JSONArray(); if (search) t.put(JSONObject().put("googleSearch", JSONObject())); if (tools.length() > 0) t.put(JSONObject().put("functionDeclarations", declare(tools)))
            return JSONObject().put("model", "models/$model")
                .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO")).put("speechConfig", JSONObject().put("languageCode", "es").put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("inputAudioTranscription", JSONObject()).put("outputAudioTranscription", JSONObject())
                // Que una respiración en medio de la frase no cuente como haber terminado.
                .put("realtimeInputConfig", JSONObject().put("automaticActivityDetection", JSONObject().put("prefixPaddingMs", 200).put("endOfSpeechSensitivity", "END_SENSITIVITY_LOW").put("silenceDurationMs", silence)))
                .put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
                .also { if (t.length() > 0) it.put("tools", t) }
        }

        /** Las mismas herramientas de siempre, como las pide Gemini. Espera el resultado antes de seguir hablando. */
        fun declare(defs: JSONArray) = JSONArray().apply { for (i in 0 until defs.length()) { val d = defs.getJSONObject(i); val s = d.optJSONObject("input_schema")
            put(JSONObject().put("name", d.getString("name")).put("description", d.optString("description")).put("behavior", "BLOCKING").also { if ((s?.optJSONObject("properties")?.length() ?: 0) > 0) it.put("parameters", schema(s!!)) }) } }
        private fun schema(s: JSONObject): JSONObject = JSONObject().put("type", s.optString("type", "string").uppercase()).apply {
            s.optString("description").takeIf { it.isNotEmpty() }?.let { put("description", it) }
            s.optJSONArray("enum")?.let { put("enum", it) }; s.optJSONArray("required")?.takeIf { it.length() > 0 }?.let { put("required", it) }
            s.optJSONObject("items")?.let { put("items", schema(it)) }
            s.optJSONObject("properties")?.takeIf { it.length() > 0 }?.let { p -> put("properties", JSONObject().apply { p.keys().forEach { k -> put(k, schema(p.getJSONObject(k))) } }) }
        }

        /** La frase que va diciendo, para mostrar grande. */
        fun tail(s: String): String { val t = s.trim(); var i = t.length - 2; while (i > 0) { if (t[i] in ".!?…" && t[i + 1] == ' ') return t.substring(i + 2); i-- }; return t }

        fun trouble(e: Exception): Trouble = when (e) {
            is WebSocket.Refused -> when (e.status) { 401, 403 -> Trouble.KEY; 429 -> Trouble.LIMIT; 400, 404 -> Trouble.REFUSED; else -> Trouble.NETWORK }
            is WebSocket.Closed -> e.reason.lowercase().let { r -> when {
                "api key" in r || "api_key" in r || "unauthenticated" in r || "permission" in r -> Trouble.KEY
                "quota" in r || "exhausted" in r || "rate limit" in r || "billing" in r -> Trouble.LIMIT
                e.code == 1000 || e.code == 1001 || "deadline" in r || "aborted" in r -> Trouble.OVER
                e.code in setOf(1002, 1003, 1007, 1008) -> Trouble.REFUSED
                else -> Trouble.NETWORK } }
            else -> Trouble.NETWORK
        }
        fun explain(t: Trouble) = when (t) {
            Trouble.NETWORK -> "No pude conectarme con Gemini Live. Mientras tanto sigo como siempre."
            Trouble.KEY -> "Google no aceptó la clave de Gemini para la charla en vivo. Revisala en Conexiones."
            Trouble.LIMIT -> "Se terminó el uso gratis de Gemini Live por ahora. Mientras tanto sigo como siempre."
            Trouble.REFUSED -> "Gemini Live no quiso abrir con esta clave. Mientras tanto sigo como siempre."
            Trouble.OVER -> "Se cerró la charla en vivo. Sigo como siempre."
        }
    }
}
