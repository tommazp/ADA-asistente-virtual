package app.ada.movil.core

import app.ada.movil.core.llm.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

class NuevoTest {
    private val key = "3f9c2cc00c11dc76f14be16c415f304bed8f7e373db09aa89fced2db7506830a"
    private val sealed = "AAECAwQFBgcICQoLbxk6bNye7OtKLS0XMlkudsEV5GvVOqd8RQ9etBod"

    // Los mismos valores que en compu/vector_test.go: los dos programas tienen que entenderse.
    @Test fun cifradoIgualQueEnLaCompu() {
        val k = Link.key(" abcd-efgh-jkmn-pqrs-tvwx-yzoi "); assertEquals(key, k.joinToString("") { "%02x".format(it) })
        assertEquals("¡Hola, compu!", Link.open(k, sealed, "pedido|1|2")); assertNull("para otro equipo", Link.open(k, sealed, "pedido|1|3")); assertNull(Link.open(Link.key(Link.code()), sealed, "pedido|1|2"))
        val c = Link.code(); assertTrue(Link.valid(c)); assertEquals(29, c.length); assertNotEquals(c, Link.code()); assertNotEquals(Link.seal(k, "x", "y"), Link.seal(k, "x", "y"))
        val i = Link.readInvite("mirá: " + Link.invite("https://a.supabase.co/", "pub", c) + " dale")!!; assertEquals("https://a.supabase.co", i.first); assertEquals(Link.clean(c), i.third); assertNull(Link.readInvite("ADA1.abc"))
    }

