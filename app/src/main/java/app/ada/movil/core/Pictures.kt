package app.ada.movil.core

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder

/** Busca imágenes para mostrar en la charla: con Tavily si hay clave y, si no, en Wikimedia Commons, que es libre. */
class Pictures(private val key: () -> String, private val tavily: String, private val commons: String = COMMONS, /** Solo en las pruebas: deja bajar de esta máquina. */ private val local: Boolean = false) {
    class Found(val url: String, val about: String, /** De dónde salió. */ val page: String)

    fun find(what: String): List<Found> {
        val q = what.trim().take(200).ifEmpty { throw IllegalArgumentException("Falta decir qué mostrar.") }
        val a = if (key().isNotEmpty()) runCatching { byTavily(q) }.getOrDefault(emptyList()) else emptyList()
        return a.ifEmpty { try { byCommons(q).ifEmpty { shorter(q)?.let(::byCommons) ?: emptyList() } } catch (e: IOException) { throw IllegalArgumentException("No pude buscar imágenes: falló la conexión.") } }
    }

    /** Con muchas palabras el buscador libre no encuentra nada: se prueba otra vez con las que dicen algo. */
    internal fun shorter(q: String): String? {
        val w = q.split(Regex("\\s+")).map { it.trim(',', '.', '?', '¿', '!', '¡', '"') }.filter { it.isNotEmpty() && it.lowercase() !in FILL }
        return w.take(3).joinToString(" ").takeIf { it.isNotEmpty() && it != q }
    }

    private fun byTavily(q: String): List<Found> {
        val c = open("$tavily/search")
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("content-type", "application/json"); c.setRequestProperty("authorization", "Bearer ${key()}")
            c.outputStream.use { it.write(JSONObject().put("query", q).put("search_depth", "basic").put("max_results", 5).put("include_images", true).put("include_image_descriptions", true).toString().toByteArray()) }
            if (c.responseCode != 200) return emptyList()
            val a = JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).optJSONArray("images") ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> when (val x = a.get(i)) { is JSONObject -> Found(x.optString("url"), x.optString("description").take(160), x.optString("url")); is String -> Found(x, "", x); else -> null } }.filter { fine(it.url) }.take(8)
        } finally { c.disconnect() }
    }

    private fun byCommons(q: String): List<Found> {
        val c = open("$commons?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=8&prop=imageinfo&iiprop=url%7Cmime%7Cextmetadata&iiextmetadatafilter=ObjectName&iiurlwidth=1000&gsrsearch=" + URLEncoder.encode("filetype:bitmap $q", "UTF-8"))
        try {
            if (c.responseCode != 200) throw IOException()
            val p = JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            return p.keys().asSequence().map { p.getJSONObject(it) }.sortedBy { it.optInt("index", 99) }.mapNotNull { x ->
                val i = x.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
                val u = i.optString("thumburl").ifEmpty { i.optString("url") }
                if (!i.optString("mime").startsWith("image/") || !fine(u)) null else Found(u, x.optString("title").substringAfter(':').substringBeforeLast('.'), i.optString("descriptionurl"))
            }.toList()
        } finally { c.disconnect() }
    }

    private fun fine(u: String) = u.startsWith("https://") || local && u.startsWith("http://127.0.0.1")

    /** Los bytes de una imagen, o null si no es una imagen o no se puede. */
    fun download(url: String): ByteArray? {
        var at = url
        repeat(4) {
            if (!fine(at) || !(local || public(URL(at).host))) return null
            val c = open(at)
            try {
                val code = c.responseCode
                if (code in 301..308) { at = URL(URL(at), c.getHeaderField("location") ?: return null).toString(); return@repeat }
                if (code != 200 || !(c.contentType ?: "").startsWith("image/") || "svg" in c.contentType) return null
                val out = java.io.ByteArrayOutputStream(); val b = ByteArray(16384)
                c.inputStream.use { s -> while (true) { val n = s.read(b); if (n < 0) break; out.write(b, 0, n); if (out.size() > MAX) return null } }
                return out.toByteArray()
            } catch (e: IOException) { return null } finally { c.disconnect() }
        }
        return null
    }

    private fun open(u: String) = (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 5000; readTimeout = 12000; instanceFollowRedirects = false; setRequestProperty("user-agent", "Mozilla/5.0 (Android) ADA/2.4") }

    companion object {
        private val FILL = setOf("foto", "fotos", "imagen", "imágenes", "imagenes", "de", "del", "la", "el", "las", "los", "un", "una", "unos", "unas", "en", "con", "y", "a", "al", "para", "por", "que", "se", "su", "alta", "calidad", "hd")
        const val COMMONS = "https://commons.wikimedia.org/w/api.php"
        const val MAX = 8_000_000
        /** Una dirección que devolvió un buscador no tiene por qué apuntar a la red de casa. */
        fun public(host: String) = runCatching { InetAddress.getAllByName(host).all { !(it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress || it.isSiteLocalAddress || it.isMulticastAddress || (it.address.size == 16 && it.address[0].toInt() and 0xfe == 0xfc)) } }.getOrDefault(false)
    }
}
