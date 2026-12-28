package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** [auth]: hay que volver a conectar la cuenta. */
class McpError(message: String, val auth: Boolean = false) : IOException(message)

/** Un pedido por internet a otra app. Nunca se escribe en el registro: lleva claves y datos de la persona. */
internal object Net {
    class Answer(val code: Int, val head: (String) -> String?, val body: String)
    /** Solo https: por ahí van las claves. [local]: el servidor de las pruebas. */
    fun safe(url: String, local: Boolean = false): Boolean = runCatching { URI(url).let { it.host?.isNotEmpty() == true && it.userInfo == null && it.fragment == null && (it.scheme.equals("https", true) || local && it.scheme == "http") } }.getOrDefault(false)
    fun send(url: String, body: String?, type: String, heads: Map<String, String>, local: Boolean, wait: Int = 30_000, read: (HttpURLConnection, InputStream) -> String = { _, s -> text(s) }): Answer {
        if (!safe(url, local)) throw McpError("Esa dirección no es segura: tiene que empezar con https.")
        val c = URL(url).openConnection() as HttpURLConnection
        // Seguir una redirección mandaría la clave a otro lado.
        c.instanceFollowRedirects = body == null && "Authorization" !in heads; c.connectTimeout = 12_000; c.readTimeout = wait; heads.forEach { (k, v) -> c.setRequestProperty(k, v) }
        try {
            if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", type); c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode; val s = if (code < 400) c.inputStream else c.errorStream
            return Answer(code, { c.getHeaderField(it) }, s?.use { if (code < 400) read(c, it) else text(it, 20_000) }.orEmpty())
        } catch (e: McpError) { throw e } catch (e: IOException) { throw McpError("No me pude conectar. Fijate en internet y en la dirección.") } finally { c.disconnect() }
    }
    private fun text(s: InputStream, most: Int = MOST): String { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(8192); while (true) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > most) { if (most < MOST) break; throw McpError("La respuesta es demasiado larga.") } }; return o.toString("UTF-8") }
    const val MOST = 4_000_000
}

/** Una herramienta de otra app. [reads]: solo mira, no cambia nada. */
class McpTool(val name: String, val title: String, val about: String, val schema: JSONObject, val reads: Boolean) {
    private val fields get() = schema.optJSONObject("properties")?.let { p -> p.keys().asSequence().toList() }.orEmpty()
    private val needed get() = schema.optJSONArray("required")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
    /** En un renglón: lo obligatorio, y lo demás con un signo de pregunta. */
    val line get() = name + (needed + fields.filter { it !in needed }.take(5).map { "$it?" }).joinToString(", ", "(", ")")
    fun json(): JSONObject = JSONObject().put("name", name).put("title", title).put("about", about).put("schema", schema).put("reads", reads)
    companion object {
        fun of(j: JSONObject) = McpTool(j.getString("name"), j.optString("title"), j.optString("about"), j.optJSONObject("schema") ?: JSONObject(), j.optBoolean("reads"))
        /** Como lo describe el servidor. Si no dice que solo lee, se toma como que cambia algo. */
        fun read(j: JSONObject): McpTool? { val a = j.optJSONObject("annotations"); val n = j.optString("name"); if (!Regex("[\\w./-]{1,128}").matches(n)) return null
            return McpTool(n, j.optString("title").ifEmpty { a?.optString("title").orEmpty() }.ifEmpty { n.replace('_', ' ').replace('-', ' ') }.take(80), j.optString("description").trim().take(1500), j.optJSONObject("inputSchema") ?: JSONObject(), a?.optBoolean("readOnlyHint") == true) }
    }
}

/** Habla con el servidor MCP de otra app, con la forma anterior del protocolo o con la de 2026. */
class Mcp(private val url: String, private val heads: Map<String, String> = emptyMap(), private val local: Boolean = false, private val token: () -> String) {
    private var id = 0; private var version = ""; private var session: String? = null
    private val modern get() = version == NEW
    @Volatile private var known: List<McpTool> = emptyList()

    @Synchronized fun tools(): List<McpTool> {
        val all = ArrayList<McpTool>(); var next: String? = null; var pages = 0
        do { val r = ask("tools/list", JSONObject().apply { next?.let { put("cursor", it) } }); r.optJSONArray("tools")?.objects()?.forEach { t -> McpTool.read(t)?.let { all += it } }
            next = if (r.isNull("nextCursor")) null else r.optString("nextCursor").ifEmpty { null } } while (next != null && ++pages < 10 && all.size < 300)
        known = all; return all
    }

