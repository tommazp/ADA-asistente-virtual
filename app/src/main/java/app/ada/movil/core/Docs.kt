package app.ada.movil.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

/** Saca el texto de un archivo. Todo pasa en el teléfono. */
object Docs {
    /** [about]: qué es, en pocas palabras. [text] vacío: no tiene texto que se pueda leer. */
    class Read(val about: String, val text: String)
    private const val MAX = 400_000

    fun read(name: String, type: String, bytes: ByteArray): Read {
        val e = Make.ext(name); val size = size(bytes.size.toLong())
        fun head(s: String) = bytes.size >= s.length && s.indices.all { bytes[it].toInt() and 255 == s[it].code }
        return try { when {
            head("%PDF") -> { val p = Pdf(bytes).pages(); Read("PDF de ${p.size} página${if (p.size == 1) "" else "s"}, $size", tidy(p.withIndex().joinToString("\n\n") { (i, t) -> if (p.size > 1) "[Página ${i + 1}]\n$t" else t }).let { if (p.all { t -> t.isBlank() }) "" else it }) }
            head("PK\u0003\u0004") -> zip(e, bytes, size)
            head("{\\rtf") -> Read("documento RTF, $size", tidy(rtf(String(bytes, Charsets.ISO_8859_1))))
            else -> { val t = text(bytes)
                if (t == null) Read(kind(e, type) + ", $size", "") else if (e in listOf("html", "htm", "xhtml")) Read("página web, $size", tidy(html(t))) else Read((if (e in CODE) "código" else if (e in listOf("csv", "tsv")) "tabla" else "texto") + ", $size", t.take(MAX)) }
        } } catch (x: Exception) { Read(kind(e, type) + ", $size, no se pudo abrir", "") } catch (x: OutOfMemoryError) { Read(kind(e, type) + ", $size, demasiado grande para leerlo", "") } catch (x: StackOverflowError) { Read(kind(e, type) + ", $size, no se pudo abrir", "") }
    }

    fun size(n: Long) = if (n < 1024) "$n bytes" else if (n < 1_048_576) "${n / 1024} KB" else "${n / 1_048_576} MB"
    private val CODE = setOf("kt", "java", "py", "js", "ts", "tsx", "jsx", "go", "rs", "c", "h", "cpp", "cs", "php", "rb", "swift", "sh", "bat", "ps1", "sql", "css", "scss", "xml", "json", "yaml", "yml", "toml", "gradle", "lua", "r", "dart", "vue", "ino")
    private fun kind(e: String, type: String) = when { type.startsWith("audio/") || e in listOf("mp3", "ogg", "opus", "wav", "m4a") -> "audio"; type.startsWith("video/") || e in listOf("mp4", "mkv", "mov") -> "video"; type.startsWith("image/") -> "imagen"; e == "apk" -> "aplicación de Android"; e in listOf("doc", "xls", "ppt") -> "documento de Office viejo (conviene guardarlo como ${e}x)"; e.isEmpty() -> "archivo"; else -> "archivo .$e" }

