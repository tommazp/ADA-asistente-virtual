package app.ada.movil.core

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Arma archivos a partir de texto: Word, Excel, PowerPoint, PDF y cualquier formato de texto. */
object Make {
    /** Formatos que no son texto y no se pueden escribir desde acá. */
    private val MEDIA = setOf("png", "jpg", "jpeg", "gif", "webp", "heic", "mp3", "wav", "ogg", "m4a", "mp4", "mkv", "mov", "avi", "apk", "exe", "zip", "rar", "7z", "doc", "xls", "ppt", "psd", "dmg", "iso", "epub", "odt", "ods", "odp")

    fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    fun build(name: String, text: String): ByteArray = when (val e = ext(name)) {
        "docx" -> docx(text); "xlsx" -> xlsx(text); "pptx" -> pptx(text); "pdf" -> pdf(text)
        in MEDIA -> throw IllegalArgumentException("No sé crear archivos .$e. Puedo hacer PDF, Word, Excel, PowerPoint y cualquier archivo de texto o de código.")
        // Excel reconoce los acentos de un CSV solo si arranca con esta marca.
        "csv" -> ("\uFEFF" + unfence(text)).toByteArray()
        "txt" -> plain(text).toByteArray()
        else -> unfence(text).toByteArray()
    }

    /** La IA suele envolver el código en ``` aunque se le pida el archivo pelado. */
    private fun unfence(t: String) = Regex("\\s*```[\\w+-]*\\n([\\s\\S]*?)\\n?```\\s*").matchEntire(t)?.groupValues?.get(1) ?: t
    private fun plain(t: String) = blocks(t).joinToString("\n") { b -> when (b.kind) { "table" -> b.rows.joinToString("\n") { it.joinToString("\t") }; "li" -> "• " + bare(b.text); else -> bare(b.text) } }

    class Block(val kind: String, val text: String, val level: Int = 0, val rows: List<List<String>> = emptyList())

