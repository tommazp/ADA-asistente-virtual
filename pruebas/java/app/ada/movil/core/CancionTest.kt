package app.ada.movil.core

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList

class CancionTest {
    private val got = CopyOnWriteArrayList<String>(); private var audd = """{"status":"success","result":null}"""; private var acr = """{"status":{"code":1001}}"""; private var heard: String? = null
    private val letra = "Ella durmió al calor de las masas y yo desperté queriendo soñarla algún tiempo atrás pensé en escribirle"
    private fun d(t: String, a: String, r: Int, al: String = "Disco") = """{"title":"$t","title_short":"$t","rank":$r,"artist":{"name":"$a"},"album":{"title":"$al","cover_medium":"https://cdn-images.dzcdn.net/x.jpg"}}"""
    private val catalog = listOf(d("De Música Ligera", "Soda Stereo", 640000), d("De Música Ligera", "Coldplay", 340000), d("De Musica Ligera (Karaoke)", "Karaoke Star", 900000), d("Persiana Americana", "Soda Stereo", 600000), d("Hola", "Uno", 500), d("Hola", "Otro", 90000))
    private val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = java.util.concurrent.Executors.newCachedThreadPool()
        createContext("/") { x -> val raw = x.requestBody.readBytes().toString(Charsets.ISO_8859_1); val q = URLDecoder.decode(x.requestURI.rawQuery.orEmpty(), "UTF-8"); got += "${x.requestURI.path} $q $raw"
            val r = when { x.requestURI.path.startsWith("/audd") -> audd; x.requestURI.path.startsWith("/acr") -> acr
                x.requestURI.path.startsWith("/deezer") -> { val w = Tune.plain(q.substringAfter("q=").replace("artist:", "").replace("track:", "")).split(' '); "{\"data\":[" + catalog.filter { c -> w.all { it in Tune.plain(c) } }.joinToString(",") + "]}" }
                else -> if ("igera" in q && ("Soda" in q || "Coldplay" in q)) "[{\"artistName\":\"${if ("Soda" in q) "Soda Stereo" else "Coldplay"}\",\"plainLyrics\":\"$letra\"}]" else if ("Otro" in q) "[{\"artistName\":\"Otro\",\"plainLyrics\":\"una letra que no tiene nada que ver con ninguna de las demás\"}]" else if ("Uno" in q) "[{\"artistName\":\"Uno\",\"plainLyrics\":\"buenos días señora cómo le va por acá en este barrio tranquilo\"}]" else "[]" }
            val b = r.toByteArray(); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) } }
        start() }
    private val base = "http://127.0.0.1:${s.address.port}"
    private fun tune(k: Tune.Acr? = null) = Tune({ "" }, { k }, { _, _ -> heard }, "$base/audd", "$base/acr", "$base/deezer", "$base/letras")
    @After fun out() { s.stop(0) }

    @Test fun exacta() {
        audd = """{"status":"success","result":{"artist":"Soda Stereo","title":"De Música Ligera (Remasterizado 2007)"}}"""
        val t = tune().hear(Tune.wav(ShortArray(100)), false); assertEquals(Tuned.How.EXACT, t.how)
        assertEquals(listOf("Soda Stereo", "Coldplay"), t.songs.map { it.artist }); assertEquals("Otra versión", t.songs[1].note)
        assertEquals("Es De Música Ligera, de Soda Stereo. También la grabó Coldplay. ¿La pongo?", Tune.told(t, false))
        assertTrue(got.any { "name=\"api_token\"\r\n\r\ntest\r\n" in it && "RIFF" in it })
    }
    @Test fun porLaLetra() {
        heard = "```json\n{\"tipo\":\"canto\",\"letra\":\"ella durmió al calor de las masas\",\"canciones\":[{\"titulo\":\"Persiana Americana\",\"artista\":\"Soda Stereo\"},{\"titulo\":\"De música ligera\",\"artista\":\"Soda Stereo\"},{\"titulo\":\"Inventada\",\"artista\":\"Nadie\"}]}\n```"
        val t = tune().hear(ByteArray(10), true); assertEquals(Tuned.How.LYRICS, t.how); assertEquals(listOf("Soda Stereo", "Coldplay"), t.songs.map { it.artist })
        // Si la canta la persona, no gasta un reconocimiento de grabaciones.
        assertTrue(got.none { it.startsWith("/audd") })
        val n = tune().named("Persiana Americana - Soda Stereo; Inventada - Nadie", ""); assertEquals(Tuned.How.GUESS, n.how); assertEquals(1, n.songs.size)
        assertTrue(Tune.told(n, false).startsWith("No estoy segura"))
    }
    @Test fun mismoTituloOtraCancion() { assertEquals(emptyList<Song>(), tune().versions(Song("Hola", "Uno"))) }
    @Test fun tarareo() {
        acr = """{"status":{"code":0},"metadata":{"humming":[{"title":"Persiana Americana","artists":[{"name":"Soda Stereo"}],"score":0.88,"external_metadata":{"youtube":{"vid":"abcdefghijk"}}},{"title":"Hola","artists":[{"name":"Uno"}],"score":"0.40"}]}}"""
        val t = tune(Tune.Acr("h", "k", "s")).hear(ByteArray(10), true); assertEquals(Tuned.How.HUM, t.how); assertEquals("Persiana Americana", t.songs.single().title); assertEquals("abcdefghijk", t.songs[0].video)
        val r = got.first { it.startsWith("/acr") }; assertTrue("/v1/identify" in r && "name=\"signature\"" in r); assertFalse("\r\n\r\ns\r\n" in r)
    }
    @Test fun loQueNoAnda() {
        assertEquals(Tuned.Trouble.DEAF, tune().hear(ByteArray(10), true).trouble)
        audd = """{"status":"error","error":{"error_code":901,"error_message":"x"}}"""; val t = tune().hear(ByteArray(10), false); assertEquals(Tuned.Trouble.LIMIT, t.trouble); assertTrue("letra" in Tune.told(t, false))
        heard = """{"tipo":"nada","letra":"","canciones":[]}"""; assertEquals(Tuned.How.QUIET, tune().hear(ByteArray(10), false).how)
        heard = "no sé"; assertEquals(Tuned.How.NONE, tune().hear(ByteArray(10), true).how)
        audd = """{"status":"error","error":{"error_code":900}}"""; assertTrue("válida" in tune().testAudd("x"))
    }
    @Test fun pedidos() {
        for (x in listOf("¿Qué canción es esta?", "ADA, qué tema es este", "¿cómo se llama esta canción?", "qué está sonando", "qué canción está sonando", "reconocé esta canción", "¿quién canta esto?", "¿de quién es este tema?", "decime qué canción es esa", "shazameá esto", "¿Cuál es esta canción?", "escuchá esta canción y decime cuál es")) assertEquals(x, false, Tune.parse(x))
        for (x in listOf("te tarareo una canción", "te voy a cantar un pedazo", "adiviná qué canción tarareo", "te canto una canción y me decís cuál es", "quiero tararearte algo", "a ver si adivinás esta canción que te tarareo", "te silbo un tema")) assertEquals(x, true, Tune.parse(x))
        for (x in listOf("poné música", "poné una canción de Soda", "¿qué canción me recomendás?", "escuchá", "de quién es esto", "cantame una canción", "qué canción dice ella durmió al calor de las masas", "contame un tema", "¿qué es esto?", "¿qué música te gusta?", "qué es la música", "me gusta esta canción", "¿cuál es tu canción favorita?", "quiero escuchar música", "vos cantás?", "quién canta De Música Ligera")) assertNull(x, Tune.parse(x))
        assertTrue(Tune.hinted("te canto algo")); assertFalse(Tune.hinted("leeme el correo"))
    }
    @Test fun seguir() {
        fun f(t: String, n: Int = 3, fresh: Boolean = false) = Tune.follow(t, n, fresh)?.let { "${it.what} ${it.which}" }
        assertEquals("PLAY 0", f("ponela")); assertEquals("PLAY 1", f("poné la segunda")); assertEquals("PLAY 2", f("la tercera")); assertEquals("PLAY 2", f("la última")); assertEquals("SAVE 0", f("guardala")); assertEquals("SAVE 1", f("guardá la segunda"))
        assertEquals("ABOUT 1", f("contame de la segunda")); assertEquals("ABOUT 0", f("contame algo", fresh = true)); assertEquals("PLAY 0", f("dale", fresh = true)); assertEquals("PLAY 0", f("ponela en YouTube Music"))
        assertNull(f("dale")); assertNull(f("la cuarta")); assertNull(f("poné música")); assertNull(f("poné")); assertNull(f("guardá")); assertNull(f("poné otra cosa")); assertNull(f("ponela", 0)); assertNull(f("contame algo"))
    }
    @Test fun idaYVuelta() {
        val x = Song("A|b\nc", "D", "https://cdn-images.dzcdn.net/a.jpg", "E", 5, "Otra versión"); val y = Song.of(x.ref())!!; assertEquals("A/b c", y.title); assertEquals("D", y.artist); assertFalse('\n' in x.ref())
        assertTrue(Attach.isRef(x.ref())); assertFalse(Attach.isFile(x.ref())); assertTrue(Card.of(listOf(x.ref()), emptyList(), null, "", false, "", emptyList()).single() is Card.Tunes)
        assertFalse(Tune.pictured("https://malo.com/a.jpg")); assertFalse(Tune.pictured("https://dzcdn.net.malo.com/a.jpg")); assertTrue(Tune.pictured("https://cdn-images.dzcdn.net/a.jpg"))
        assertEquals("de musica ligera", Tune.base("De Música Ligera - Remasterizado 2007")); assertEquals("1999", Tune.base("1999")); assertEquals("a su manera", Tune.base("A Su Manera (En Vivo) feat. Alguien"))
        assertFalse(Tune.loud(ShortArray(160000))); assertTrue(Tune.loud(ShortArray(160000) { if (it % 40 < 20) 2000 else -2000 }))
        assertEquals("audd", Setup.parse("conectar AudD")?.connect); assertEquals("acrcloud", Setup.parse("conectá ACRCloud")?.connect); assertEquals("gemini", Setup.parse("conectar Gemini")?.connect)
    }
}
