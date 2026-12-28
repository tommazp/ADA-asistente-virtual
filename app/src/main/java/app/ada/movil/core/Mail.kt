package app.ada.movil.core

import java.io.BufferedInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class MailError(message: String) : IOException(message)

/** Un correo de la bandeja. [id]: su número, que no cambia. */
class Letter(val id: Long, val from: String, val subject: String, val date: String, val seen: Boolean, val text: String = "", val answerTo: String = "", val mark: String = "", val files: List<String> = emptyList())

/** El correo de la persona, directo con su proveedor. Lee sin marcar nada como leído y no borra ni mueve. */
class Mail(val user: String, private val pass: String, private val open: (String, Int) -> Socket = ::secure) {
    private val home = home(user) ?: throw MailError("Ese correo todavía no lo sé conectar. Ando con Gmail y con Yahoo.")

    companion object {
        class Home(val name: String, val imap: String, val smtp: String, val gmail: Boolean, val page: String)
        fun home(user: String): Home? = when { !ADDRESS.matches(user) -> null
            Regex("(gmail|googlemail)\\.com").matches(user.substringAfter('@').lowercase()) -> Home("Gmail", "imap.gmail.com", "smtp.gmail.com", true, "https://myaccount.google.com/apppasswords")
            Regex("(yahoo\\.[a-z.]{2,6}|ymail\\.com|rocketmail\\.com)").matches(user.substringAfter('@').lowercase()) -> Home("Yahoo", "imap.mail.yahoo.com", "smtp.mail.yahoo.com", false, "https://login.yahoo.com/account/security")
            else -> null }
        val ADDRESS = Regex("[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}")
        /** Cifrado, y comprobando que sea de verdad ese servidor. */
        fun secure(host: String, port: Int): Socket { val s = SSLSocketFactory.getDefault().createSocket() as SSLSocket; try { s.connect(InetSocketAddress(host, port), 12_000); s.soTimeout = 25_000; s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }; s.startHandshake(); return s } catch (e: IOException) { runCatching { s.close() }; throw e } }
        /** Solo la dirección: «Ana <ana@x.com>» es ana@x.com. */
        fun address(s: String) = (Regex("<([^<>]+)>").find(s)?.groupValues?.get(1) ?: s).trim().takeIf { ADDRESS.matches(it) }
        private const val MOST = 400_000
    }

    fun test() = imap { }

    /** Los últimos, del más nuevo al más viejo. */
    fun list(query: String, unread: Boolean, count: Int): List<Letter> = imap { c ->
        val exists = c.box
        val set = if (query.isBlank() && !unread) { if (exists == 0) return@imap emptyList(); "${maxOf(1, exists - count + 1)}:$exists" } else {
            val r = if (home.gmail) c.ask("UID SEARCH CHARSET UTF-8 X-GM-RAW", (query.replace(Regex("[\\r\\n]+"), " ").trim() + (if (unread) " is:unread" else "") + if (query.isBlank()) " in:inbox -category:promotions -category:social" else "").trim())
            else if (query.isBlank()) c.ask("UID SEARCH UNSEEN") else c.ask("UID SEARCH CHARSET UTF-8 " + (if (unread) "UNSEEN " else "") + "TEXT", query.replace(Regex("[\\r\\n]+"), " ").trim())
            val ids = r.filter { it.text.startsWith("* SEARCH") }.flatMap { it.text.removePrefix("* SEARCH").trim().split(' ') }.mapNotNull { it.toLongOrNull() }.sorted().takeLast(count)
            if (ids.isEmpty()) return@imap emptyList(); ids.joinToString(",") }
        c.ask((if (set.contains(':')) "FETCH " else "UID FETCH ") + "$set (UID FLAGS BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE)])").mapNotNull { letter(it, false) }.sortedByDescending { it.id }
    }
    fun read(id: Long): Letter = imap { c -> c.ask("UID FETCH $id (UID FLAGS BODY.PEEK[]<0.$MOST>)").firstNotNullOfOrNull { letter(it, true) } ?: throw MailError("Ese correo ya no está.") }

    private fun letter(l: Line, whole: Boolean): Letter? {
        if (!Regex("\\* \\d+ FETCH .*", RegexOption.DOT_MATCHES_ALL).matches(l.text) || l.data == null) return null
        val id = Regex("UID (\\d+)").find(l.text)?.groupValues?.get(1)?.toLongOrNull() ?: return null; val p = Mime.parse(l.data.toString(Charsets.ISO_8859_1))
        return Letter(id, Mime.words(p.head("from")), Mime.words(p.head("subject")).ifBlank { "Sin asunto" }, p.head("date"), "\\Seen" in l.text, if (whole) p.said() else "", address(Mime.words(p.head("reply-to"))) ?: address(Mime.words(p.head("from"))).orEmpty(), p.head("message-id").takeIf { Regex("<[^<>\\s]+>").matches(it) }.orEmpty(), if (whole) p.files() else emptyList())
    }

    private class Line(val text: String, val data: ByteArray?)
    private inner class Imap(s: Socket) {
        private val i = BufferedInputStream(s.getInputStream()); private val o = s.getOutputStream(); private var n = 0; var box = 0
        fun hello() { if (!line().text.startsWith("* OK")) throw IOException() }
        /** Un renglón, con lo que traiga adentro aunque ocupe varios. */
        private fun line(): Line { val t = StringBuilder(); var data: ByteArray? = null
            while (true) { val r = raw(i); t.append(r); val size = Regex("\\{(\\d+)\\}$").find(r)?.groupValues?.get(1)?.toInt() ?: return Line(t.toString(), data)
                if (size > MOST * 2) throw IOException(); val b = ByteArray(size); var k = 0; while (k < size) { val x = i.read(b, k, size - k); if (x < 0) throw IOException(); k += x }; if (data == null || b.size > data.size) data = b } }
        /** [extra]: texto que va aparte, con su largo adelante, para que nunca se lea como una orden. */
        fun ask(what: String, extra: String? = null, bad: String = "El correo no aceptó el pedido."): List<Line> {
            val tag = "a${++n}"; val b = extra?.toByteArray(); o.write("$tag $what${if (b == null) "" else " {${b.size}}"}\r\n".toByteArray()); o.flush(); val out = ArrayList<Line>()
            if (b != null) { while (true) { val l = line(); if (l.text.startsWith("+")) break; if (l.text.startsWith("$tag ")) throw MailError(bad) }; o.write(b); o.write("\r\n".toByteArray()); o.flush() }
            while (true) { val l = line(); if (l.text.startsWith("$tag ")) { if (!l.text.startsWith("$tag OK", true)) throw MailError(bad); return out }; out += l }
        }
    }
    private fun raw(i: BufferedInputStream): String { val b = java.io.ByteArrayOutputStream(); while (true) { val c = i.read(); if (c < 0) throw IOException(); if (c == '\n'.code) break; if (c != '\r'.code) b.write(c); if (b.size() > 2_000_000) throw IOException() }; return b.toString("UTF-8") }

    private fun <T> imap(f: (Imap) -> T): T = link(home.imap, 993) { s -> val c = Imap(s); c.hello()
        fun q(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").filter { it >= ' ' } + "\""
        c.ask("LOGIN ${q(user)} ${q(pass)}", bad = WRONG)
        // EXAMINE abre la bandeja solo para mirar.
        c.box = c.ask("EXAMINE INBOX").firstNotNullOfOrNull { Regex("\\* (\\d+) EXISTS").matchEntire(it.text)?.groupValues?.get(1)?.toInt() } ?: 0
        f(c).also { runCatching { c.ask("LOGOUT") } } }
    private val WRONG get() = "${home.name} no aceptó la clave. Tiene que ser una contraseña de aplicación, no la de siempre."
    private fun <T> link(host: String, port: Int, f: (Socket) -> T): T = try { open(host, port).use(f) } catch (e: MailError) { throw e } catch (e: IOException) { throw MailError("No pude entrar al correo. Fijate en internet y probá de nuevo.") }

    /** Manda un correo de texto. Quien llama ya tiene el sí de la persona. */
    fun send(to: String, subject: String, text: String, answers: String = "") {
        if (!ADDRESS.matches(to)) throw MailError("La dirección $to no está bien escrita.")
        link(home.smtp, 465) { s ->
            val i = BufferedInputStream(s.getInputStream()); val o = s.getOutputStream()
            fun hear(want: Int, bad: String = "${home.name} no aceptó el correo.") { while (true) { val l = raw(i); if (l.length > 3 && l[3] == '-') continue; if (l.take(3) != "$want") throw MailError(bad); return } }
            fun say(l: String, want: Int, bad: String = "${home.name} no aceptó el correo.") { o.line(l); hear(want, bad) }
            hear(220); say("EHLO localhost", 250); say("AUTH PLAIN " + Base64.getEncoder().encodeToString("\u0000$user\u0000$pass".toByteArray()), 235, WRONG)
            say("MAIL FROM:<$user>", 250); say("RCPT TO:<$to>", 250, "${home.name} no aceptó la dirección $to."); say("DATA", 354)
            val m = StringBuilder("From: <$user>\r\nTo: <$to>\r\nSubject: ${Mime.word(subject)}\r\nDate: ${DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now())}\r\nMessage-ID: <${UUID.randomUUID()}@${user.substringAfter('@')}>\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n")
            if (Regex("<[^<>\\s]+>").matches(answers)) m.append("In-Reply-To: $answers\r\nReferences: $answers\r\n")
            // En base 64 ningún renglón puede empezar con un punto ni cortar el mensaje.
            o.write((m.toString() + "\r\n" + Base64.getMimeEncoder(76, "\r\n".toByteArray()).encodeToString(text.toByteArray()) + "\r\n").toByteArray()); say(".", 250); runCatching { o.line("QUIT") }
        }
    }
    private fun OutputStream.line(l: String) { write((l + "\r\n").toByteArray()); flush() }
}