    fun blocks(text: String): List<Block> {
        val out = ArrayList<Block>(); val l = text.replace("\r", "").lines(); var i = 0
        while (i < l.size) {
            val s = l[i].trim(); val h = Regex("(#{1,6})\\s+(.*)").matchEntire(s); val li = Regex("[-*•]\\s+(.*)").matchEntire(s)
            if (s.startsWith("```")) { i++; while (i < l.size && !l[i].trim().startsWith("```")) out += Block("code", l[i++]) }
            else if (s.startsWith("|") && s.length > 1) {
                val rows = ArrayList<List<String>>(); while (i < l.size && l[i].trim().startsWith("|")) { val c = l[i].trim().trim('|').split('|').map { bare(it.trim()) }; if (!c.all { it.matches(Regex(":?-{2,}:?")) }) rows += c; i++ }; i--
                out += Block("table", "", rows = rows)
            } else if (h != null) out += Block("h", h.groupValues[2], h.groupValues[1].length) else if (li != null) out += Block("li", li.groupValues[1]) else out += Block("p", s)
            i++
        }
        while (out.firstOrNull()?.let { it.kind == "p" && it.text.isEmpty() } == true) out.removeAt(0)
        return out
    }
    fun bare(s: String) = s.replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1 ($2)").replace(Regex("\\*\\*|__|`"), "")
    private fun x(s: String) = s.filter { it >= ' ' || it == '\t' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun zip(vararg parts: Pair<String, String>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> parts.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } } }.toByteArray()
    private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val CT = "http://schemas.openxmlformats.org/package/2006/content-types"; private const val RL = "http://schemas.openxmlformats.org/package/2006/relationships"; private const val OD = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private fun types(vararg p: Pair<String, String>) = "$XML<Types xmlns=\"$CT\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" + p.joinToString("") { "<Override PartName=\"${it.first}\" ContentType=\"application/vnd.openxmlformats-officedocument.${it.second}+xml\"/>" } + "</Types>"
    private fun rels(vararg r: Pair<String, String>) = "$XML<Relationships xmlns=\"$RL\">" + r.mapIndexed { i, (t, to) -> "<Relationship Id=\"rId${i + 1}\" Type=\"$OD/$t\" Target=\"$to\"/>" }.joinToString("") + "</Relationships>"

    // ---- Word ----

    private fun runs(s: String, size: Int, bold: Boolean): String = s.replace("`", "").replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1 ($2)").split("**").mapIndexed { i, t -> if (t.isEmpty()) "" else "<w:r><w:rPr>${if (bold || i % 2 == 1) "<w:b/>" else ""}<w:sz w:val=\"$size\"/></w:rPr><w:t xml:space=\"preserve\">${x(t)}</w:t></w:r>" }.joinToString("")
    fun docx(text: String): ByteArray {
        val body = blocks(text).joinToString("") { b -> when (b.kind) {
            "h" -> "<w:p><w:pPr><w:keepNext/><w:spacing w:before=\"240\" w:after=\"80\"/><w:outlineLvl w:val=\"${b.level - 1}\"/></w:pPr>${runs(b.text, listOf(36, 30, 26).getOrElse(b.level - 1) { 24 }, true)}</w:p>"
            "li" -> "<w:p><w:pPr><w:spacing w:after=\"60\"/><w:ind w:left=\"420\" w:hanging=\"260\"/></w:pPr>${runs("•  " + b.text, 22, false)}</w:p>"
            "code" -> "<w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii=\"Consolas\" w:hAnsi=\"Consolas\"/><w:sz w:val=\"19\"/></w:rPr><w:t xml:space=\"preserve\">${x(b.text)}</w:t></w:r></w:p>"
            "table" -> { val n = b.rows.maxOf { it.size }; "<w:tbl><w:tblPr><w:tblW w:w=\"5000\" w:type=\"pct\"/><w:tblBorders>" + listOf("top", "left", "bottom", "right", "insideH", "insideV").joinToString("") { "<w:$it w:val=\"single\" w:sz=\"4\" w:color=\"BBBBBB\"/>" } + "</w:tblBorders></w:tblPr><w:tblGrid>" + "<w:gridCol w:w=\"${9000 / n}\"/>".repeat(n) + "</w:tblGrid>" +
                b.rows.mapIndexed { i, r -> "<w:tr>" + (0 until n).joinToString("") { k -> "<w:tc><w:tcPr><w:tcW w:w=\"${9000 / n}\" w:type=\"dxa\"/></w:tcPr><w:p>${runs(r.getOrElse(k) { "" }, 21, i == 0)}</w:p></w:tc>" } + "</w:tr>" }.joinToString("") + "</w:tbl><w:p/>" }
            else -> if (b.text.isEmpty()) "" else "<w:p><w:pPr><w:spacing w:after=\"140\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>${runs(b.text, 22, false)}</w:p>"
        } }
        return zip("[Content_Types].xml" to types("/word/document.xml" to "wordprocessingml.document.main"), "_rels/.rels" to rels("officeDocument" to "word/document.xml"),
            "word/document.xml" to "$XML<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1300\" w:right=\"1300\" w:bottom=\"1300\" w:left=\"1300\" w:header=\"700\" w:footer=\"700\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>")
    }

    // ---- Excel ----

    /** Filas de una tabla, de un CSV (coma, punto y coma o tabulador) o, si no hay nada de eso, una columna de renglones. */
    fun rows(text: String): List<List<String>> {
        val t = unfence(text).trim('\n', '\uFEFF'); blocks(t).firstOrNull { it.kind == "table" }?.let { return it.rows }
        val head = t.lineSequence().firstOrNull().orEmpty(); val sep = listOf('\t', ';', ',').maxByOrNull { s -> head.count { it == s } }!!
        val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val cell = StringBuilder(); var quoted = false; var i = 0
        while (i < t.length) { val c = t[i]
            if (quoted) { if (c == '"' && t.getOrNull(i + 1) == '"') { cell.append('"'); i++ } else if (c == '"') quoted = false else cell.append(c) }
            else if (c == '"' && cell.isBlank()) { quoted = true; cell.clear() } else if (c == sep) { row.add(cell.toString().trim()); cell.clear() }
            else if (c == '\n') { row.add(cell.toString().trim()); cell.clear(); out += row; row = ArrayList() } else if (c != '\r') cell.append(c)
            i++ }
        row.add(cell.toString().trim()); out += row
        return out.filter { r -> r.any { it.isNotEmpty() } }
    }
    private fun column(i: Int): String = (if (i >= 26) column(i / 26 - 1) else "") + ('A' + i % 26)
    /** «1.234,50» y «1234.50» son números; «0011» es un código, y «1.234» solo puede ser las dos cosas: se deja como está. */
    internal fun number(s: String): String? = when {
        s.matches(Regex("-?[1-9]\\d{0,2}\\.\\d{3}")) -> null
        s.matches(Regex("-?(0|[1-9]\\d{0,14})(\\.\\d+)?")) -> s
        s.matches(Regex("-?[1-9]\\d{0,2}(\\.\\d{3})+(,\\d+)?")) || s.matches(Regex("-?(0|[1-9]\\d{0,14}),\\d+")) -> s.replace(".", "").replace(',', '.')
        else -> null
    }
    fun xlsx(text: String): ByteArray {
        val r = rows(text); val n = r.maxOfOrNull { it.size } ?: 1
        val cols = (0 until n).joinToString("") { k -> "<col min=\"${k + 1}\" max=\"${k + 1}\" width=\"${((r.maxOf { it.getOrNull(k)?.length ?: 0 }) + 3).coerceIn(9, 60)}\" customWidth=\"1\"/>" }
        val data = r.mapIndexed { i, row -> "<row r=\"${i + 1}\">" + row.mapIndexed { k, v -> val at = "${column(k)}${i + 1}"; val s = if (i == 0 && r.size > 1) " s=\"1\"" else ""
            when { v.startsWith("=") && v.length > 1 -> "<c r=\"$at\"$s><f>${x(v.drop(1))}</f></c>"; number(v) != null -> "<c r=\"$at\"$s><v>${number(v)}</v></c>"; else -> "<c r=\"$at\"$s t=\"inlineStr\"><is><t xml:space=\"preserve\">${x(v)}</t></is></c>" } }.joinToString("") + "</row>" }.joinToString("")
        val m = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        return zip("[Content_Types].xml" to types("/xl/workbook.xml" to "spreadsheetml.sheet.main", "/xl/worksheets/sheet1.xml" to "spreadsheetml.worksheet", "/xl/styles.xml" to "spreadsheetml.styles"), "_rels/.rels" to rels("officeDocument" to "xl/workbook.xml"),
            "xl/workbook.xml" to "$XML<workbook xmlns=\"$m\" xmlns:r=\"$OD\"><sheets><sheet name=\"Hoja 1\" sheetId=\"1\" r:id=\"rId1\"/></sheets><calcPr fullCalcOnLoad=\"1\"/></workbook>", "xl/_rels/workbook.xml.rels" to rels("worksheet" to "worksheets/sheet1.xml", "styles" to "styles.xml"),
            "xl/styles.xml" to "$XML<styleSheet xmlns=\"$m\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"2\"><xf fontId=\"0\"/><xf fontId=\"1\" applyFont=\"1\"/></cellXfs></styleSheet>",
            "xl/worksheets/sheet1.xml" to "$XML<worksheet xmlns=\"$m\"><cols>$cols</cols><sheetData>$data</sheetData></worksheet>")
    }

    // ---- PowerPoint ----

    /** Cada título arranca una diapositiva. */
    fun pptx(text: String): ByteArray {
        val slides = ArrayList<Pair<String, ArrayList<String>>>()
        blocks(text).forEach { b -> when (b.kind) { "h" -> slides += bare(b.text) to ArrayList(); else -> { if (slides.isEmpty()) slides += "" to ArrayList(); val l = slides.last().second; if (b.kind == "table") b.rows.forEach { l += it.joinToString("   ") } else if (b.text.isNotBlank() && b.text != "---") l += (if (b.kind == "li") "•  " else "") + bare(b.text) } } }
        if (slides.isEmpty()) slides += "" to ArrayList()
        val ns = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"$OD\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""
        val tree = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>"
        fun box(id: Int, name: String, y: Int, h: Int, size: Int, bold: Boolean, lines: List<String>) = "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"$name\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"700000\" y=\"$y\"/><a:ext cx=\"10792000\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr><p:txBody><a:bodyPr wrap=\"square\"><a:normAutofit/></a:bodyPr><a:lstStyle/>" +
            lines.ifEmpty { listOf("") }.joinToString("") { "<a:p><a:pPr><a:spcAft><a:spcPts val=\"900\"/></a:spcAft></a:pPr><a:r><a:rPr lang=\"es-AR\" sz=\"$size\"${if (bold) " b=\"1\"" else ""}/><a:t>${x(it)}</a:t></a:r></a:p>" } + "</p:txBody></p:sp>"
        val parts = ArrayList<Pair<String, String>>()
        slides.forEachIndexed { i, (t, l) -> val room = l.sumOf { 1 + it.length / 75 }; val size = if (room <= 8) 2200 else if (room <= 12) 1800 else 1400
            parts += "ppt/slides/slide${i + 1}.xml" to "$XML<p:sld $ns><p:cSld><p:spTree>$tree${box(2, "Título", 500000, 1000000, 3600, true, listOf(t))}${box(3, "Texto", 1700000, 4600000, size, false, l)}</p:spTree></p:cSld></p:sld>"
            parts += "ppt/slides/_rels/slide${i + 1}.xml.rels" to rels("slideLayout" to "../slideLayouts/slideLayout1.xml") }
        val n = slides.size; fun c(v: String) = "<a:srgbClr val=\"$v\"/>"
        val theme = "$XML<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"ADA\"><a:themeElements><a:clrScheme name=\"ADA\"><a:dk1>${c("1F1B12")}</a:dk1><a:lt1>${c("FFFFFF")}</a:lt1><a:dk2>${c("3A3427")}</a:dk2><a:lt2>${c("FFF6E3")}</a:lt2><a:accent1>${c("C98F1B")}</a:accent1><a:accent2>${c("4D8FBF")}</a:accent2><a:accent3>${c("6B8E4E")}</a:accent3><a:accent4>${c("B5563C")}</a:accent4><a:accent5>${c("7B6BA8")}</a:accent5><a:accent6>${c("8A8375")}</a:accent6><a:hlink>${c("2F7DB3")}</a:hlink><a:folHlink>${c("7B6BA8")}</a:folHlink></a:clrScheme><a:fontScheme name=\"ADA\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme><a:fmtScheme name=\"ADA\"><a:fillStyleLst>" + "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>".repeat(3) + "</a:fillStyleLst><a:lnStyleLst>" + "<a:ln><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln>".repeat(3) + "</a:lnStyleLst><a:effectStyleLst>" + "<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3) + "</a:effectStyleLst><a:bgFillStyleLst>" + "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>".repeat(3) + "</a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>"
        return zip("[Content_Types].xml" to types("/ppt/presentation.xml" to "presentationml.presentation.main", "/ppt/slideMasters/slideMaster1.xml" to "presentationml.slideMaster", "/ppt/slideLayouts/slideLayout1.xml" to "presentationml.slideLayout", "/ppt/theme/theme1.xml" to "theme", *Array(n) { "/ppt/slides/slide${it + 1}.xml" to "presentationml.slide" }),
            "_rels/.rels" to rels("officeDocument" to "ppt/presentation.xml"),
            "ppt/presentation.xml" to "$XML<p:presentation $ns><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>${(0 until n).joinToString("") { "<p:sldId id=\"${256 + it}\" r:id=\"rId${it + 2}\"/>" }}</p:sldIdLst><p:sldSz cx=\"12192000\" cy=\"6858000\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>",
            "ppt/_rels/presentation.xml.rels" to rels("slideMaster" to "slideMasters/slideMaster1.xml", *Array(n) { "slide" to "slides/slide${it + 1}.xml" }),
            "ppt/slideMasters/slideMaster1.xml" to "$XML<p:sldMaster $ns><p:cSld><p:bg><p:bgPr><a:solidFill><a:schemeClr val=\"bg1\"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree>$tree</p:spTree></p:cSld><p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/><p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>",
            "ppt/slideMasters/_rels/slideMaster1.xml.rels" to rels("slideLayout" to "../slideLayouts/slideLayout1.xml", "theme" to "../theme/theme1.xml"),
            "ppt/slideLayouts/slideLayout1.xml" to "$XML<p:sldLayout $ns type=\"blank\"><p:cSld name=\"Vacía\"><p:spTree>$tree</p:spTree></p:cSld></p:sldLayout>", "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to rels("slideMaster" to "../slideMasters/slideMaster1.xml"),
            "ppt/theme/theme1.xml" to theme, *parts.toTypedArray())
    }

    // ---- PDF ----

    /** Anchos de Helvetica, del espacio a la virgulilla. */
    private val WIDTHS = ("278 278 355 556 556 889 667 191 333 333 389 584 278 333 278 278 556 556 556 556 556 556 556 556 556 556 278 278 584 584 584 556 1015 667 667 722 722 667 611 778 722 278 500 667 556 833 722 778 667 778 722 667 611 722 667 944 667 667 611 278 278 278 469 556 333 " +
        "556 556 500 556 556 278 556 556 222 222 500 222 833 556 556 556 556 333 500 278 556 500 722 500 500 500 334 260 334 584").split(" ").map { it.toInt() }
    private val CP = java.nio.charset.Charset.forName("windows-1252")
    private fun width(s: String, size: Float, bold: Boolean) = s.sumOf { c -> WIDTHS.getOrElse((Wake.plain(c.toString()).firstOrNull() ?: 'x').let { if (c.isUpperCase()) it.uppercaseChar() else it }.code - 32) { 556 } } * size / 1000f * if (bold) 1.07f else 1f

    fun pdf(text: String): ByteArray {
        class Line(val s: String, val size: Float, val font: Int, val x: Float, val gap: Float, val rule: Boolean = false)
        val left = 56f; val right = 539f; val lines = ArrayList<Line>()
        fun wrap(s: String, size: Float, font: Int, x: Float, gap: Float, first: String = "") {
            var cur = first; var g = gap; val room = right - x
            for (w0 in s.split(' ')) { var w = w0
                while (width(w, size, font == 2) > room) { var k = w.length; while (k > 1 && width(w.take(k), size, font == 2) > room) k--; if (cur.isNotBlank()) { lines += Line(cur, size, font, x, g); g = 0f; cur = "" }; lines += Line(w.take(k), size, font, x, g); g = 0f; w = w.drop(k) }
                val next = if (cur.isEmpty() || cur == first) cur + w else "$cur $w"
                if (width(next, size, font == 2) > room) { lines += Line(cur, size, font, x, g); g = 0f; cur = w } else cur = next }
            lines += Line(cur, size, font, x, g)
        }
        blocks(text).forEach { b -> when (b.kind) {
            "h" -> { val z = listOf(20f, 16f, 13.5f).getOrElse(b.level - 1) { 12f }; wrap(bare(b.text), z, 2, left, z * 0.8f) }
            "li" -> wrap(bare(b.text), 11f, 1, left + 14, 3f, "•  "); "code" -> b.text.chunked(88).ifEmpty { listOf("") }.forEach { lines += Line(it, 9f, 3, left, 0f) }
            "table" -> { val n = b.rows.maxOf { it.size }; val w = (right - left) / n
                b.rows.forEachIndexed { r, row -> val cells = (0 until n).map { k -> var rest = row.getOrElse(k) { "" }; val l = ArrayList<String>(); while (rest.isNotEmpty() && l.size < 6) { var e = rest.length; while (e > 1 && width(rest.take(e), 10f, r == 0) > w - 8) { val sp = rest.lastIndexOf(' ', e - 1); e = if (sp > 0) sp else e - 1 }; l += rest.take(e); rest = rest.drop(e).trimStart() }; l }
                    for (q in 0 until maxOf(1, cells.maxOf { it.size })) (0 until n).forEach { k -> lines += Line(cells[k].getOrElse(q) { "" }, 10f, if (r == 0) 2 else 1, left + k * w, if (k == 0) (if (q == 0) 5f else 0f) else -1f, k == 0 && q == 0) } } }
            else -> if (b.text.isNotEmpty()) wrap(bare(b.text), 11f, 1, left, 7f)
        } }
        val pages = ArrayList<StringBuilder>(); var y = 0f
        fun esc(s: String) = s.toByteArray(CP).joinToString("") { b -> val c = b.toInt() and 255; if (c in 32..126 && c != 40 && c != 41 && c != 92) c.toChar().toString() else "\\%03o".format(c) }
        lines.forEach { l -> val same = l.gap < 0
            if (!same) { y -= l.gap + l.size * 1.35f; if (pages.isEmpty() || y < 56) { pages += StringBuilder(); y = 842 - 56 - l.size } }
            if (l.rule) pages.last().append("0.8 G 0.5 w $left ${y + l.size + 1} m $right ${y + l.size + 1} l S\n")
            val s = l.s.filter { !Character.isSurrogate(it) }
            if (s.isNotEmpty()) pages.last().append("BT /F${l.font} ${l.size} Tf ${l.x} $y Td (${esc(s)}) Tj ET\n") }
        if (pages.isEmpty()) pages += StringBuilder()
        val n = pages.size; val objs = ArrayList<String>()
        objs += "<< /Type /Catalog /Pages 2 0 R >>"; objs += "<< /Type /Pages /Count $n /Kids [${(0 until n).joinToString(" ") { "${6 + it * 2} 0 R" }}] >>"
        listOf("Helvetica", "Helvetica-Bold", "Courier").forEach { objs += "<< /Type /Font /Subtype /Type1 /BaseFont /$it /Encoding /WinAnsiEncoding >>" }
        pages.forEachIndexed { i, p -> objs += "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> /Contents ${7 + i * 2} 0 R >>"; objs += "<< /Length ${p.length} >>\nstream\n${p}endstream" }
        val o = StringBuilder("%PDF-1.4\n"); val at = objs.mapIndexed { i, s -> o.length.also { o.append("${i + 1} 0 obj\n$s\nendobj\n") } }; val xref = o.length
        o.append("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n"); at.forEach { o.append("%010d 00000 n \n".format(it)) }
        o.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return o.toString().toByteArray(Charsets.ISO_8859_1)
    }
}
