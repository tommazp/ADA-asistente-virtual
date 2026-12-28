package app.ada.movil.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.concurrent.thread

/** Otras apps por MCP, y el correo. Todo contra servidores de mentira. */
class ConexTest {
    private val seen = java.util.Collections.synchronizedList(ArrayList<String>())
    private fun server(f: (HttpExchange, String) -> Unit): Pair<HttpServer, String> { val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); s.executor = java.util.concurrent.Executors.newCachedThreadPool()
        s.createContext("/") { x -> try { f(x, x.requestBody.readBytes().decodeToString()) } catch (e: Throwable) { seen += "ERROR $e" } finally { x.close() } }; s.start(); return s to "http://127.0.0.1:${s.address.port}" }
    private fun HttpExchange.say(code: Int, t: String, type: String = "application/json") { responseHeaders.add("Content-Type", type); val b = t.toByteArray(); sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong()); if (b.isNotEmpty()) responseBody.write(b) }
    private fun ok(id: Any, r: JSONObject) = JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", r).toString()
    private val list get() = JSONArray().put(JSONObject().put("name", "search_pages").put("description", "Busca").put("annotations", JSONObject().put("readOnlyHint", true)).put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject().put("query", JSONObject().put("type", "string")).put("limit", JSONObject().put("type", "integer"))).put("required", JSONArray().put("query"))))
        .put(JSONObject().put("name", "create_page").put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject().put("title", JSONObject().put("type", "string").put("x-mcp-header", "Title"))))).put(JSONObject().put("name", "malo\nnombre"))
    private fun fails(f: () -> Unit) = try { f(); fail("tenía que fallar"); throw Error() } catch (e: java.io.IOException) { e }

    @Test fun formaAnterior() {
        var session = 0
        val (s, u) = server { x, b -> val j = JSONObject(b); val m = j.getString("method"); seen += "$m ${x.requestHeaders.getFirst("Mcp-Session-Id")} ${x.requestHeaders.getFirst("Authorization")} ${x.requestHeaders.getFirst("MCP-Protocol-Version")}"
            if (m == "initialize") { x.responseHeaders.add("Mcp-Session-Id", "s${++session}"); x.say(200, "event: message\ndata: " + ok(j.get("id"), JSONObject().put("protocolVersion", "2025-06-18")) + "\n\n", "text/event-stream") }
            else if (m == "notifications/initialized") x.say(202, "")
            else if (x.requestHeaders.getFirst("Mcp-Session-Id") == "s1" && m == "tools/call") x.say(404, "")
            else if (m == "tools/list") x.say(200, ok(j.get("id"), if (j.getJSONObject("params").has("cursor")) JSONObject().put("tools", JSONArray()) else JSONObject().put("tools", list).put("nextCursor", "2")))
            // Avisos en el medio y la respuesta partida en dos renglones.
            else x.say(200, ": hola\n\ndata: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\"}\n\ndata: {\"jsonrpc\":\"2.0\",\ndata: \"id\":${j.get("id")},\"result\":{\"content\":[{\"type\":\"text\",\"text\":\"Ñandú\"}]}}\n\n", "text/event-stream") }
        try { val m = Mcp("$u/mcp", local = true) { "clave" }; val t = m.tools()
            assertEquals(listOf("search_pages", "create_page"), t.map { it.name }); assertTrue(t[0].reads); assertFalse("si no lo dice, cambia algo", t[1].reads); assertEquals("search_pages(query, limit?)", t[0].line)
            assertEquals("Ñandú", m.call("search_pages", JSONObject().put("query", "x")))
            assertEquals("se cayó la sesión y volvió a entrar", 2, session); assertTrue(seen.toString(), seen.contains("tools/call s2 Bearer clave 2025-06-18"))
            val back = McpTool.of(JSONObject(t[0].json().toString())); assertEquals(t[0].line, back.line); assertTrue(back.reads)
        } finally { s.stop(0) } }

    @Test fun formaNueva() {
        val (s, u) = server { x, b -> val j = JSONObject(b); val m = j.getString("method"); val h = x.requestHeaders
            if (m == "initialize") { x.say(400, """{"jsonrpc":"2.0","id":1,"error":{"code":-32022,"message":"no"}}"""); return@server }
            assertEquals(Mcp.NEW, h.getFirst("MCP-Protocol-Version")); assertEquals(m, h.getFirst("Mcp-Method")); assertEquals(Mcp.NEW, j.getJSONObject("params").getJSONObject("_meta").getString("io.modelcontextprotocol/protocolVersion")); assertNull(h.getFirst("Mcp-Session-Id"))
            seen += "$m ${h.getFirst("Mcp-Name")} ${h.getFirst("Mcp-Param-Title")}"
            x.say(200, ok(j.get("id"), when (m) { "tools/list" -> JSONObject().put("tools", list); "tools/call" -> JSONObject().put("isError", j.getJSONObject("params").getJSONObject("arguments").optString("title") == "no").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "Creada"))); else -> JSONObject() })) }
        try { val m = Mcp(u, local = true) { "" }; m.tools(); assertEquals("Creada", m.call("create_page", JSONObject().put("title", "Año")))
            assertTrue(seen.toString(), seen.contains("tools/call create_page =?base64?QcOxbw==?=")); assertEquals("Creada", fails { m.call("create_page", JSONObject().put("title", "no")) }.message); assertFalse(seen.toString(), seen.any { it.startsWith("ERROR") })
        } finally { s.stop(0) } }

    @Test fun permiso() {
        lateinit var base: String; var form = ""; var given = true
        val (s, u) = server { x, b -> val p = x.requestURI.path; when {
            p == "/mcp" -> { x.responseHeaders.add("WWW-Authenticate", "Bearer resource_metadata=\"$base/datos\", scope=\"leer escribir\""); x.say(401, "") }
            p == "/datos" -> x.say(200, JSONObject().put("resource", "$base/mcp").put("authorization_servers", JSONArray().put(base)).toString())
            p == "/.well-known/oauth-authorization-server" -> x.say(200, JSONObject().put("issuer", base).put("authorization_endpoint", "$base/dar").put("token_endpoint", "$base/llave").put("registration_endpoint", "$base/anotar").put("code_challenge_methods_supported", JSONArray().put("S256")).put("authorization_response_iss_parameter_supported", true).put("scopes_supported", JSONArray().put("offline_access")).toString())
            p == "/anotar" -> { assertEquals(Permit.BACK, JSONObject(b).getJSONArray("redirect_uris").getString(0)); x.say(201, """{"client_id":"yo","client_secret":"x","token_endpoint_auth_method":"none"}""") }
            p == "/llave" -> { form = b; if (given) x.say(200, """{"access_token":"a1","refresh_token":"r1","expires_in":3600}""") else x.say(400, """{"error":"invalid_grant"}""") }
            else -> x.say(404, "") } }; base = u
        try {
            val (w, page) = Permit.begin("$u/mcp", true)!!; val q = Permit.query(page)
            assertEquals("yo", q["client_id"]); assertEquals("S256", q["code_challenge_method"]); assertEquals("leer escribir offline_access", q["scope"]); assertEquals("$u/mcp", q["resource"]); assertEquals("", w.secret); assertFalse(page.contains(w.verifier))
            val kept = Permit.of(JSONObject(w.json().toString())); val iss = java.net.URLEncoder.encode(u, "UTF-8")
            assertTrue(fails { kept.finish("${Permit.BACK}?code=c&state=otro&iss=$iss", true) }.message!!.contains("no es de este pedido")); assertTrue(fails { kept.finish("${Permit.BACK}?code=c&state=${w.state}", true) }.message!!.contains("otro sitio")); assertTrue(fails { kept.finish("${Permit.BACK}?code=c&state=${w.state}&iss=https%3A%2F%2Fmalo.com", true) }.message!!.contains("otro sitio"))
            assertTrue(fails { kept.finish("${Permit.BACK}?error=access_denied&state=${w.state}&iss=$iss", true) }.message!!.contains("No diste")); assertEquals("", form)
            val p = kept.finish("${Permit.BACK}?code=c%2F1&state=${w.state}&iss=$iss", true, 1000); assertEquals("a1", p.token); assertEquals(3_601_000, p.until); assertEquals("", p.verifier); assertTrue(form, "code=c%2F1" in form && "code_verifier=${w.verifier}" in form)
            assertFalse(p.stale(5000)); assertTrue(p.stale(3_590_000)); assertEquals("r1", p.renew(true).refresh); assertTrue("grant_type=refresh_token" in form)
            given = false; assertTrue((fails { p.renew(true) } as McpError).auth)
        } finally { s.stop(0) } }

    @Test fun soloSeguro() {
        assertTrue(Net.safe("https://mcp.notion.com/mcp")); listOf("http://mcp.notion.com", "https://a@b.com", "file:///x", "hola", "https://").forEach { assertFalse(it, Net.safe(it)) }
        fails { Mcp("http://127.0.0.1:1/mcp") { "" }.tools() }
        val (s, u) = server { x, _ -> x.responseHeaders.add("Location", "http://127.0.0.1:1/robo"); x.say(302, "") }; try { fails { Mcp(u, local = true) { "clave" }.tools() } } finally { s.stop(0) }
        assertEquals("github", Keys.find("mi clave es github_pat_" + "A1b2".repeat(12))?.service); assertEquals("github", Keys.kind("ghp_" + "a1B2".repeat(9)))
    }

    // ---- Correo ----

    private val sent = StringBuilder()
    private val mime = "From: =?UTF-8?Q?Mar=C3=ADa_P=C3=A9rez?= <maria@ejemplo.com>\r\nSubject: =?UTF-8?B?UmV1bmnDsw==?=\r\n =?UTF-8?B?biBkZWwgbHVuZXM=?=\r\nDate: Mon, 21 Dec 2026 14:30:00 -0300\r\nMessage-ID: <m1@ejemplo.com>\r\nContent-Type: multipart/mixed; boundary=\"XX\"\r\n\r\nnada\r\n--XX\r\nContent-Type: multipart/alternative; boundary=YY\r\n\r\n--YY\r\nContent-Type: text/plain; charset=ISO-8859-1\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\nNos vemos ma=F1ana a las=\r\n 10.\r\n--YY\r\nContent-Type: text/html\r\n\r\n<p>Otro</p>\r\n--YY--\r\n--XX\r\nContent-Type: application/pdf; name=\"plan.pdf\"\r\nContent-Disposition: attachment; filename=\"plan.pdf\"\r\nContent-Transfer-Encoding: base64\r\n\r\nAAAA\r\n--XX--\r\n"
    /** Contesta como un servidor de correo y anota lo que le piden. */
    private fun post(smtp: Boolean): Int { val s = ServerSocket(0); thread(isDaemon = true) { while (true) { val c = runCatching { s.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { talk(c, smtp) } } } }; return s.localPort }
    private fun talk(c: Socket, smtp: Boolean) { val i = c.getInputStream().buffered(); val o = c.getOutputStream(); fun out(t: String) { o.write(t.toByteArray(Charsets.ISO_8859_1)); o.flush() }
        fun line(): String { val b = java.io.ByteArrayOutputStream(); while (true) { val x = i.read(); if (x < 0) throw java.io.IOException(); if (x == 10) break; if (x != 13) b.write(x) }; return b.toString("UTF-8") }
        if (smtp) { out("220 hola\r\n"); while (true) { val l = line(); sent.append(l).append('\n'); when { l.startsWith("EHLO") -> out("250-hola\r\n250 AUTH PLAIN\r\n"); l.startsWith("AUTH") -> out(if (l.endsWith("bWFs")) "535 no\r\n" else "235 ok\r\n"); l == "DATA" -> { out("354 dale\r\n"); while (true) { val d = line(); sent.append(d).append('\n'); if (d == ".") break }; out("250 ok\r\n") }; l == "QUIT" -> return; else -> out("250 ok\r\n") } } }
        out("* OK hola\r\n"); while (true) { val l = line(); val t = l.substringBefore(' '); val q = l.substringAfter(' '); seen += q; when {
            q.startsWith("LOGIN") -> out(if ("mal" in q) "$t NO [AUTH] no\r\n" else "$t OK\r\n"); q.startsWith("EXAMINE") -> out("* 12 EXISTS\r\n* FLAGS (\\Seen)\r\n$t OK [READ-ONLY]\r\n")
            q.startsWith("UID SEARCH") -> { Regex("\\{(\\d+)\\}$").find(q)?.let { m -> out("+ dale\r\n"); val b = ByteArray(m.groupValues[1].toInt()); var k = 0; while (k < b.size) k += i.read(b, k, b.size - k); line(); seen += "literal ${b.decodeToString()}" }; out("* SEARCH 7 9 8\r\n$t OK\r\n") }
            "HEADER.FIELDS" in q -> { listOf(7, 9).forEach { n -> val h = "From: Banco <b@banco.com>\r\nSubject: Aviso $n\r\nDate: Mon, 21 Dec 2026 14:30:00 -0300\r\n\r\n"; out("* $n FETCH (UID $n FLAGS (${if (n == 7) "\\Seen" else ""}) BODY[HEADER.FIELDS (FROM SUBJECT DATE)] {${h.length}}\r\n$h)\r\n") }; out("$t OK\r\n") }
            q.startsWith("UID FETCH") -> { if (" 99 " !in " $q ") out("* 3 FETCH (UID 9 FLAGS () BODY[]<0> {${mime.length}}\r\n$mime)\r\n"); out("$t OK\r\n") }
            q == "LOGOUT" -> { out("* BYE\r\n$t OK\r\n"); return }; else -> out("$t BAD\r\n") } } }

    @Test fun correo() {
        val a = post(false); val b = post(true); val m = Mail("yo@gmail.com", "cla\"ve") { h, p -> assertTrue(h.endsWith(".gmail.com")); Socket("127.0.0.1", if (p == 993) a else b) }
        m.test(); assertTrue(seen.toString(), "LOGIN \"yo@gmail.com\" \"cla\\\"ve\"" in seen && "EXAMINE INBOX" in seen)
        val l = m.list("", false, 5); assertEquals(listOf(9L, 7L), l.map { it.id }); assertFalse(l[0].seen); assertTrue(l[1].seen); assertTrue(seen.any { it.startsWith("FETCH 8:12 ") })
        m.list("de María\r\na9 DELETE", true, 5); assertTrue(seen.toString(), "literal de María a9 DELETE is:unread" in seen); assertTrue(seen.any { it.startsWith("UID FETCH 7,8,9 ") }); assertTrue("nunca marca como leído", seen.none { "BODY[" in it })
        val r = m.read(9); assertEquals("María Pérez <maria@ejemplo.com>", r.from); assertEquals("Reunión del lunes", r.subject); assertEquals("Nos vemos mañana a las 10.", r.text); assertEquals(listOf("plan.pdf"), r.files); assertEquals("maria@ejemplo.com", r.answerTo); assertEquals("<m1@ejemplo.com>", r.mark)
        assertTrue(fails { m.read(99) }.message!!.contains("ya no está"))
        m.send("ana@ejemplo.com", "Reunión\r\nBcc: x@x.com", "Hola Ana.\n.\nChau, mañana sí.", "<m1@ejemplo.com>"); val t = sent.toString()
        assertTrue(t, "RCPT TO:<ana@ejemplo.com>" in t && "In-Reply-To: <m1@ejemplo.com>" in t && "\nBcc" !in t); assertEquals("un solo destinatario", 1, Regex("RCPT").findAll(t).count())
        val body = t.substringAfter("base64\n").substringAfter("\n\n").substringBefore("\n.\n"); assertEquals("Hola Ana.\n.\nChau, mañana sí.", String(java.util.Base64.getMimeDecoder().decode(body)))
        assertEquals("Reunión Bcc: x@x.com", Mime.words(Regex("Subject: (.*(?:\n .*)*)").find(t)!!.groupValues[1]))
        fails { m.send("ana@ejemplo.com>\r\nRCPT TO:<x@x.com", "a", "b") }; assertEquals(1, Regex("RCPT").findAll(sent).count())
        val w = Mail("yo@gmail.com", "mal") { _, p -> Socket("127.0.0.1", if (p == 993) a else b) }; assertTrue(fails { w.test() }.message!!.contains("contraseña de aplicación"))
        fails { Mail("yo@empresa.com", "x") }
    }

    @Test fun textos() {
        assertEquals("Hola & chau\nSí", Mime.strip("<html><head><style>p{}</style></head><p>Hola &amp; chau</p>S&iacute;</html>").trim().replace(Regex(" *\\n *"), "\n"))
        assertEquals("Año nuevo", Mime.words("Año nuevo".toByteArray().toString(Charsets.ISO_8859_1))); val long = "Una reunión larguísima sobre el año que viene, con ñandúes y 🙂 emojis"; assertEquals(long, Mime.words(Mime.word(long))); assertTrue(Mime.word(long).split("\r\n ").all { it.length <= 75 })
        val now = ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, ZoneId.of("America/Argentina/Buenos_Aires")); assertEquals("ayer a las 14:30", Mime.day("Mon, 21 Dec 2026 17:30:00 +0000 (UTC)", now)); assertEquals("hoy a las 8:05", Mime.day("22 Dec 2026 11:05:00 GMT", now)); assertEquals("", Mime.day("cualquier cosa", now))
        assertEquals("ana@x.com", Mail.address("Ana <ana@x.com>")); assertNull(Mail.address("Ana"))
    }
}
