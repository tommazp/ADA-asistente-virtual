package app.ada.movil.core

import app.ada.movil.core.llm.*
import com.sun.net.httpserver.HttpServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.time.Instant

/** El puente con Duet contra una base de mentira, la copia cifrada, el clima y los temas. */
class PuenteTest {
    private val asked = ArrayList<String>(); private var answer: (String, String, String) -> Pair<Int, String> = { _, _, _ -> 200 to "[]" }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> val body = x.requestBody.readBytes().decodeToString(); val m = x.requestHeaders.getFirst("X-HTTP-Method-Override") ?: x.requestMethod
        val line = "$m ${x.requestURI}"; synchronized(asked) { asked += "$line $body" }; val (c, t) = if ("/auth/" in line) 200 to """{"access_token":"A","refresh_token":"R","expires_in":3600,"user":{"id":"u1"}}""" else answer(m, x.requestURI.path, body)
        val b = t.toByteArray(); x.sendResponseHeaders(c, if (b.isEmpty()) -1 else b.size.toLong()); x.responseBody.use { if (b.isNotEmpty()) it.write(b) } }; start() }
    @After fun end() = server.stop(0)
    private val base = "http://127.0.0.1:${server.address.port}"
    private var now = 1_800_000_000_000L
    private fun bridge(session: Session? = Session("A", "R", now + 3_600_000, "u1")): Bridge { var s = session; val c = Cloud(base, "pub", { s }, { s = it }) { now }; return Bridge({ c }) { now } }
    private fun row(id: String, vararg f: Pair<String, Any?>) = JSONObject(mapOf("id" to id, "clave" to id, "titulo" to "T$id", "texto" to "Algo $id.", "actualizado" to "2026-06-01T10:00:00+00:00", *f))

    @Test fun leeYMarcaSoloLoQueLeyo() {
        answer = { m, _, _ -> if (m == "GET") 200 to JSONArray(listOf(row("1", "prioridad" to 2), row("2"))).toString() else 204 to "" }
        val b = bridge(); val l = b.read(); assertEquals(2, l.size); b.told(l[0]); val p = asked.last(); assertTrue(p, p.startsWith("PATCH /rest/v1/avisos_duet?id=eq.1&actualizado=eq.2026-06-01T10%3A00%3A00%2B00%3A00")); assertTrue(p, "\"anunciado\"" in p)
        assertTrue(asked.none { "service_role" in it })
    }
    @Test fun mandaElPedidoConSuRespuesta() {
        answer = { _, _, _ -> 201 to "" }; bridge().send("Reservá el hotel", "a1"); val p = asked.last(); assertTrue(p.startsWith("POST /rest/v1/para_duet")); val j = JSONObject(p.substring(p.indexOf('{'))); assertEquals("Reservá el hotel", j.getString("texto")); assertEquals("a1", j.getString("en_respuesta_a"))
    }
    @Test fun sinTablasEsperaYNoInsiste() {
        answer = { _, _, _ -> 404 to """{"code":"PGRST205","message":"Could not find the table 'public.avisos_duet' in the schema cache"}""" }
        val b = bridge(); val e = assertThrows(CloudError::class.java) { b.read() }; assertTrue(e.message, "schema.sql" in e.message!!); assertTrue(b.waiting()); now += 5 * 3_600_000L; assertTrue(b.waiting()); now += 2 * 3_600_000L; assertFalse(b.waiting())
    }
    @Test fun sesionVencidaPideEntrarDeNuevo() {
        answer = { _, _, _ -> 401 to """{"message":"JWT expired"}""" }; val b = bridge(); val e = assertThrows(CloudError::class.java) { b.read() }; assertTrue(e.login); assertTrue(b.waiting()); b.retry(); assertFalse(b.waiting())
    }
    @Test fun laBaseEsDeUnaSolaCuenta() { answer = { m, _, _ -> if (m == "GET") 200 to "[]" else 201 to "" }; assertFalse(bridge().own()); answer = { m, _, _ -> if (m == "GET") 200 to """[{"user_id":"u1"}]""" else 201 to "" }; assertTrue(bridge().own()) }

    @Test fun copiaCifrada() {
        val t = "Hola ñandú ".repeat(5000); val b = Vault.close(t, "clave larga"); assertEquals(t, Vault.open(b, "clave larga")); assertTrue(b.size < t.length); assertFalse(b.contentEquals(Vault.close(t, "clave larga")))
        assertThrows(IllegalArgumentException::class.java) { Vault.open(b, "otra clave") }; b[b.size - 3] = (b[b.size - 3] + 1).toByte(); assertThrows(IllegalArgumentException::class.java) { Vault.open(b, "clave larga") }; assertThrows(IllegalArgumentException::class.java) { Vault.open("nada".toByteArray(), "x") }
    }
    @Test fun horasQueCruzanLaMedianoche() { val h = Hours; assertTrue(h.inside(1380, 540, 0)); assertTrue(h.inside(1380, 540, 1380)); assertFalse(h.inside(1380, 540, 540)); assertFalse(h.inside(1380, 540, 720)); assertTrue(h.inside(60, 120, 90)); assertFalse(h.inside(60, 60, 60)) }
    @Test fun recuerdosPorTema() { assertEquals("Gente", Topics.of("Su hermana se llama Ana")); assertEquals("Salud", Topics.of("Es alérgico al maní")); assertEquals("Otras cosas", Topics.of("Vive en un quinto piso")); assertEquals("Otras cosas", Topics.group(listOf("Vive en un quinto piso", "Su mamá cumple en mayo")).last().first) }
    @Test fun clima() {
        answer = { _, p, _ -> if ("search" in p) 200 to """{"results":[{"name":"Rosario","admin1":"Santa Fe","latitude":-32.9,"longitude":-60.6}]}""" else 200 to """{"current":{"temperature_2m":21.6,"weather_code":2},"daily":{"temperature_2m_max":[27.2,19.0],"temperature_2m_min":[14.1,11.0],"precipitation_probability_max":[10,80],"weather_code":[2,61]}}""" }
        var at = ""; val w = Weather({ at }, base) { now }; assertFalse(w.ready()); at = w.find("Rosario")!!; assertTrue(at, at.startsWith("Rosario")); assertEquals("Hace 22 grados y el día viene algo nublado, con 14 de mínima y 27 de máxima.", w.said(0)); assertTrue(w.said(1), "80 por ciento" in w.said(1)); assertEquals(1, asked.count { "forecast" in it })
    }

    /** A las diez de la noche no cuenta la lluvia que ya pasó. */
    @Test fun laLluviaEsLaQueFalta() {
        fun j(now: String, hourly: Boolean) = org.json.JSONObject("""{"current":{"time":"$now","temperature_2m":21},"daily":{"temperature_2m_max":[27,26],"temperature_2m_min":[19,16],"precipitation_probability_max":[96,10],"weather_code":[95,0]}}""").apply { if (hourly) put("hourly", org.json.JSONObject().put("precipitation_probability", org.json.JSONArray((0 until 48).map { if (it < 20) 96 else 5 }))) }
        org.junit.Assert.assertEquals(listOf(5, 10), app.ada.movil.core.llm.Weather.parse(j("2026-12-26T22:00", true)).map { it.rain })
        org.junit.Assert.assertEquals(96, app.ada.movil.core.llm.Weather.parse(j("2026-12-26T09:00", true))[0].rain)
        org.junit.Assert.assertEquals("sin datos por hora, el del día", 96, app.ada.movil.core.llm.Weather.parse(j("2026-12-26T22:00", false))[0].rain)
    }
}
