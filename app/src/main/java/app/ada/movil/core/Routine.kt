package app.ada.movil.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Arranca una rutina de Claude Code. La clave es de esa rutina sola y no puede leer nada. */
object Routine {
    private val ADDRESS = Regex("https://api\\.anthropic\\.com/v1/claude_code/routines/trig_[\\w-]+/fire/?")
    fun valid(url: String) = ADDRESS.matches(url.trim())

    /** Devuelve el enlace a la sesión. [base] solo cambia en las pruebas. */
    fun fire(url: String, token: String, text: String, base: String? = null): String {
        if (!valid(url)) throw IllegalArgumentException("La dirección de la rutina de Claude Code no es válida. Revisala en Ajustes.")
        val c = URL(if (base == null) url.trim() else base + URL(url.trim()).path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 10_000; c.readTimeout = 40_000; c.doOutput = true; c.instanceFollowRedirects = false
            c.setRequestProperty("Authorization", "Bearer $token"); c.setRequestProperty("anthropic-version", "2026-10-21"); c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(JSONObject().put("text", text.take(60_000)).toString().toByteArray()) }
            when (val code = c.responseCode) {
                200 -> return JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).optString("claude_code_session_url").takeIf { it.startsWith("https://claude.ai/") } ?: "https://claude.ai/code"
                401, 403 -> throw IllegalArgumentException("Claude Code no aceptó la clave de la rutina. Revisala en Ajustes.")
                404 -> throw IllegalArgumentException("Esa rutina de Claude Code ya no existe.")
                429 -> throw IllegalArgumentException("Claude Code llegó a su límite por ahora. Probá más tarde.")
                else -> throw IllegalArgumentException("Claude Code no pudo arrancar ($code).")
            }
        } catch (e: java.io.IOException) {
            // No hay forma de evitar una sesión doble si se reintenta: se avisa y decide la persona.
            throw IllegalArgumentException("Se cortó la conexión con Claude Code y no sé si le llegó.")
        } finally { c.disconnect() }
    }
}