/** Desarma un correo. Todo entra como bytes en ISO-8859-1 y cada parte se pasa a su alfabeto. */
class Mime private constructor(private val heads: Map<String, String>, private val body: String, private val parts: List<Mime>) {
    fun head(n: String) = heads[n].orEmpty()
    private val type get() = head("content-type").substringBefore(';').trim().lowercase().ifEmpty { "text/plain" }
    private val attached get() = head("content-disposition").trim().startsWith("attachment", true)
    private fun all(): List<Mime> = if (parts.isEmpty()) listOf(this) else parts.flatMap { it.all() }
    fun files() = all().mapNotNull { p -> (param(p.head("content-disposition"), "filename") ?: param(p.head("content-type"), "name"))?.let(::words)?.take(80) }.take(12)
    /** Lo que dice, en texto común: primero la versión simple, si no la página sin sus etiquetas. */
    fun said(): String { val l = all().filter { !it.attached }; val plain = l.filter { it.type == "text/plain" }.joinToString("\n") { it.text() }
        return tidy(plain.ifBlank { l.filter { it.type == "text/html" }.joinToString("\n") { strip(it.text()) } }) }
    private fun text(): String { val b = when (head("content-transfer-encoding").trim().lowercase()) { "base64" -> base(body); "quoted-printable" -> quoted(body.replace(Regex("=[ \\t]*\\r?\\n"), "")); else -> body.toByteArray(Charsets.ISO_8859_1) }; return b.toString(set(param(head("content-type"), "charset"))) }

