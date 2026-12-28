package app.ada.movil.core.llm

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Una acción pedida por la IA. [extra] es la firma que Gemini exige recibir de vuelta. */
class Call(val id: String, val name: String, val args: String, val extra: String? = null) {
    /** null si la IA mandó datos que no son un objeto JSON. */
    fun input(): JSONObject? = if (args.isBlank()) JSONObject() else runCatching { JSONObject(args) }.getOrNull()
}

/** Un mensaje de la charla en formato propio; recién se traduce al de cada IA cuando se envía. */
data class Msg(
    /** user, assistant o tool. */
    val role: String,
    val text: String,
    val at: Long,
    val calls: List<Call> = emptyList(),
    val callId: String? = null,
    val failed: Boolean = false,
    val provider: String? = null,
    val id: String = UUID.randomUUID().toString(),
    /** Respuesta original de Claude: hace falta devolverla igual, pero solo mientras dura el turno. */
    val raw: JSONArray? = null,
    /** Imágenes de este mensaje: nombres de archivos guardados en el teléfono. */
    val images: List<String> = emptyList(),
    /** De qué charla es; vacío, la primera. */
    val chat: String = "",
) {
    val tokens: Int get() = tokens(text) + calls.sumOf { tokens(it.name) + tokens(it.args) } + 6

    companion object {
        fun tokens(s: String) = Math.ceil(s.length / 3.5).toInt()

        fun callsToJson(c: List<Call>) = JSONArray().apply { c.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("args", it.args).putOpt("extra", it.extra)) } }
        fun callsFromJson(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { i ->
            a.getJSONObject(i).let { Call(it.getString("id"), it.getString("name"), it.getString("args"), if (it.has("extra")) it.getString("extra") else null) }
        }
    }
}
