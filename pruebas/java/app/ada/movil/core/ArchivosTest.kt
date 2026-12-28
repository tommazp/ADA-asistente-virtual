package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ArchivosTest {
    private val md = "# Viaje a Córdoba\n\nSalimos el **sábado** a las 8:30, ¿sí?\n\n## Qué llevar\n- Mate & termo\n- Ñoquis <caseros>\n\n| Cosa | Precio |\n|---|---|\n| Nafta | 12500,50 |\n| Peaje | 900 |\n\n" + "Un renglón bastante largo para ver que corte bien las líneas y no se salga de la hoja. ".repeat(12)

    @Test fun loQueCreaSeVuelveALeer() {
        val dir = File(System.getProperty("java.io.tmpdir"), "ada-archivos").apply { mkdirs() }
        for (e in listOf("docx", "pptx", "pdf", "md", "txt")) { val b = Make.build("viaje.$e", md); File(dir, "viaje.$e").writeBytes(b); val r = Docs.read("viaje.$e", "", b)
            for (w in listOf("Viaje a Córdoba", "Mate & termo", "Ñoquis <caseros>", "¿sí?", "Peaje")) assertTrue("$e: falta $w en ${r.text.take(400)}", w in r.text); assertFalse(e, e != "md" && "**" in r.text) }
        val x = Make.build("gastos.xlsx", "Cosa,Precio,Código\nNafta,\"12500,50\",0011\n\"Peaje, ida\",900,1.234\nTotal,=SUM(B2:B3),"); File(dir, "gastos.xlsx").writeBytes(x); val r = Docs.read("gastos.xlsx", "", x); println(r.about + "\n" + r.text)
        assertTrue("Peaje, ida\t900\t1.234" in r.text); assertTrue("Nafta\t12500.50\t0011" in r.text); assertTrue("[Hoja Hoja 1]" in r.text)
        assertEquals("print('a')", String(Make.build("a.py", "```python\nprint('a')\n```"))); assertThrows(IllegalArgumentException::class.java) { Make.build("a.mp3", "x") }
        assertEquals(listOf(null, "1234567.5", "-0.5", null, "7", null), listOf("1.234", "1.234.567,5", "-0,5", "0011", "7", "hola").map { Make.number(it) })
        val muchas = Docs.read("l.pdf", "", Make.build("l.pdf", (1..200).joinToString("\n\n") { "Renglón $it" })); assertTrue(muchas.about, "páginas" in muchas.about); assertTrue("Renglón 200" in muchas.text)
    }
    @Test fun leeLosDeOtrosProgramas() {
        val dir = System.getenv("MUESTRAS")?.let(::File)?.takeIf { it.isDirectory }; org.junit.Assume.assumeTrue(dir != null)
        dir!!.listFiles()!!.sorted().forEach { f -> val r = Docs.read(f.name, "", f.readBytes()); println("== ${f.name}: ${r.about}: ${r.text.take(260).replace("\n", " / ")}")
            if (f.name.startsWith("si-")) for (w in listOf("Viaje a Córdoba", "Ñoquis")) assertTrue("${f.name}: falta $w", w in r.text) }
    }
    @Test fun formatosSueltos() {
        assertEquals("Hola ñandú", Docs.text("Hola ñandú".toByteArray(charset("windows-1252")))); assertNull(Docs.text(ByteArray(900) { (it * 7).toByte() })); assertEquals("", Docs.read("a.mp3", "audio/mpeg", ByteArray(900) { (it * 7).toByte() }).text)
        assertEquals("Hola & chau\nñandú", Docs.read("a.html", "", "<html><head><title>x</title></head><body><script>malo()</script><p>Hola &amp; chau</p><p>&ntilde;and&#250;</p></body></html>".toByteArray()).text)
        assertEquals("Año é\nfin", Docs.read("a.rtf", "", "{\\rtf1{\\fonttbl{\\f0 Arial;}}A\\'f1o \\u233?\\par fin}".toByteArray()).text)
        for (roto in listOf("%PDF-1.4 roto", "PK\u0003\u0004roto", "%PDF-1.4\n1 0 obj << /Type /Catalog /Pages 1 0 R >> endobj 2 0 obj <</Kids [2 0 R]>>")) assertEquals("", Docs.read("x.pdf", "", roto.toByteArray(Charsets.ISO_8859_1)).text.removePrefix("Contiene:\n").trim())
    }
    @Test fun adjuntos() {
        val r = Attach.ref("ab12", "in|forme\n1.pdf"); assertEquals("ab12", Attach.id(r)); assertEquals("in-forme 1.pdf", Attach.name(r)); assertTrue(Attach.isRef(r)); assertFalse(Attach.isRef("x.jpg"))
        val t = Attach.join("Resumime esto", listOf(Triple(r, "PDF de 9 páginas, 1 MB", "z".repeat(9000)))); assertEquals("Resumime esto", Attach.said(t)); assertTrue("leer_archivo" in t); assertTrue(t.length < 7400)
    }
    @Test fun titulosYOrdenes() {
        assertEquals("Ideas para el cumple de mamá", Titles.of("Che, ADA, decime ideas para el cumple de mamá")); assertEquals("Charla nueva", Titles.of("…")); assertTrue(Titles.of("Quiero que me expliques con lujo de detalle cómo funciona un motor diésel").length <= 40)
        for (t in listOf("Charla nueva", "Empecemos una charla nueva", "Abrí un chat nuevo", "nuevo chat", "empezá otra conversación de cero")) assertEquals(t, "", Titles.order(t))
        assertEquals("viaje", Titles.order("Volvé a la charla del viaje")); assertEquals("presupuesto", Titles.order("abrí el chat del presupuesto")); for (t in listOf("tuve una charla nueva con mi jefe", "poné música", "qué hablamos en la charla del viaje")) assertNull(t, Titles.order(t))
        assertEquals("Viaje a Bariloche", Titles.pick(listOf("Motor diésel", "Viaje a Bariloche"), "la charla de los viajes") { it }); assertNull(Titles.pick(listOf("Motor"), "la charla") { it })
    }
    @Test fun informe() {
        val s = Faults.safe("falla gemini: Authorization Bearer abc.def y AIzaSyA1234567890abc a juan@x.com «mensaje para Ana» https://api.x.com/v1?key=1 +54 9 11 5555 4444"); println(s)
        for (w in listOf("abc.def", "AIza", "juan", "Ana", "key=1", "5555")) assertFalse(w, w in s); assertTrue("api.x.com" in s)
        val now = System.currentTimeMillis(); val l = Faults.parse((List(5) { Faults.line(Faults.Fault(now - it, Faults.AI, "gemini: RATE")) } + Faults.line(Faults.Fault(now, Faults.WISH, "Que hable más bajo de noche")) + "basura").joinToString("\n"))
        assertEquals(6, l.size); assertEquals(5, Faults.group(l).single().times); val r = Faults.report(l, listOf("Teléfono" to "x")) { "hoy" }; assertTrue("conectar otra gratis" in r); assertTrue("Que hable más bajo de noche" in r); assertTrue("5 veces" in r)
    }
    @Test fun primeraPersonaYVozLimpia() {
        val p = Prompt.system("Tomi", emptyList(), others = listOf("«Viaje»: a Bariloche")); assertTrue("primera persona" in p); assertTrue("«Viaje»" in p)
        val out = ArrayList<String>(); val c = SentenceCutter { out += it }; c.push("[jueves 24 de diciembre de 2026, 14:30, zona America/Buenos_Aires] Dale 😀, lo vi en www.x.com y anda. "); c.end(); assertEquals("Dale, lo vi en y anda.", out.joinToString(" "))
        assertEquals("[ver] a las 14:30", SentenceCutter.unstamp("[ver] a las 14:30"))
        for (t in listOf("No me digas Tomás", "hablame más corto", "sos muy larga para contestar", "te equivocaste", "prefiero que me hables de vos")) assertTrue(t, Bond.feedback(t)); assertFalse(Bond.feedback("qué hora es"))
    }
}