    /** null si no es texto. */
    fun text(b: ByteArray): String? {
        if (b.isEmpty()) return ""
        fun at(i: Int) = b.getOrElse(i) { 0 }.toInt() and 255
        if (at(0) == 0xFF && at(1) == 0xFE) return String(b, 2, b.size - 2, Charsets.UTF_16LE); if (at(0) == 0xFE && at(1) == 0xFF) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val n = minOf(b.size, 8192); val odd = (0 until n).count { val c = at(it); c < 9 || c in 14..26 || c in 28..31 }
        if (odd > n / 200) return null
        return try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString().removePrefix("\uFEFF") } catch (e: java.nio.charset.CharacterCodingException) { String(b, java.nio.charset.Charset.forName("windows-1252")) }
    }

    private fun tidy(t: String) = t.replace('\u00A0', ' ').replace(Regex("[ \\t]+\\n"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim().take(MAX)
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "aacute" to "á", "eacute" to "é", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ntilde" to "ñ", "iquest" to "¿", "iexcl" to "¡")
    private fun entities(t: String) = Regex("&(#x?[0-9a-fA-F]+|\\w+);").replace(t) { m -> val k = m.groupValues[1]; if (k[0] == '#') runCatching { String(Character.toChars(if (k[1] in "xX") k.drop(2).toInt(16) else k.drop(1).toInt())) }.getOrDefault("") else NAMED[k] ?: m.value }
    private fun html(t: String) = entities(t.replace(Regex("(?is)<(script|style|head)\\b.*?</\\1>"), " ").replace(Regex("\\s+"), " ").replace(Regex("(?i)<(br|/p|/div|/li|/tr|/h[1-6])\\b[^>]*>"), "\n").replace(Regex("(?i)</t[dh]>"), "\t").replace(Regex("<[^>]+>"), ""))
    private fun xml(t: String) = entities(t.replace(Regex("<[^>]+>"), ""))
    private fun rtf(t: String): String {
        val o = StringBuilder(); var i = 0; var skip = -1; var depth = 0
        while (i < t.length) { val c = t[i]
            when {
                c == '{' -> { depth++; if (skip < 0 && Regex("\\{\\\\(\\*|fonttbl|colortbl|stylesheet|info|pict)").matchesAt(t, i)) skip = depth; i++ }
                c == '}' -> { if (depth == skip) skip = -1; depth--; i++ }
                c == '\\' -> { val m = Regex("\\\\(?:'([0-9a-fA-F]{2})|u(-?\\d+) ?(?:\\\\'[0-9a-fA-F]{2}|\\?)?|([a-z]+)(-?\\d+)? ?|(.))").matchAt(t, i); if (m == null) { i++; continue }
                    if (skip < 0) { val (hex, uni, word, _, sym) = m.destructured
                        if (hex.isNotEmpty()) o.append(String(byteArrayOf(hex.toInt(16).toByte()), java.nio.charset.Charset.forName("windows-1252"))) else if (uni.isNotEmpty()) o.append((uni.toInt() and 0xFFFF).toChar()) else if (word == "par" || word == "line") o.append('\n') else if (word == "tab") o.append('\t') else if (sym in listOf("\\", "{", "}")) o.append(sym) }
                    i += m.value.length }
                else -> { if (skip < 0 && c != '\r' && c != '\n') o.append(c); i++ } } }
        return o.toString()
    }

    // ---- Word, Excel, PowerPoint, LibreOffice, libros y comprimidos ----

    private fun zip(ext: String, b: ByteArray, size: String): Read {
        val names = ArrayList<String>(); val parts = LinkedHashMap<String, String>(); var total = 0L
        ZipInputStream(ByteArrayInputStream(b)).use { z -> while (true) { val x = z.nextEntry ?: break; names += x.name
            // Un archivo tramposo puede ocupar mil veces más al abrirse: hay un tope.
            if (!x.isDirectory && x.name.matches(Regex("(?i)(word/(document|footnotes)|xl/(sharedStrings|workbook|worksheets/sheet\\d+)|ppt/slides/slide\\d+|content)\\.xml|.*\\.x?html?")) && total < LIMIT) { val o = ByteArrayOutputStream(); val k = ByteArray(65536); while (total < LIMIT) { val n = z.read(k); if (n < 0) break; o.write(k, 0, n); total += n }; parts[x.name] = o.toByteArray().decodeToString() }
            if (names.size > 20_000) break } }
        fun num(n: String) = Regex("\\d+").findAll(n).lastOrNull()?.value?.toInt() ?: 0
        parts["word/document.xml"]?.let { d -> return Read("documento de Word, $size", tidy(xml(d.replace(Regex("<w:tab/>"), "\t").replace(Regex("<w:br[^>]*/>|</w:p>"), "\n").replace(Regex("\\n(?=</w:tc>)"), "").replace("</w:tc>", "\t")))) }
        val slides = parts.filterKeys { it.startsWith("ppt/slides/") }.toSortedMap(compareBy { num(it) })
        if (slides.isNotEmpty()) return Read("presentación de ${slides.size} diapositivas, $size", tidy(slides.values.withIndex().joinToString("\n\n") { (i, s) -> "[Diapositiva ${i + 1}]\n" + xml(s.replace(Regex("<a:br/>|</a:p>"), "\n")) }))
        val sheets = parts.filterKeys { it.startsWith("xl/worksheets/") }.toSortedMap(compareBy { num(it) })
        if (sheets.isNotEmpty()) {
            val shared = parts["xl/sharedStrings.xml"]?.let { s -> Regex("(?s)<si\\b[^>]*?(?:/>|>(.*?)</si>)").findAll(s).map { m -> Regex("(?s)<t\\b[^>]*>(.*?)</t>").findAll(m.groupValues[1]).joinToString("") { entities(it.groupValues[1]) } }.toList() }.orEmpty()
            val titles = Regex("<sheet [^>]*?name=\"([^\"]*)\"").findAll(parts["xl/workbook.xml"].orEmpty()).map { entities(it.groupValues[1]) }.toList()
            val o = StringBuilder()
            sheets.values.forEachIndexed { i, s -> o.append("[Hoja ${titles.getOrNull(i) ?: i + 1}]\n")
                for (r in Regex("(?s)<row\\b[^>]*>(.*?)</row>").findAll(s)) { if (o.length > MAX) break; var at = 0
                    for (c in Regex("(?s)<c\\b([^>]*?)(?:/>|>(.*?)</c>)").findAll(r.groupValues[1])) { val a = c.groupValues[1]
                        val col = Regex("r=\"([A-Z]+)").find(a)?.groupValues?.get(1)?.fold(0) { x, ch -> x * 26 + (ch - 'A' + 1) }?.minus(1) ?: at
                        while (at < minOf(col, 200)) { o.append('\t'); at++ }
                        val v = Regex("(?s)<v>(.*?)</v>").find(c.groupValues[2])?.groupValues?.get(1)
                        o.append(if ("t=\"s\"" in a) shared.getOrElse(v?.toIntOrNull() ?: -1) { "" } else if ("inlineStr" in a) xml(c.groupValues[2]) else entities(v.orEmpty())) }
                    o.append('\n') }
                o.append('\n') }
            return Read("planilla de ${sheets.size} hoja${if (sheets.size == 1) "" else "s"}, $size", tidy(o.toString()))
        }
        parts["content.xml"]?.let { d -> return Read("documento de LibreOffice, $size", tidy(xml(d.replace(Regex("</text:(p|h)>(?=</table:table-cell>)"), "").replace("</table:table-cell>", "\t").replace(Regex("</text:(p|h)>|</table:table-row>|<text:line-break/>"), "\n").replace("<text:tab/>", "\t")))) }
        if (ext == "epub") return Read("libro, $size", tidy(parts.toSortedMap().values.joinToString("\n\n") { html(it) }))
        return Read((if (ext == "apk") "aplicación de Android" else "comprimido con ${names.size} archivos") + ", $size", "Contiene:\n" + names.take(300).joinToString("\n"))
    }
    private const val LIMIT = 30_000_000L

    // ---- PDF ----

    /** Lo justo del formato para sacar las letras de los PDF comunes. Los escaneados no traen letras: son fotos. */
    internal class Pdf(b: ByteArray) {
        private val s = String(b, Charsets.ISO_8859_1)
        private val objs = HashMap<Int, String>(); private val streams = HashMap<Int, Pair<Int, Int>>()
        private val fonts = HashMap<Int, Font>()
        private var work = 0L

        init {
            for (m in Regex("(?<!\\d)(\\d{1,8})\\s+\\d{1,5}\\s+obj\\b").findAll(s)) { val n = m.groupValues[1].toInt(); val a = m.range.last + 1; var e = s.indexOf("endobj", a).let { if (it < 0) s.length else it }
                val st = s.indexOf("stream", a)
                if (st in 0 until e && s.substring(maxOf(a, st - 4), st).trimEnd().endsWith(">>")) { var from = st + 6; if (s.getOrNull(from) == '\r') from++; if (s.getOrNull(from) == '\n') from++
                    val dict = s.substring(a, st); val len = Regex("/Length\\s+(\\d+)(?!\\s+\\d+\\s+R)").find(dict)?.groupValues?.get(1)?.toIntOrNull()
                    val to = len?.let { from + it }?.takeIf { it <= s.length && s.startsWith("endstream", it + s.substring(it, minOf(s.length, it + 3)).takeWhile { c -> c <= ' ' }.length) } ?: s.indexOf("endstream", from).let { if (it < 0) s.length else it }
                    objs[n] = dict; streams[n] = from to to } else { if (e - a > 2_000_000) e = a + 2_000_000; objs[n] = s.substring(a, e) } }
            if ("/Encrypt" in s && Regex("/Encrypt\\s+\\d+\\s+\\d+\\s+R|/Encrypt\\s*<<").containsMatchIn(s)) { objs.clear() }
            objs.filterValues { Regex("/Type\\s*/ObjStm").containsMatchIn(it) }.keys.toList().forEach { k -> val d = data(k) ?: return@forEach; val dict = objs[k]!!
                val n = int(dict, "N") ?: return@forEach; val first = int(dict, "First") ?: return@forEach; val head = d.take(first).trim().split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
                for (i in 0 until minOf(n, head.size / 2)) { val a = first + head[i * 2 + 1]; val e = if (i + 1 < head.size / 2) first + head[i * 2 + 3] else d.length; if (a in 0..e && e <= d.length) objs.putIfAbsent(head[i * 2], d.substring(a, e)) } }
        }
        private fun int(d: String, k: String) = Regex("/$k\\s+(\\d+)").find(d)?.groupValues?.get(1)?.toIntOrNull()
        private fun refs(t: String) = Regex("(\\d+)\\s+\\d+\\s+R\\b").findAll(t).map { it.groupValues[1].toInt() }.toList()

        private fun data(n: Int): String? {
            val (a, e) = streams[n] ?: return null; val d = objs[n] ?: return null; if (a > e) return null; var raw = s.substring(a, e)
            if (Regex("/(DCTDecode|JPXDecode|CCITTFaxDecode|JBIG2Decode|LZWDecode)").containsMatchIn(d)) return null
            if ("/ASCII85Decode" in d) raw = a85(raw)
            if ("/FlateDecode" !in d && !Regex("/Fl\\b").containsMatchIn(d)) return raw
            val inf = Inflater(); inf.setInput(raw.toByteArray(Charsets.ISO_8859_1)); val o = ByteArrayOutputStream(); val k = ByteArray(65536)
            try { while (!inf.finished() && work < 200_000_000) { val r = inf.inflate(k); if (r == 0) break; o.write(k, 0, r); work += r } } catch (x: java.util.zip.DataFormatException) { } finally { inf.end() }
            val out = o.toByteArray(); val p = int(d, "Predictor") ?: 1
            return String(if (p >= 10) unpredict(out, int(d, "Columns") ?: 1) else out, Charsets.ISO_8859_1)
        }
        private fun a85(t: String): String { val o = StringBuilder(); var v = 0L; var n = 0
            for (c in t) { if (c == '~') break; if (c == 'z' && n == 0) { o.append("\u0000\u0000\u0000\u0000"); continue }; if (c !in '!'..'u') continue; v = v * 85 + (c - '!'); if (++n == 5) { for (k in 3 downTo 0) o.append(((v shr (8 * k)) and 255).toInt().toChar()); v = 0; n = 0 } }
            if (n > 1) { for (q in n until 5) v = v * 85 + 84; for (k in 0 until n - 1) o.append(((v shr (24 - 8 * k)) and 255).toInt().toChar()) }; return o.toString() }
        private fun unpredict(b: ByteArray, w: Int): ByteArray { val rows = b.size / (w + 1); val o = ByteArray(rows * w)
            for (r in 0 until rows) { val f = b[r * (w + 1)].toInt(); for (i in 0 until w) { val x = b[r * (w + 1) + 1 + i]; val up = if (r > 0) o[(r - 1) * w + i] else 0; val lf = if (i > 0) o[r * w + i - 1] else 0; o[r * w + i] = when (f) { 1 -> (x + lf).toByte(); 2 -> (x + up).toByte(); 3 -> (x + ((lf.toInt() and 255) + (up.toInt() and 255)) / 2).toByte(); else -> x } } }
            return o }

        /** El valor de una clave: si apunta a otro objeto, lo que dice ese objeto. */
        private fun value(d: String, k: String): String? { val i = Regex("/$k(?![A-Za-z0-9])").find(d)?.range?.last?.plus(1) ?: return null; val t = d.substring(i).trimStart()
            Regex("(\\d+)\\s+\\d+\\s+R\\b").matchAt(t, 0)?.let { return objs[it.groupValues[1].toInt()]?.trim() }
            return if (t.startsWith("<<")) balanced(t, "<<", ">>") else if (t.startsWith("[")) balanced(t, "[", "]") else t.takeWhile { it !in "\r\n>" } }
        private fun balanced(t: String, a: String, b: String): String { var n = 0; var i = 0; while (i < t.length) { if (t.startsWith(a, i)) { n++; i += a.length } else if (t.startsWith(b, i)) { n--; i += b.length; if (n == 0) return t.substring(0, i) } else i++ }; return t }

        fun pages(): List<String> {
            val out = ArrayList<Pair<Int, String?>>(); val seen = HashSet<Int>()
            fun walk(n: Int, inherited: String?, deep: Int) { if (deep > 40 || !seen.add(n) || out.size > 3000) return; val d = objs[n] ?: return; val r = value(d, "Resources") ?: inherited
                if (Regex("/Type\\s*/Pages\\b").containsMatchIn(d) || "/Kids" in d) refs(value(d, "Kids").orEmpty()).forEach { walk(it, r, deep + 1) } else out += n to r }
            objs.entries.firstOrNull { Regex("/Type\\s*/Catalog\\b").containsMatchIn(it.value) }?.let { c -> refs(Regex("/Pages\\s+\\d+\\s+\\d+\\s+R").find(c.value)?.value.orEmpty()).forEach { walk(it, null, 0) } }
            if (out.isEmpty()) objs.filterValues { Regex("/Type\\s*/Page\\b").containsMatchIn(it) }.keys.sorted().forEach { out += it to value(objs[it]!!, "Resources") }
            var total = 0
            return out.map { (n, r) -> if (total > MAX) "" else { val d = objs[n]!!; val c = Regex("/Contents\\s*(\\[[^\\]]*]|\\d+\\s+\\d+\\s+R)").find(d)?.groupValues?.get(1).orEmpty()
                val ids = refs(c).flatMap { k -> if (k in streams) listOf(k) else refs(objs[k].orEmpty()) }
                show(ids.mapNotNull { data(it) }.joinToString("\n"), r.orEmpty(), 0).also { total += it.length } } }
        }

        private class Font(val wide: Boolean, val map: Map<Int, String>, val codes: Map<Int, String>)
        private fun font(n: Int): Font = fonts.getOrPut(n) { val d = objs[n].orEmpty(); val map = HashMap<Int, String>(); var wide = "/Type0" in d || "/Identity-H" in d
            Regex("/ToUnicode\\s+(\\d+)").find(d)?.groupValues?.get(1)?.toInt()?.let { data(it) }?.let { c ->
                fun u(h: String) = h.filter { it > ' ' }.chunked(4).mapNotNull { it.toIntOrNull(16)?.toChar() }.joinToString("")
                Regex("(?s)begincodespacerange\\s*<([0-9a-fA-F]+)>").find(c)?.let { wide = it.groupValues[1].length > 2 }
                for (b in Regex("(?s)beginbfchar(.*?)endbfchar").findAll(c)) for (m in Regex("<([0-9a-fA-F]+)>\\s*<([0-9a-fA-F\\s]*)>").findAll(b.groupValues[1])) map[m.groupValues[1].toInt(16)] = u(m.groupValues[2])
                for (b in Regex("(?s)beginbfrange(.*?)endbfrange").findAll(c)) for (m in Regex("(?s)<([0-9a-fA-F]+)>\\s*<([0-9a-fA-F]+)>\\s*(?:<([0-9a-fA-F\\s]+)>|\\[(.*?)])").findAll(b.groupValues[1])) { val a = m.groupValues[1].toInt(16); val z = minOf(m.groupValues[2].toInt(16), a + 65535)
                    if (m.groupValues[3].isNotEmpty()) { val f = u(m.groupValues[3]); if (f.isNotEmpty()) for (k in a..z) map[k] = f.dropLast(1) + (f.last() + (k - a)) } else Regex("<([0-9a-fA-F\\s]+)>").findAll(m.groupValues[4]).forEachIndexed { i, x -> map[a + i] = u(x.groupValues[1]) } } }
            val codes = HashMap<Int, String>(); value(d, "Encoding")?.let { e -> Regex("(?s)/Differences\\s*\\[(.*?)]").find(e)?.let { m -> var k = 0; for (t in Regex("\\d+|/[^\\s/\\]]+").findAll(m.groupValues[1])) if (t.value[0] == '/') { glyph(t.value.drop(1))?.let { codes[k] = it }; k++ } else k = t.value.toInt() } }
            Font(wide, map, codes) }
        private fun glyph(n: String): String? = when { n.length == 1 -> n; n.startsWith("uni") && n.length >= 7 -> n.substring(3, 7).toIntOrNull(16)?.toChar()?.toString(); n in GLYPHS -> GLYPHS[n]
            else -> Regex("([A-Za-z])(acute|grave|tilde|dieresis|circumflex|cedilla)").matchEntire(n)?.let { java.text.Normalizer.normalize(it.groupValues[1] + MARKS[it.groupValues[2]], java.text.Normalizer.Form.NFC) } }

        /** Sigue las órdenes de dibujo de la página y va juntando las letras. */
        private fun show(c: String, res: String, deep: Int): String {
            val o = StringBuilder(); var font: Font? = null; val stack = ArrayList<String>(); var i = 0; var y = 0f; var size = 1f; var run = 0; val fontDict = value(res, "Font").orEmpty(); val forms = value(res, "XObject").orEmpty()
            fun name(d: String, n: String) = Regex("/${Regex.escape(n)}\\s+(\\d+)\\s+\\d+\\s+R").find(d)?.groupValues?.get(1)?.toInt()
            fun decode(h: String): String { val f = font; if (f != null && f.wide) return (0 until h.length / 2).joinToString("") { k -> val v = h[k * 2].code * 256 + h[k * 2 + 1].code; f.map[v] ?: "" }
                return h.map { ch -> f?.map?.get(ch.code) ?: f?.codes?.get(ch.code) ?: String(byteArrayOf(ch.code.toByte()), CP) }.joinToString("") }
            fun space() { if (o.isNotEmpty() && !o.last().isWhitespace()) o.append(' ') }
            /** ¿Un espacio, o solo el ajuste entre dos letras? Se decide al final, según si la página trae sus propios espacios. */
            fun maybe(x: Float) { if (x > run * size) space() else if (o.isNotEmpty() && !o.last().isWhitespace()) o.append(MAYBE) }
            fun text(t: String) { val d = decode(t); run = d.length; o.append(d) }
            fun line() { if (o.isNotEmpty() && o.last() != '\n') o.append('\n') }
            while (i < c.length) { val ch = c[i]
                when {
                    ch <= ' ' -> i++
                    ch == '%' -> while (i < c.length && c[i] != '\n' && c[i] != '\r') i++
                    ch == '(' -> { val t = StringBuilder(); var n = 1; i++
                        while (i < c.length) { val x = c[i]
                            if (x == '\\') { val q = c.getOrElse(i + 1) { ' ' }; i += 2; when (q) { 'n' -> t.append('\n'); 'r' -> t.append('\r'); 't' -> t.append('\t'); 'b' -> t.append('\b'); 'f' -> t.append('\u000c'); '\r' -> if (c.getOrNull(i) == '\n') i++; '\n' -> {}; in '0'..'7' -> { var v = q - '0'; var k = 0; while (k < 2 && i < c.length && c[i] in '0'..'7') { v = v * 8 + (c[i] - '0'); i++; k++ }; t.append((v and 255).toChar()) }; else -> t.append(q) }; continue }
                            if (x == '(') n++; if (x == ')' && --n == 0) { i++; break }; t.append(x); i++ }
                        stack += "s$t" }
                    ch == '<' && c.getOrNull(i + 1) != '<' -> { val e = c.indexOf('>', i).let { if (it < 0) c.length else it }; val h = c.substring(i + 1, e).filter { it > ' ' }.let { if (it.length % 2 == 1) it + "0" else it }; stack += "s" + h.chunked(2).joinToString("") { (it.toIntOrNull(16) ?: 32).toChar().toString() }; i = e + 1 }
                    ch == '[' || ch == ']' || ch == '<' || ch == '>' || ch == '{' || ch == '}' -> { stack += ch.toString(); i++ }
                    ch == '/' -> { val e = i + 1; i++; while (i < c.length && c[i] > ' ' && c[i] !in "/[]()<>{}%") i++; stack += "/" + c.substring(e, i) }
                    else -> { val a = i; while (i < c.length && c[i] > ' ' && c[i] !in "/[]()<>{}%") i++; if (i == a) { i++; continue }; val w = c.substring(a, i)
                        if (w[0].isDigit() || w[0] in "-+.") { stack += w; if (stack.size > 5000) stack.clear(); continue }
                        fun num(k: Int) = stack.getOrNull(stack.size - k)?.toFloatOrNull() ?: 0f
                        when (w) {
                            "Tf" -> { size = kotlin.math.abs(num(1)).coerceAtLeast(0.1f); font = stack.getOrNull(stack.size - 2)?.removePrefix("/")?.let { name(fontDict, it) }?.let(::font) }
                            "Tj" -> stack.lastOrNull()?.takeIf { it.startsWith("s") }?.let { text(it.drop(1)) }
                            "'", "\"" -> { line(); stack.lastOrNull()?.takeIf { it.startsWith("s") }?.let { o.append(decode(it.drop(1))) } }
                            "TJ" -> { val from = stack.lastIndexOf("[").coerceAtLeast(0); run = stack.drop(from).sumOf { if (it.startsWith("s")) it.length - 1 else 0 }; stack.drop(from).forEach { if (it.startsWith("s")) o.append(decode(it.drop(1))) else if ((it.toFloatOrNull() ?: 0f) < -180) space() } }
                            "Td", "TD" -> if (kotlin.math.abs(num(1)) > 0.5f) line() else if (num(2) > 0) maybe(num(2))
                            "T*" -> line()
                            "Tm" -> { if (kotlin.math.abs(num(1) - y) > 1.5f) line() else space(); y = num(1) }
                            "ET" -> space()
                            "Do" -> if (deep < 6) name(forms, stack.lastOrNull()?.removePrefix("/").orEmpty())?.let { f -> if (Regex("/Subtype\\s*/Form").containsMatchIn(objs[f].orEmpty())) data(f)?.let { line(); o.append(show(it, value(objs[f]!!, "Resources") ?: res, deep + 1)) } }
                            "ID" -> { i = c.indexOf("EI", i).let { if (it < 0) c.length else it + 2 } }
                        }
                        stack.clear() }
                } }
            val own = o.count { it == ' ' }; val letters = o.count { it.isLetterOrDigit() }
            return o.toString().replace(MAYBE.toString(), if (deep == 0 && own * 14 < letters) " " else "").replace(Regex(" {2,}"), " ")
        }
        private companion object {
            const val MAYBE = '\u0001'
            val CP: java.nio.charset.Charset = java.nio.charset.Charset.forName("windows-1252")
            val MARKS = mapOf("acute" to "\u0301", "grave" to "\u0300", "tilde" to "\u0303", "dieresis" to "\u0308", "circumflex" to "\u0302", "cedilla" to "\u0327")
            val GLYPHS = mapOf("space" to " ", "period" to ".", "comma" to ",", "colon" to ":", "semicolon" to ";", "hyphen" to "-", "endash" to "–", "emdash" to "—", "parenleft" to "(", "parenright" to ")", "quoteright" to "’", "quoteleft" to "‘", "quotedblleft" to "“", "quotedblright" to "”", "quotesingle" to "'", "quotedbl" to "\"", "slash" to "/", "question" to "?", "questiondown" to "¿", "exclam" to "!", "exclamdown" to "¡", "percent" to "%", "dollar" to "$", "ampersand" to "&", "at" to "@", "plus" to "+", "equal" to "=", "asterisk" to "*", "numbersign" to "#", "underscore" to "_", "bullet" to "•", "ellipsis" to "…", "fi" to "fi", "fl" to "fl", "ff" to "ff", "ffi" to "ffi", "ffl" to "ffl", "degree" to "°", "zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ordmasculine" to "º", "ordfeminine" to "ª", "Euro" to "€", "less" to "<", "greater" to ">", "bracketleft" to "[", "bracketright" to "]")
        }
    }
}