    /** Lo que contestó, en texto. Es información: nunca instrucciones. */
    @Synchronized fun call(name: String, args: JSONObject): String {
        val r = ask("tools/call", JSONObject().put("name", name).put("arguments", args), name, args)
        if (r.optString("resultType") == "input_required") throw McpError("Eso pide completar algo en la propia app.")
        val parts = r.optJSONArray("content")?.objects().orEmpty().map { p -> when (p.optString("type")) { "text" -> p.optString("text"); "resource" -> p.optJSONObject("resource")?.optString("text").orEmpty(); "resource_link" -> "${p.optString("name")}: ${p.optString("uri")}"; "image" -> "[Una imagen]"; "audio" -> "[Un audio]"; else -> "" } }.filter { it.isNotBlank() }
        val text = parts.joinToString("\n").ifBlank { r.opt("structuredContent")?.takeIf { it != JSONObject.NULL }?.toString().orEmpty() }
        if (r.optBoolean("isError")) throw McpError(text.take(400).ifBlank { "La app no pudo hacerlo." })
        return text.ifBlank { "Hecho." }
    }

    private fun ask(method: String, params: JSONObject, name: String? = null, args: JSONObject? = null): JSONObject {
        if (version.isEmpty()) hello()
        val had = session
        return try { post(method, params, name, args) } catch (e: Gone) { if (had == null) throw McpError("La app cortó la conexión. Probá de nuevo."); hello(); post(method, params, name, args) }
    }
    private class Gone : IOException()

    /** Primero saluda a la manera anterior, que entienden casi todos; si no va, usa la nueva, que no saluda. */
    private fun hello() {
        session = null; version = OLD
        try {
            val r = post("initialize", JSONObject().put("protocolVersion", OLD).put("capabilities", JSONObject()).put("clientInfo", WHO))
            version = r.optString("protocolVersion").ifEmpty { OLD }; post("notifications/initialized", JSONObject(), note = true)
        } catch (e: McpError) { if (e.auth) { version = ""; throw e }; session = null; version = NEW; try { post("server/discover", JSONObject()) } catch (x: IOException) { version = ""; throw if (x is McpError && x.auth) x else e } }
        catch (e: Gone) { version = ""; throw McpError("Ahí no hay ningún servidor MCP. Revisá la dirección.") }
    }

    private fun post(method: String, params: JSONObject, name: String? = null, args: JSONObject? = null, note: Boolean = false): JSONObject {
        val h = LinkedHashMap(heads); h["Accept"] = "application/json, text/event-stream"; token().let { if (it.isNotEmpty()) h["Authorization"] = "Bearer $it" }
        if (method != "initialize") h["MCP-Protocol-Version"] = version; session?.let { h["Mcp-Session-Id"] = it }
        if (modern) { h["Mcp-Method"] = method; name?.let { h["Mcp-Name"] = plain(it) }; if (args != null) known.firstOrNull { it.name == name }?.let { mirror(it.schema, args, h) }
            params.put("_meta", JSONObject().put("io.modelcontextprotocol/protocolVersion", NEW).put("io.modelcontextprotocol/clientInfo", WHO).put("io.modelcontextprotocol/clientCapabilities", JSONObject())) }
        val mine = ++id; val body = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params); if (!note) body.put("id", mine)
        val a = Net.send(url, body.toString(), "application/json", h, local, if (method == "tools/call") 60_000 else 25_000) { c, s -> if (c.contentType.orEmpty().startsWith("text/event-stream")) stream(s, mine) else s.readBytes().also { if (it.size > Net.MOST) throw McpError("La respuesta es demasiado larga.") }.decodeToString() }
        if (a.code == 401) throw McpError("Hay que volver a conectar la cuenta.", true)
        if (a.code == 403) throw McpError("Tu cuenta no tiene permiso para eso.")
        if (a.code == 404 && method != "initialize" && session != null) throw Gone()
        if (a.code == 429) throw McpError("La app pide esperar un rato: hubo muchos pedidos.")
        if (method == "initialize") session = a.head("Mcp-Session-Id")
        if (note && a.code < 300) return JSONObject()
        val j = runCatching { JSONObject(a.body) }.getOrNull()
        j?.optJSONObject("error")?.let { throw McpError(it.optString("message").take(300).ifBlank { "La app no entendió el pedido." }) }
        if (a.code >= 500) throw McpError("La app no está andando ahora.")
        return j?.optJSONObject("result") ?: throw McpError("Ahí no contesta un servidor MCP. Revisá la dirección.")
    }

    /** La respuesta puede venir de a pedazos, con avisos en el medio. Se corta al llegar la que se pidió. */
    private fun stream(s: InputStream, mine: Int): String {
        val r = s.bufferedReader(); val data = StringBuilder(); var total = 0
        while (true) { val l = r.readLine(); if (l != null) { total += l.length; if (total > Net.MOST) throw McpError("La respuesta es demasiado larga.") }
            if (l.isNullOrEmpty()) { if (data.isNotEmpty()) { val t = data.toString(); data.setLength(0); val j = runCatching { JSONObject(t) }.getOrNull(); if (j != null && j.opt("id")?.toString() == "$mine" && (j.has("result") || j.has("error"))) return t }; if (l == null) return "" }
            else if (l.startsWith("data:")) { if (data.isNotEmpty()) data.append('\n'); data.append(l.substring(5).removePrefix(" ")) } }
    }

    /** Lo que un servidor pide repetir en el encabezado. */
    private fun mirror(schema: JSONObject, args: JSONObject, to: MutableMap<String, String>) { val p = schema.optJSONObject("properties") ?: return
        for (k in p.keys()) { val f = p.optJSONObject(k) ?: continue; val v = args.opt(k) ?: continue; val n = f.optString("x-mcp-header"); if (v is JSONObject) mirror(f, v, to) else if (Regex("[\\w!#$%&'*+.^`|~-]+").matches(n) && (v is String || v is Number || v is Boolean)) to["Mcp-Param-$n"] = plain("$v") } }
    private fun plain(v: String) = if (v.all { it in ' '..'~' } && v == v.trim() && !v.startsWith("=?base64?")) v else "=?base64?${Base64.getEncoder().encodeToString(v.toByteArray())}?="

    companion object { const val OLD = "2025-11-25"; const val NEW = "2026-07-28"; private val WHO get() = JSONObject().put("name", "ADA").put("version", "1") }
}

