package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Algo para reproducir en YouTube o YouTube Music. */
class Found(val video: String, val list: String, val title: String) {
    fun url(music: Boolean) = "https://${if (music) "music" else "www"}.youtube.com/" + if (video.isEmpty()) "playlist?list=$list" else "watch?v=$video" + if (list.isEmpty()) "" else "&list=$list"
}

/**
 * Encuentra el enlace exacto de una canción, un disco o un video. YouTube Music no reproduce
 * lo que otra app le pide buscar: solo arranca si se le da el enlace.
 */
class Finder(private val youtube: () -> String, private val tavily: () -> String, private val cache: () -> List<String>, private val save: (List<String>) -> Unit, private val yt: String = YT, private val tv: String = "https://api.tavily.com") {
    fun available() = youtube().isNotEmpty() || tavily().isNotEmpty()

    /** null si no hay con qué buscar o no apareció. */
    fun find(what: String, kind: String): Found? {
        val key = "$kind ${Wake.words(what).joinToString(" ")}"
        cache().firstOrNull { it.substringBefore('\t') == key }?.split('\t')?.let { if (it.size == 4) return Found(it[1], it[2], it[3]) }
        val f = (if (youtube().isNotEmpty()) attempt { api(what, kind) } else null) ?: (if (tavily().isNotEmpty()) attempt { web(what, kind) } else null) ?: return null
        save((cache().filter { it.substringBefore('\t') != key } + listOf(key, f.video, f.list, f.title.replace(Regex("\\s+"), " ")).joinToString("\t")).takeLast(300))
        return f
    }

    /** Un enlace que ya se conoce, para no gastar una búsqueda. */
    fun know(what: String, kind: String, video: String, title: String) { if (!ID.matches(video)) return; val key = "$kind ${Wake.words(what).joinToString(" ")}"
        save((cache().filter { it.substringBefore('\t') != key } + listOf(key, video, "", title.replace(Regex("\\s+"), " ")).joinToString("\t")).takeLast(300)) }

    private fun attempt(f: () -> Found?) = try { f() } catch (e: IOException) { null } catch (e: org.json.JSONException) { null }

    private fun api(what: String, kind: String): Found? {
        val lists = kind == "album" || kind == "lista"
        val q = when (kind) { "album" -> "$what album"; else -> what }
        val r = get("$yt/search?part=snippet&maxResults=8&q=${enc(q)}" + when { lists -> "&type=playlist"; kind == "video" -> "&type=video"; else -> "&type=video&videoCategoryId=10" })
        val items = r.optJSONArray("items")?.objects().orEmpty().map { i -> val s = i.getJSONObject("snippet"); val id = i.getJSONObject("id"); Hit(id.optString("videoId"), id.optString("playlistId"), plain(s.optString("title")), plain(s.optString("channelTitle"))) }
        val hit = best(what, kind, items) ?: return if (lists) api(what, "cualquiera") else null
        if (!lists) return Found(hit.video, "", hit.title)
        // Con el primer tema, el disco arranca solo; con la lista a secas, solo se abre.
        val first = attempt { get("$yt/playlistItems?part=snippet&maxResults=1&playlistId=${enc(hit.list)}").optJSONArray("items")?.optJSONObject(0)?.optJSONObject("snippet")?.optJSONObject("resourceId")?.optString("videoId")?.let { Found(it, hit.list, hit.title) } }
        return first?.takeIf { ID.matches(it.video) } ?: Found("", hit.list, hit.title)
    }

    private fun web(what: String, kind: String): Found? {
        val body = JSONObject().put("query", "$what ${when (kind) { "album" -> "full album youtube playlist"; "lista" -> "youtube playlist"; "video" -> "youtube video"; else -> "official audio youtube" }}").put("search_depth", "basic").put("max_results", 8).put("include_domains", JSONArray(listOf("youtube.com", "music.youtube.com")))
        val c = URL("$tv/search").openConnection() as HttpURLConnection
        val r = read(c) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("content-type", "application/json"); c.setRequestProperty("authorization", "Bearer ${tavily()}"); c.outputStream.use { it.write(body.toString().toByteArray()) } }
        val hits = r.optJSONArray("results")?.objects().orEmpty().map { val u = it.optString("url"); Hit(V.find(u)?.groupValues?.get(1).orEmpty(), L.find(u)?.groupValues?.get(1).orEmpty(), it.optString("title").removeSuffix(" - YouTube").removeSuffix(" - YouTube Music"), "") }.filter { it.video.isNotEmpty() || it.list.isNotEmpty() }
        val lists = kind == "album" || kind == "lista"
        val h = best(what, kind, if (lists) hits.filter { it.list.isNotEmpty() }.ifEmpty { hits } else hits.filter { it.video.isNotEmpty() }) ?: return null
        return Found(h.video, if (lists) h.list else "", h.title)
    }

    internal class Hit(val video: String, val list: String, val title: String, val channel: String)

    fun test(): String = try { get("$yt/videos?part=id&id=jNQXAC9IVRw"); OK } catch (e: IOException) { e.message ?: "No contestó." }

    private fun get(url: String): JSONObject { val c = URL(url).openConnection() as HttpURLConnection; return read(c) { c.setRequestProperty("X-Goog-Api-Key", youtube()) } }

    private fun read(c: HttpURLConnection, ask: () -> Unit): JSONObject {
        try {
            c.connectTimeout = 3000; c.readTimeout = 5000; c.instanceFollowRedirects = false; ask()
            when (val code = c.responseCode) {
                200 -> return JSONObject(c.inputStream.use { it.readBytes().decodeToString() })
                400, 401 -> throw IOException("La clave no es válida.")
                403, 429 -> throw IOException("La clave no tiene permiso para YouTube, o se terminaron las búsquedas de hoy.")
                else -> throw IOException("No contestó bien ($code).")
            }
        } finally { c.disconnect() }
    }

    companion object {
        const val YT = "https://youtube.googleapis.com/youtube/v3"; const val OK = "Anda"
        private val ID = Regex("[\\w-]{11}"); private val V = Regex("[?&]v=([\\w-]{11})(?![\\w-])"); private val L = Regex("[?&]list=([\\w-]{10,64})")
        /** Versiones que nadie quiere si no las pidió. */
        private val ODD = setOf("cover", "karaoke", "instrumental", "reaccion", "reaction", "remix", "tutorial", "live", "vivo", "letra", "lyrics", "slowed", "nightcore", "8d", "hour", "hora")
        private val SMALL = setOf("de", "del", "la", "el", "los", "las", "y", "un", "una", "en", "a", "the", "of")
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun plain(s: String) = s.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")

        internal fun best(what: String, kind: String, all: List<Hit>): Hit? {
            val w = Wake.words(what); val key = w.filter { it !in SMALL }.ifEmpty { w }
            return all.filter { ID.matches(it.video) || it.list.isNotEmpty() }.mapIndexed { i, h ->
                val t = (Wake.words(h.title) + Wake.words(h.channel)).toSet()
                var s = 6.0 * key.count { it in t } / key.size - 0.5 * i
                if (kind != "video") { if (h.channel.endsWith(" - Topic")) s += 1.5; s -= 2.0 * t.count { it in ODD && it !in w } }
                if (kind == "album" && h.list.startsWith("OLAK5uy")) s += 3
                h to s
            }.maxByOrNull { it.second }?.first
        }
    }
}
