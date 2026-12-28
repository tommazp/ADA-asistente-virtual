package app.ada.movil.core

import app.ada.movil.core.llm.*
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class CloudTest {
    private val s = FakeServer(); @After fun stop() = s.close()
    private var now = 1_766_500_000_000L; private var session: Session? = null
    private val cloud = Cloud(s.url + "/", "sb_publishable_x", { session }, { session = it }, { now })
    private val u = "00000000-0000-0000-0000-00000000000a"
    private fun login(a: String) = """{"access_token":"$a","refresh_token":"r$a","expires_in":3600,"user":{"id":"$u"}}"""

    @Test fun entraRenuevaYGuarda() {
        s.say(200, login("A")); cloud.signIn("x@y.z", "p"); assertEquals("/auth/v1/token?grant_type=password", s.got[0].path); assertEquals("sb_publishable_x", s.got[0].headers["apikey"])
        assertEquals("rA", Session.parse(session!!.json())!!.refresh)
        now += 3_590_000; s.say(200, login("B")); s.say(201, "")
        val m = Msg("assistant", "Dale", 1_766_500_000_123, listOf(Call("1", "linterna", "{}", """{"google":{}}""")), provider = "gemini|g"); cloud.push(listOf(m, Msg("tool", "Hecho", 1_766_500_000_124, callId = "1")))
        assertTrue("rA" in s.got[1].raw); assertEquals("Bearer B", s.got[2].headers["authorization"]); assertTrue("ignore-duplicates" in s.got[2].headers["prefer"]!!)
        val rows = JSONArray(s.got[2].raw); assertEquals(u, rows.getJSONObject(0).getString("charla_id")); assertEquals("2025-12-23T14:26:40.123Z", rows.getJSONObject(0).getString("created_at")); assertFalse("cada fila la firma la base", rows.getJSONObject(0).has("user_id"))
        // Postgres devuelve la fecha con otro formato; tiene que volver igual.
        rows.getJSONObject(0).put("created_at", "2025-12-23T14:26:40.123+00:00"); rows.getJSONObject(1).put("created_at", "2025-12-23T14:26:40.124+00:00")
        s.say(200, JSONArray().put(rows.get(1)).put(rows.get(0)).toString()); val back = cloud.pull()
        assertEquals(listOf(m.id, "tool"), listOf(back[0].id, back[1].role)); assertEquals(m.at, back[0].at); assertEquals("""{"google":{}}""", back[0].calls[0].extra); assertEquals("1", back[1].callId); assertNull(back[1].provider)
    }

    @Test fun memoriaIgualQueEnElTelefono() {
        session = Session("A", "r", now + 9_000_000, u)
        s.say(200, """[{"id":"i1","dato":"vieja"},{"id":"i2","dato":"queda"}]"""); s.say(204, "").also { s.answers.removeLast(); s.say(200, "") }; s.say(201, "")
        cloud.memories(listOf("queda", "nueva")); assertEquals("DELETE de la que olvidó", "/rest/v1/memoria?id=in.(i1)", s.got[1].path); assertEquals("""[{"dato":"nueva"}]""", s.got[2].raw)
    }

    @Test fun erroresClaros() {
        s.say(400, """{"error_code":"invalid_credentials"}"""); assertTrue(assertThrows(CloudError::class.java) { cloud.signIn("a", "b") }.login)
        session = Session("A", "r", now + 9_000_000, u); s.say(404, """{"code":"PGRST205"}"""); assertTrue("schema.sql" in assertThrows(CloudError::class.java) { cloud.pull() }.message!!)
        session = Session("A", "r", 0, u); s.say(400, """{"error_code":"refresh_token_not_found"}"""); assertThrows(CloudError::class.java) { cloud.pull() }; assertNull(session)
        s.say(200, """{"id":"$u"}"""); assertFalse("falta confirmar el correo", cloud.signUp("a", "b"))
        val secret = "h." + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("""{"role":"service_role"}""".toByteArray()) + ".f"
        listOf("sb_secret_x", secret).forEach { assertTrue("secreta" in Cloud.problem("https://a.supabase.co", it)!!) }
        assertNull(Cloud.problem("https://a.supabase.co/", "sb_publishable_x")); assertNotNull(Cloud.problem("http://a.supabase.co", "x"))
    }
}