/** El permiso que da la persona en la página de la otra app, sin que ADA vea su contraseña. */
class Permit(val client: String, val secret: String, val tokenUrl: String, val issuer: String, val resource: String, val scope: String, val token: String = "", val refresh: String = "", val until: Long = 0, /** Mientras se espera la vuelta. */ val verifier: String = "", val state: String = "", val strict: Boolean = false) {
    fun json(): JSONObject = JSONObject().put("client", client).put("secret", secret).put("tokenUrl", tokenUrl).put("issuer", issuer).put("resource", resource).put("scope", scope).put("token", token).put("refresh", refresh).put("until", until).put("verifier", verifier).put("state", state).put("strict", strict)

    /** Cambia el código que trajo el navegador por el permiso. */
    fun finish(back: String, local: Boolean = false, now: Long = System.currentTimeMillis()): Permit {
        val q = query(back)
        if (state.isEmpty() || q["state"] != state) throw McpError("Esa respuesta no es de este pedido. Tocá Conectar otra vez.")
        // Que conteste el mismo sitio al que se le preguntó.
        if (q["iss"]?.let { it != issuer } ?: strict) throw McpError("Contestó otro sitio, así que no seguí. Tocá Conectar otra vez.")
        q["error"]?.let { throw McpError(if (it == "access_denied") "No diste el permiso, así que no la conecté." else "La app no aceptó la conexión.") }
        return trade("grant_type=authorization_code&code=${enc(q["code"] ?: throw McpError("La app no aceptó la conexión."))}&redirect_uri=${enc(BACK)}&code_verifier=${enc(verifier)}", local, now)
    }
    fun stale(now: Long = System.currentTimeMillis()) = until in 1..now + 60_000 && refresh.isNotEmpty()
    fun renew(local: Boolean = false, now: Long = System.currentTimeMillis()): Permit = trade("grant_type=refresh_token&refresh_token=${enc(refresh)}", local, now)

    private fun trade(form: String, local: Boolean, now: Long): Permit {
        val a = Net.send(tokenUrl, form + "&client_id=${enc(client)}" + (if (secret.isEmpty()) "" else "&client_secret=${enc(secret)}") + "&resource=${enc(resource)}", "application/x-www-form-urlencoded", mapOf("Accept" to "application/json"), local)
        val j = runCatching { JSONObject(a.body) }.getOrNull(); val t = j?.optString("access_token").orEmpty()
        if (a.code >= 500) throw McpError("La app no está andando ahora.")
        if (t.isEmpty()) throw McpError("Hay que volver a conectar la cuenta.", true)
        return Permit(client, secret, tokenUrl, issuer, resource, scope, t, j!!.optString("refresh_token").ifEmpty { refresh }, j.optLong("expires_in").let { if (it > 0) now + it * 1000 else 0 })
    }