    /** Una base de juguete en memoria, alcanza para ida y vuelta. */
    private class Base : AutoCloseable {
        val orders = LinkedHashMap<String, JSONObject>(); val devices = LinkedHashMap<String, JSONObject>()
        private val s = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x ->
            val m = x.requestHeaders.getFirst("x-http-method-override") ?: x.requestMethod; val u = x.requestURI.toString(); val raw = x.requestBody.readBytes().decodeToString(); val t = if ("ordenes" in u) orders else devices
            val id = Regex("[?&]id=eq\\.([\\w-]+)").find(u)?.groupValues?.get(1); val to = Regex("para=eq\\.([\\w-]+)").find(u)?.groupValues?.get(1); val now = java.time.OffsetDateTime.now().toString()
            val hit = t.values.filter { (id == null || it.getString("id") == id) && (to == null || it.getString("para") == to) && ("=is.null" !in u || !it.has("respuesta")) && ("not.is.null" !in u || it.has("respuesta")) }
            val out = when (m) { "GET" -> JSONArray(hit).toString(); "DELETE" -> { t.keys.removeAll(hit.map { it.getString("id") }.toSet()); "" }
                "PATCH" -> { val b = JSONObject(raw); hit.forEach { h -> b.keys().forEach { h.put(it, if (it == "visto") now else b.get(it)) } }; JSONArray(hit).toString() }
                else -> { val b = JSONObject(raw); if (b.has("visto")) b.put("visto", now); t[b.getString("id")] = b; "" } }.toByteArray()
            x.sendResponseHeaders(200, if (out.isEmpty()) -1 else out.size.toLong()); if (out.isNotEmpty()) x.responseBody.write(out); x.close() }; start() }
        fun cloud() = Cloud("http://127.0.0.1:${s.address.port}", "pub", { Session("A", "r", Long.MAX_VALUE, "u") }, {})
        override fun close() = s.stop(0)
    }

    @Test fun ordenesIdaYVueltaYSinRepetir() = Base().use { b ->
        val k = Link.key(Link.code()); val pc = Remote({ b.cloud() }, { k }); val cel = Remote({ b.cloud() }, { k }); val did = ArrayList<String>()
        pc.announce("pc-1", "Notebook", "Windows 11", "compu", setOf("abrir", "traer")); val d = cel.devices().single(); assertEquals("Notebook", d.name); assertTrue(d.online); assertEquals(setOf("abrir", "traer"), d.allows)
        assertFalse("la base no ve nada legible", "Notebook" in b.devices.values.first().toString()); assertTrue("con otro código no se ve", Remote({ b.cloud() }, { Link.key(Link.code()) }).devices().isEmpty())
        var saved: JSONObject? = null; val worker = Thread { repeat(60) { b.orders.values.firstOrNull()?.let { saved = JSONObject(it.toString()) }; pc.serve("pc-1") { a, x -> did += a + x.optString("dato"); if (a == "traer") Outcome(true, "va", Attached("a.txt", "text/plain", "hola".toByteArray())) else Outcome(true, "Abrí ${x.optString("dato")}") }; Thread.sleep(40) } }.apply { start() }
        assertEquals("Abrí chrome", cel.order(d, "abrir", JSONObject().put("dato", "chrome")).text); assertEquals("hola", String(cel.order(d, "traer").file!!.bytes)); worker.join()
        assertTrue("no quedan órdenes en la base", b.orders.isEmpty()); assertFalse("chrome" in saved.toString())
        // Alguien con acceso a la base vuelve a poner una orden vieja, o se la manda a otro equipo.
        b.orders[saved!!.getString("id")] = saved!!.apply { remove("respuesta") }; assertEquals(0, pc.serve("pc-1") { _, _ -> fail("repitió"); Outcome(true, "") })
        val n = did.size; b.orders.clear(); b.orders["x"] = JSONObject().put("id", "x").put("para", "pc-1").put("pedido", Link.seal(k, "{\"t\":${System.currentTimeMillis() - 300_000},\"accion\":\"abrir\"}", "pedido|x|pc-1"))
        pc.serve("pc-1") { a, _ -> did += a; Outcome(true, "") }; assertEquals("vieja", n, did.size)
        assertTrue("no contestó" in cel.order(d, "abrir", wait = 500).text)
    }

    @Test fun pedidosRapidosALaCompu() {
        fun p(s: String) = Far.parse(s)?.let { "${it.action}:${it.data}" }
        assertEquals("abrir:chrome", p("Abrí Chrome en la compu")); assertEquals("abrir:youtube.com", p("ada, abrime youtube.com en mi pc por favor")); assertEquals("bloquear:", p("Bloqueá la compu.")); assertEquals("apagar:", p("apagá la computadora"))
        assertEquals("musica:pausa", p("pausá la música en la compu")); assertEquals("volumen:30", p("poné el volumen al 30% en la notebook")); assertEquals("pantalla:", p("mostrame la pantalla de la compu")); assertEquals("volumen:subir", p("subí el volumen de la compu"))
        listOf("abrí chrome", "abrí chrome y buscá recetas en la compu", "no apagues la compu", "¿qué compu me compro?", "mañana apagá la compu", "tengo sueño en la compu").forEach { assertNull(it, Far.parse(it)) }
    }

    @Test fun vinculo() {
        val r = Bond.read("Acá va: {\"vinculo\":\"Sos irónica pero cariñosa con él.\",\"recuerdos\":[\"Tiene un perro que se llama Roco.\",\"El perro de la persona se llama Roco\",\"Su clave es AIzaSyA1234567890abcdefghijklmnopqrstuv\"]}", emptyList())!!
        assertEquals(listOf("Tiene un perro que se llama Roco."), r.facts); assertNull(Bond.read("no sé", emptyList())); assertNull(Bond.read("{\"vinculo\":3}", emptyList())); assertTrue(Bond.read("{\"vinculo\":\"${"Hola che. ".repeat(300)}\"}", emptyList())!!.bond.length <= Bond.MAX)
        assertTrue("[con una imagen]" in Bond.request("", emptyList(), listOf(Msg("user", "mirá", 1, images = listOf("a.jpg")))))
    }

    @Test fun buscarEnCharlas() {
        val all = listOf(Msg("assistant", "¡Qué lindo Bariloche!", 2000), Msg("user", "Me voy a Bariloche en marzo con Sofi", 1000), Msg("user", "Compré pan", 500))
        val t = Recall.find(all, "viaje a Bariloche", { "h$it" }); assertTrue(t, "marzo" in t && "Qué lindo" in t && "pan" !in t); assertTrue("No encontré" in Recall.find(all, "auto", { "" })); assertTrue("No encontré" in Recall.find(all, "bariloche", { "" }, skip = 900))
    }

    @Test fun imagenesEnLosDosFormatos() {
        val h = listOf(Msg("user", "¿qué es?", 1, images = listOf("a.jpg", "vieja.jpg")), Msg("assistant", "", 2, listOf(Call("c1", "usar_equipo", "{}"), Call("c2", "linterna", "{}"))), Msg("tool", "pantalla", 3, callId = "c1", images = listOf("p.jpg")), Msg("tool", "ok", 4, callId = "c2")); val img = mapOf("a.jpg" to "QQ==", "p.jpg" to "Qg==")
        val o = Wire.openAi("S", h, { "h" }, { false }, img).objects(); assertEquals(listOf("system", "user", "assistant", "tool", "tool", "user"), o.map { it.getString("role") })
        val c = o[1].getJSONArray("content").objects(); assertEquals("data:image/jpeg;base64,QQ==", c.first { it.getString("type") == "image_url" }.getJSONObject("image_url").getString("url")); assertEquals(1, c.count { it.getString("type") == "image_url" }); assertTrue("Qg==" in o[5].toString())
        val k = Wire.claude(h, { "h" }, img).objects(); val s = k[0].getJSONArray("content").objects().first { it.getString("type") == "image" }.getJSONObject("source"); assertEquals("image/jpeg", s.getString("media_type")); assertEquals("QQ==", s.getString("data")); assertTrue("Qg==" in k.last().toString())
        assertEquals("sin imágenes todo queda como antes", "[h]\nhola", Wire.openAi("S", listOf(Msg("user", "hola", 1)), { "[h]" }, { false }).getJSONObject(1).getString("content").replace("[[h]]", "[h]"))
    }

    @Test fun imagenesDeInternet() {
        FakeServer().use { s ->
            s.say(200, """{"images":[{"url":"${s.url}/a.png","description":"Un glaciar"},{"url":"http://otro.com/x.png","description":"insegura"}]}"""); val p = Pictures({ "tvly-x" }, s.url, s.url, true); val f = p.find("glaciar"); assertEquals(listOf("Un glaciar"), f.map { it.about }); assertEquals("Bearer tvly-x", s.got[0].headers["authorization"])
            s.say(200, "PNG", "content-type" to "image/png"); assertEquals("PNG", String(p.download(f[0].url)!!)); s.say(200, "<html>", "content-type" to "text/html"); assertNull(p.download(f[0].url))
            s.say(200, """{"query":{"pages":{"1":{"index":1,"title":"File:Glaciar norte.jpg","imageinfo":[{"mime":"image/jpeg","thumburl":"https://upload.wikimedia.org/a.jpg","descriptionurl":"https://commons.wikimedia.org/x"}]}}}}"""); assertEquals("Glaciar norte", Pictures({ "" }, "", s.url, true).find("glaciar").single().about)
        }
        assertFalse(Pictures.public("192.168.0.1")); assertFalse(Pictures.public("127.0.0.1")); assertNull(Pictures({ "" }, "").download("https://10.0.0.1/a.png")); assertNull(Pictures({ "" }, "").download("http://example.com/a.png"))
    }

    // ---- Voces bajadas ----

    private fun tar(name: String, data: ByteArray): ByteArray { val h = ByteArray(512); name.toByteArray().copyInto(h); "%011o".format(data.size).toByteArray().copyInto(h, 124); h[156] = '0'.code.toByte(); return h + data + ByteArray((512 - data.size % 512) % 512) }
    @Test fun nadaSaleDeSuCarpeta() {
        val d = Files.createTempDirectory("v").toFile(); Packs.untar(ByteArrayInputStream(tar("pack/a.txt", "hola".toByteArray()) + ByteArray(1024)), File(d, "x")); assertEquals("hola", File(d, "x/a.txt").readText())
        assertThrows(Exception::class.java) { Packs.untar(ByteArrayInputStream(tar("pack/../../fuera.txt", "x".toByteArray())), File(d, "x")) }; assertFalse(File(d, "fuera.txt").exists()); assertThrows(Exception::class.java) { Packs.untar(ByteArrayInputStream(tar("p/a", ByteArray(900)).copyOf(700)), File(d, "x")) }; d.deleteRecursively()
    }

    /** Con los archivos de verdad, si están a mano: se baja, se compara la huella y queda igual que con tar. */
    @Test fun instalaLosPaquetesReales() {
        val from = System.getenv("VOCES")?.let(::File); assumeTrue(from != null); val s = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> val f = File(from, x.requestURI.path); x.sendResponseHeaders(200, f.length()); x.responseBody.use { o -> f.inputStream().use { it.copyTo(o) } } }; start() }
        val d = Files.createTempDirectory("v").toFile(); val base = "http://127.0.0.1:${s.address.port}"
        try {
            for (id in System.getenv("PACKS").split(",")) { val p = Packs.of(id)!!; var last = 0f; val t = System.nanoTime(); Packs.install(d, p, base, { last = it }); println("$id ${(System.nanoTime() - t) / 1_000_000} ms"); assertEquals(1f, last, 0.01f); assertTrue(Packs.installed(d, p))
                val diff = ProcessBuilder("sh", "-c", "mkdir ${d}/t && tar xjf $from/${p.file}.tar.bz2 -C $d/t --strip-components=1 && rm $d/$id/listo && diff -r $d/t $d/$id && rm -r $d/t").inheritIO().start().waitFor(); assertEquals(0, diff) }
            val bad = Packs.Pack("mx", "", Packs.of("mx")!!.file, 20, "00", "", emptyList(), Packs.Style.LIGHT); assertThrows(Exception::class.java) { Packs.install(d, bad, base) }; assertFalse(Packs.installed(d, bad))
            assertThrows(Exception::class.java) { Packs.install(d, Packs.of("es")!!, base, cancelled = { true }) }; assertFalse(File(d, "es.tmp").exists())
        } finally { s.stop(0); d.deleteRecursively() }
    }

    /** Contra el programa de la compu de verdad, si está andando. */
    @Test fun dePuntaAPunta() {
        val url = System.getenv("EQUIPO_URL"); assumeTrue(url != null); val c = Cloud(url!!, "pub", { Session("A", "r", Long.MAX_VALUE, "u") }, {}); val r = Remote({ c }, { Link.key(System.getenv("EQUIPO_CODIGO")!!) })
        val d = r.devices().single(); println("${d.name} ${d.system} ${d.allows}"); assertTrue(d.online)
        fun go(a: String, v: String = "", x: Int = -1, y: Int = -1, extra: JSONObject.() -> Unit = {}): Outcome { val t = System.nanoTime(); return r.order(d, a, JSONObject().put("dato", v).put("x", x).put("y", y).apply(extra)).also { println("$a «$v» ${(System.nanoTime() - t) / 1_000_000} ms -> ${it.ok} ${it.text.take(300)} ${it.file?.let { f -> f.name + " " + f.bytes.size } ?: ""}") } }
        File(System.getenv("EQUIPO_ORDENES")!!).readText().replace("\\n", "~").split("\n").filter { it.isNotBlank() }.forEach { l -> val p = l.replace("~", "\n").split("|"); val o = go(p[0], p.getOrElse(1) { "" }, p.getOrNull(2)?.toInt() ?: -1, p.getOrNull(3)?.toInt() ?: -1); o.file?.takeIf { it.type.startsWith("image/") }?.let { File(System.getenv("EQUIPO_FOTO")!!).writeBytes(it.bytes) } }
        val g = go("guardar", "nota ñ.txt") { put("archivo", java.util.Base64.getEncoder().encodeToString("hola compu".toByteArray())) }; assertTrue(g.ok); assertEquals("hola compu", String(go("traer", "Descargas/ADA/nota ñ.txt").file!!.bytes))
    }
}
