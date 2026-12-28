package app.ada.movil.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Voz natural (y, si se activa, transcripción más precisa) con ElevenLabs. */
class ElevenLabs(private val key: () -> String, private val base: String = BASE) {
    class Problem(message: String, val fatal: Boolean) : Exception(message)

    /** Entrega audio PCM de 16 bits, mono, a [RATE] Hz, a medida que llega. */
    fun speak(text: String, voice: String, expressive: Boolean, previous: String, onAudio: (ByteArray) -> Unit, cancelled: () -> Boolean) {
        if (expressive && !noTurbo) try { return stream("eleven_v4_turbo", text, voice, previous, onAudio, cancelled) }
            // La versión rápida puede no estar en todas las cuentas: queda la común.
            catch (e: Unsupported) { noTurbo = true }
        try { stream(if (expressive) "eleven_v4" else "eleven_flash_v2_5", text, voice, previous, onAudio, cancelled) } catch (e: Unsupported) { throw Problem("ElevenLabs no respondió (400).", false) }
    }

    private class Unsupported : Exception()
    @Volatile private var noTurbo = false

    private fun stream(model: String, text: String, voice: String, previous: String, onAudio: (ByteArray) -> Unit, cancelled: () -> Boolean) {
        val body = JSONObject().put("text", text).put("model_id", model).put("language_code", "es")
        // Flash habla apurada; las v4 no aceptan ni velocidad ni texto anterior.
        if (model.startsWith("eleven_flash")) { body.put("voice_settings", JSONObject().put("speed", 0.93)); if (previous.isNotEmpty()) body.put("previous_text", previous) }
        val c = open("/v1/text-to-speech/$voice/stream?output_format=pcm_$RATE"); var whole200 = false
        try {
            // Si no arranca pronto, conviene que conteste otra voz antes que un silencio.
            c.connectTimeout = 3000; c.readTimeout = 6000
            c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            check(c, model)
            c.inputStream.use { s ->
                val buf = ByteArray(4800); var n = 0
                while (!cancelled()) {
                    val r = s.read(buf, n, buf.size - n)
                    if (r < 0) { whole200 = true; break }
                    n += r
                    // De a muestras enteras: un byte suelto convierte la voz en ruido.
                    val whole = n and 1.inv()
                    if (whole >= 2400) { onAudio(buf.copyOf(whole)); if (n > whole) buf[0] = buf[whole]; n -= whole }
                }
                if (n > 1 && !cancelled()) onAudio(buf.copyOf(n and 1.inv()))
            }
        } finally {
            // Si llegó entero, la conexión queda abierta y la próxima frase arranca antes.
            if (!whole200) c.disconnect()
        }
    }

    fun transcribe(audio: FloatArray): String {
        if (!noNewEars) try { return transcribe(audio, "scribe_v3") } catch (e: Unsupported) { noNewEars = true }
        return try { transcribe(audio, "scribe_v2") } catch (e: Unsupported) { throw Problem("ElevenLabs no respondió (400).", false) }
    }
    @Volatile private var noNewEars = false