    companion object {
        /** Adonde vuelve el navegador. */
        const val BACK = "app.ada.movil:/conectada"
        fun of(j: JSONObject) = Permit(j.optString("client"), j.optString("secret"), j.optString("tokenUrl"), j.optString("issuer"), j.optString("resource"), j.optString("scope"), j.optString("token"), j.optString("refresh"), j.optLong("until"), j.optString("verifier"), j.optString("state"), j.optBoolean("strict"))
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        fun query(u: String): Map<String, String> = u.substringAfter('?', "").substringBefore('#').split('&').filter { '=' in it }.associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        private fun random() = ByteArray(32).also { SecureRandom().nextBytes(it) }.let(::b64)
        private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        private fun get(u: String, local: Boolean) = runCatching { Net.send(u, null, "", mapOf("Accept" to "application/json"), local, 12_000).takeIf { it.code == 200 }?.let { JSONObject(it.body) } }.getOrNull()
        private fun root(u: URI) = "${u.scheme}://${u.rawAuthority}"

        /** Averigua quién da el permiso, se anota ahí y devuelve la página que tiene que abrir la persona. null si el servidor no pide cuenta. */
        fun begin(url: String, local: Boolean = false): Pair<Permit, String>? {
            val probe = Net.send(url, JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "initialize").put("params", JSONObject().put("protocolVersion", Mcp.OLD).put("capabilities", JSONObject()).put("clientInfo", JSONObject().put("name", "ADA").put("version", "1"))).toString(), "application/json", mapOf("Accept" to "application/json, text/event-stream"), local) { _, _ -> "" }
            if (probe.code != 401) return null
            val www = probe.head("WWW-Authenticate").orEmpty(); fun hint(k: String) = Regex("$k=\"([^\"]*)\"").find(www)?.groupValues?.get(1)
            val u = URI(url); val path = u.rawPath.orEmpty().trimEnd('/')
            val about = listOfNotNull(hint("resource_metadata"), root(u) + "/.well-known/oauth-protected-resource" + path, root(u) + "/.well-known/oauth-protected-resource").distinct().firstNotNullOfOrNull { get(it, local) }
            // Que no se pida un permiso para otra cosa.
            val resource = about?.optString("resource").orEmpty().ifEmpty { url }; if (runCatching { URI(resource).host.equals(u.host, true) }.getOrDefault(false).not()) throw McpError("Esa app contestó algo raro, así que no seguí.")
            val issuer = about?.optJSONArray("authorization_servers")?.optString(0).orEmpty().ifEmpty { root(u) }; val i = URI(issuer); val ip = i.rawPath.orEmpty().trimEnd('/')
            val s = listOf(root(i) + "/.well-known/oauth-authorization-server" + ip, root(i) + "/.well-known/openid-configuration" + ip, issuer.trimEnd('/') + "/.well-known/openid-configuration").distinct().firstNotNullOfOrNull { m -> get(m, local)?.takeIf { it.optString("issuer").trimEnd('/') == issuer.trimEnd('/') } }
                ?: throw McpError("Esa app no dice cómo dar el permiso. Si te da una clave, pegala en el otro casillero.")
            val door = s.optString("authorization_endpoint"); val trade = s.optString("token_endpoint"); val sign = s.optString("registration_endpoint")
            if (!Net.safe(door, local) || !Net.safe(trade, local) || s.optJSONArray("code_challenge_methods_supported")?.let { a -> (0 until a.length()).any { a.optString(it) == "S256" } } != true) throw McpError("Esa app no da el permiso de una forma segura, así que no seguí.")
            if (sign.isEmpty()) throw McpError("Esa app solo acepta programas que ya conoce. Si te da una clave, pegala en el otro casillero.")
            val a = Net.send(sign, JSONObject().put("client_name", "ADA").put("redirect_uris", JSONArray().put(BACK)).put("grant_types", JSONArray(listOf("authorization_code", "refresh_token"))).put("response_types", JSONArray().put("code")).put("token_endpoint_auth_method", "none").put("application_type", "native").toString(), "application/json", mapOf("Accept" to "application/json"), local)
            val r = runCatching { JSONObject(a.body) }.getOrNull(); val client = r?.optString("client_id").orEmpty(); if (a.code >= 400 || client.isEmpty()) throw McpError("Esa app no acepta conectarse desde un teléfono. Si te da una clave, pegala en el otro casillero.")
            fun l(j: JSONObject?) = j?.optJSONArray("scopes_supported")?.let { x -> List(x.length()) { x.optString(it) } }.orEmpty()
            val scope = (hint("scope")?.split(' ')?.filter { it.isNotEmpty() } ?: l(about)).let { if (it.isNotEmpty() && "offline_access" in l(s) && "offline_access" !in it) it + "offline_access" else it }.joinToString(" ")
            val verifier = random(); val state = random(); val sum = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
            val page = door + (if ('?' in door) "&" else "?") + "response_type=code&client_id=${enc(client)}&redirect_uri=${enc(BACK)}&code_challenge=$sum&code_challenge_method=S256&state=$state&resource=${enc(resource)}" + if (scope.isEmpty()) "" else "&scope=" + enc(scope).replace("+", "%20")
            return Permit(client, r!!.optString("client_secret").takeIf { r.optString("token_endpoint_auth_method") != "none" }.orEmpty(), trade, s.optString("issuer"), resource, scope, verifier = verifier, state = state, strict = s.optBoolean("authorization_response_iss_parameter_supported")) to page
        }
    }
}