    companion object {
        fun parse(raw: String, deep: Int = 0): Mime {
            val cut = Regex("\\r?\\n\\r?\\n").find(raw); val top = if (cut == null) raw else raw.substring(0, cut.range.first); val body = if (cut == null) "" else raw.substring(cut.range.last + 1)
            val heads = LinkedHashMap<String, String>(); top.replace(Regex("\\r?\\n[ \\t]+"), " ").lines().forEach { l -> val k = l.substringBefore(':', "").trim().lowercase(); if (k.isNotEmpty() && k !in heads) heads[k] = l.substringAfter(':').trim() }
            val type = heads["content-type"].orEmpty(); val edge = param(type, "boundary")
            val parts = if (!type.trim().startsWith("multipart/", true) || edge == null || deep > 8) emptyList() else ("\n" + body.replace("\r\n", "\n")).split("\n--$edge").drop(1).takeWhile { !it.startsWith("--") }.map { parse(it.substringAfter('\n'), deep + 1) }
            return Mime(heads, body, parts)
        }
        private fun param(h: String, n: String) = Regex("(?:^|;)\\s*$n\\s*=\\s*(?:\"([^\"]*)\"|([^;\\s]+))", RegexOption.IGNORE_CASE).find(h)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }?.ifEmpty { null }
        private fun set(n: String?) = runCatching { charset(n!!) }.getOrDefault(Charsets.UTF_8)
        private fun base(s: String) = runCatching { s.filter { it.isLetterOrDigit() || it == '+' || it == '/' }.let { it.dropLast(if (it.length % 4 == 1) 1 else 0) }.let { Base64.getDecoder().decode(it) } }.getOrDefault(ByteArray(0))
        private fun quoted(s: String): ByteArray { val o = java.io.ByteArrayOutputStream(); var i = 0; while (i < s.length) { val h = if (s[i] == '=' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null; if (h != null) { o.write(h); i += 3 } else o.write(s[i++].code) }; return o.toByteArray() }
        private val WORD = Regex("=\\?([^?*]+)(?:\\*[^?]*)?\\?([bBqQ])\\?([^?]*)\\?=")
        /** «=?UTF-8?Q?Informaci=C3=B3n?=» es «Información». */
        fun words(s: String): String { val raw = s.replace(Regex("(\\?=)\\s+(?==\\?)"), "$1")
            // Una letra puede quedar partida entre dos pedazos seguidos: se juntan antes de leerlos.
            val out = StringBuilder(); var last = 0; var set = ""; val b = java.io.ByteArrayOutputStream(); fun flush() { if (b.size() > 0) out.append(b.toByteArray().toString(set(set))); b.reset() }
            for (m in WORD.findAll(raw)) { if (m.range.first > last) { flush(); out.append(plain(raw.substring(last, m.range.first))) }; if (!m.groupValues[1].equals(set, true)) flush(); set = m.groupValues[1]; b.write(if (m.groupValues[2].equals("b", true)) base(m.groupValues[3]) else quoted(m.groupValues[3].replace('_', ' '))); last = m.range.last + 1 }
            flush(); out.append(plain(raw.substring(last))); return out.toString().replace(Regex("[\\u0000-\\u001f]+"), " ").trim() }
        /** Algunos mandan los acentos sin avisar. */
        private fun plain(s: String): String { if (s.all { it < '\u0080' } || s.any { it > '\u00ff' }) return s; val t = s.toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8); return if ('\uFFFD' in t) s else t }
        /** Para el asunto: de a pedazos cortos, sin partir letras. */
        fun word(s: String): String { val t = s.replace(Regex("\\s+"), " ").trim().take(200); if (t.all { it in ' '..'~' } && "=?" !in t) return t
            val l = ArrayList<StringBuilder>().apply { add(StringBuilder()) }; t.codePoints().forEach { p -> val c = String(Character.toChars(p)); if ((l.last().toString() + c).toByteArray().size > 42) l += StringBuilder(); l.last().append(c) }
            return l.joinToString("\r\n ") { "=?UTF-8?B?${Base64.getEncoder().encodeToString(it.toString().toByteArray())}?=" } }
        fun strip(h: String) = h.replace(Regex("(?is)<(script|style|head|title)\\b.*?</\\1\\s*>|<!--.*?-->"), " ").replace(Regex("\\s+"), " ").replace(Regex("(?i)<(br|/p|/div|/tr|/li|/h\\d)\\b[^>]*>"), "\n").replace(Regex("<[^>]*>"), " ")
            .replace(Regex("&#(x?)([0-9a-fA-F]{1,6});")) { m -> runCatching { String(Character.toChars(m.groupValues[2].toInt(if (m.groupValues[1].isEmpty()) 10 else 16))) }.getOrDefault(" ") }
            .replace(Regex("&([a-zA-Z]+);")) { m -> NAMES[m.groupValues[1]] ?: " " }
        private val NAMES = mapOf("lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "amp" to "&", "aacute" to "á", "eacute" to "é", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ntilde" to "ñ", "Aacute" to "Á", "Eacute" to "É", "Iacute" to "Í", "Oacute" to "Ó", "Uacute" to "Ú", "Ntilde" to "Ñ", "iquest" to "¿", "iexcl" to "¡", "uuml" to "ü", "euro" to "€")
        private fun tidy(s: String) = s.replace(Regex("[\\u200b-\\u200f\\u034f\\u00ad\\ufeff]"), "").replace('\u00a0', ' ').replace("\r", "").replace(Regex("[ \\t]+"), " ").replace(Regex(" ?\\n ?"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
        /** «Hoy, 14:30», «ayer» o «3/12», a la hora de la persona. */
        fun day(s: String, now: ZonedDateTime = ZonedDateTime.now()): String { val t = runCatching { ZonedDateTime.parse(s.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim(), DateTimeFormatter.ofPattern("[EEE, ]d MMM yyyy H:mm[:ss] [xx][zzz]", Locale.ENGLISH)) }.getOrNull()?.withZoneSameInstant(now.zone) ?: return ""
            val h = "%d:%02d".format(t.hour, t.minute); val d: LocalDate = t.toLocalDate(); return when (d) { now.toLocalDate() -> "hoy a las $h"; now.toLocalDate().minusDays(1) -> "ayer a las $h"; else -> "${d.dayOfMonth}/${d.monthValue}" + if (d.year == now.year) "" else "/${d.year}" } }
    }
}