    private fun transcribe(audio: FloatArray, model: String): String {
        val edge = "ada" + System.nanoTime()
        val c = open("/v1/speech-to-text")
        try {
            c.readTimeout = 6000
            c.setRequestProperty("content-type", "multipart/form-data; boundary=$edge")
            c.outputStream.buffered().use { o ->
                fun field(n: String, v: String) = o.write("--$edge\r\ncontent-disposition: form-data; name=\"$n\"\r\n\r\n$v\r\n".toByteArray())
                field("model_id", model); field("language_code", "es"); field("file_format", "pcm_s16le_16"); field("tag_audio_events", "false")
                o.write("--$edge\r\ncontent-disposition: form-data; name=\"file\"; filename=\"a.pcm\"\r\ncontent-type: application/octet-stream\r\n\r\n".toByteArray())
                o.write(pcm(audio)); o.write("\r\n--$edge--\r\n".toByteArray())
            }
            check(c, model)
            return JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).getString("text").trim()
        } finally {
            c.disconnect()
        }
    }

    /** Una voz recién inventada, para oírla antes de quedársela. */
    class Draft(val id: String, val audio: ByteArray)

    /** Inventa voces a partir de una descripción. Gasta créditos por el texto de muestra. */
    fun design(about: String, sample: String): List<Draft> {
        val c = open("/v1/text-to-voice/design?output_format=pcm_$RATE")
        try {
            c.readTimeout = 90_000; c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(JSONObject().put("voice_description", about).put("model_id", "eleven_ttv_v4").put("text", sample).toString().toByteArray()) }
            check(c, making = true)
            val a = JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).getJSONArray("previews")
            return (0 until a.length()).map { a.getJSONObject(it) }.map { Draft(it.getString("generated_voice_id"), java.util.Base64.getMimeDecoder().decode(it.getString("audio_base_64"))) }.filter { it.audio.size > 1 }
        } finally { c.disconnect() }
    }

    /** Guarda la elegida en la cuenta y devuelve su identificador. */
    fun adopt(draft: String, name: String, about: String): String {
        val c = open("/v1/text-to-voice")
        try {
            c.readTimeout = 60_000; c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(JSONObject().put("voice_name", name).put("voice_description", about).put("generated_voice_id", draft).toString().toByteArray()) }
            check(c, making = true)
            return JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).getString("voice_id").also { if (!it.matches(Regex("[A-Za-z0-9]{10,40}"))) throw Problem("ElevenLabs contestó algo raro.", false) }
        } finally { c.disconnect() }
    }

    /** Créditos que quedan y los del mes. null si la clave no deja verlos. */
    fun credits(): Pair<Int, Int>? {
        val c = (URL("$base/v1/user/subscription").openConnection() as HttpURLConnection).apply { connectTimeout = 5000; readTimeout = 10000; setRequestProperty("xi-api-key", key()) }
        return try { if (c.responseCode != 200) null else JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).let { val all = it.getInt("character_limit"); (all - it.getInt("character_count")).coerceAtLeast(0) to all } } catch (e: Exception) { null } finally { c.disconnect() }
    }

    class Found(val id: String, val name: String, val about: String)

    /** Las voces de mujer que tiene la cuenta. Si la clave no tiene permiso para listarlas, null. */
    fun mine(): List<Found>? {
        val c = (URL("$base/v1/voices").openConnection() as HttpURLConnection).apply { connectTimeout = 5000; readTimeout = 15000; setRequestProperty("xi-api-key", key()) }
        return try {
            if (c.responseCode != 200) return null
            val a = JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).getJSONArray("voices")
            (0 until a.length()).map { a.getJSONObject(it) }.filter { val g = it.optJSONObject("labels")?.optString("gender").orEmpty(); g != "male" && it.optString("voice_id").matches(Regex("[A-Za-z0-9]{10,40}")) }
                .filter { it.optString("category") in listOf("cloned", "generated") }
                .map { v -> Found(v.getString("voice_id"), v.optString("name").take(40), "hecha por vos") }.take(40)
        } catch (e: Exception) { null } finally { c.disconnect() }
    }

    private fun open(path: String) = (URL(base + path).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; doOutput = true; connectTimeout = 5000; readTimeout = 15000
        setRequestProperty("xi-api-key", key())
    }

    private fun check(c: HttpURLConnection, model: String = "", /** Está creando una voz, no usándola. */ making: Boolean = false) {
        val code = c.responseCode
        if (code == 200) return
        val raw = c.errorStream?.use { it.readBytes().decodeToString() } ?: ""
        val m = raw.lowercase()
        if (model in listOf("eleven_v4_turbo", "scribe_v3") && (code == 400 || code == 403 || code == 422) && "model" in m && "quota" !in m) throw Unsupported()
        throw when {
            "quota" in m -> Problem("Se terminaron los créditos de ElevenLabs.", true)
            making && ("voice_limit" in m || "maximum amount of custom voices" in m) -> Problem("Ya tenés todas las voces que deja tu plan. Borrá una en ElevenLabs y probá de nuevo.", true)
            code == 402 || "paid_plan" in m || "free_users" in m || "subscription" in m || "upgrade" in m -> Problem(if (making) "ElevenLabs no deja crear voces con tu plan." else "Esta voz necesita un plan pago de ElevenLabs.", true)
            "permission" in m -> Problem(if (making) "A tu clave de ElevenLabs le falta el permiso para crear voces. Activalo ahí o creá una clave con acceso completo." else "A tu clave de ElevenLabs le falta el permiso de texto a voz.", true)
            code == 401 -> Problem("La clave de ElevenLabs no es válida.", true)
            code == 404 -> Problem("ElevenLabs ya no ofrece esta voz.", true)
            else -> Problem("ElevenLabs no respondió ($code).", false)
        }
    }

    companion object {
        const val BASE = "https://api.elevenlabs.io"
        /** Voces que se ofrecían antes: unas vencen el 31/12/2026 y otras piden un plan pago. Quien tenía una pasa a las de adentro. */
        val GONE = setOf("EXAVITQu4vr4xnSDxMaL", "cgSgspJ2msm6clMCkdW9", "hpp4J3VqNfWAUOO0d1Us", "FGY2WhTYpPnrIDTdsKH5", "F3pPb09f6SpwgQJHax6h", "OZ0L6eISlOejga3XjDFt", "g7LVvkPWALzPxOQbF6OE", "QtY3JBOUKEB5xzrRfOKc", "dvbL7qkNGZY1IqPGZAjM", "WQP7cQUF5aAS6Axh5yaa", "22N9cF8z0o7y23njdyaY")
        const val RATE = 24000

        fun pcm(a: FloatArray): ByteArray {
            val b = ByteArray(a.size * 2)
            for (i in a.indices) { val v = (a[i] * 32767).toInt().coerceIn(-32768, 32767); b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() }
            return b
        }
    }
}
