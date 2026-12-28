package app.ada.movil.core.llm

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Base64

class CloudError(message: String, val login: Boolean = false) : Exception(message)
class Session(val access: String, val refresh: String, val until: Long, val user: String) {
    fun json() = JSONObject().put("a", access).put("r", refresh).put("t", until).put("u", user).toString()
    companion object { fun parse(s: String) = runCatching { JSONObject(s).run { Session(getString("a"), getString("r"), getLong("t"), getString("u")) } }.getOrNull() }
}

/** La copia en Supabase de la persona, por HTTP. Cada fila tiene dueño y las reglas de la base impiden ver las ajenas. */
class Cloud(url: String, private val key: String, private val load: () -> Session?, private val save: (Session?) -> Unit, private val clock: () -> Long = System::currentTimeMillis) {
    private val base = url.trim().trimEnd('/')

    // ---- Cuenta ----

    fun signIn(email: String, password: String) = save(session(call("POST", "/auth/v1/token?grant_type=password", null, JSONObject().put("email", email).put("password", password))))

    /** Devuelve false si falta confirmar el correo antes de entrar. */
    fun signUp(email: String, password: String): Boolean {
        val r = JSONObject(call("POST", "/auth/v1/signup", null, JSONObject().put("email", email).put("password", password)))
        if (!r.has("access_token")) return false
        save(session(r.toString())); return true
    }

    private fun session(raw: String) = JSONObject(raw).run { Session(getString("access_token"), getString("refresh_token"), clock() + optLong("expires_in", 3600) * 1000, getJSONObject("user").getString("id")) }

    @Synchronized private fun current(): Session {
        val s = load() ?: throw CloudError("Entrá con tu correo para guardar la copia.", true)
        if (s.until - clock() > 60_000) return s
        return try {
            session(call("POST", "/auth/v1/token?grant_type=refresh_token", null, JSONObject().put("refresh_token", s.refresh))).also(save)
        } catch (e: CloudError) { if (e.login) save(null); throw e }
    }

    // ---- Datos ----

    fun push(list: List<Msg>) {
        if (list.isEmpty()) return
        val s = current()
        // La primera charla se llama como su dueño, así se reencuentra al reinstalar.
        val rows = JSONArray().apply { list.forEach { m ->
            put(JSONObject().put("id", m.id).put("charla_id", m.chat.ifEmpty { s.user }).put("role", m.role).put("content", m.text).put("tool_calls", if (m.calls.isEmpty()) JSONObject.NULL else Msg.callsToJson(m.calls))
                .put("tool_call_id", m.callId ?: JSONObject.NULL).put("provider_id", m.provider ?: JSONObject.NULL).put("created_at", Instant.ofEpochMilli(m.at).toString()))
        } }
        call("POST", "/rest/v1/mensajes?on_conflict=id", s, rows, "resolution=ignore-duplicates,return=minimal")
    }

    fun pull(max: Int = 3000): List<Msg> {
        val s = current(); val out = ArrayList<Msg>(); var before = ""
        while (out.size < max) {
            val a = JSONArray(call("GET", "/rest/v1/mensajes?select=*&order=created_at.desc&limit=$PAGE" + (if (before.isEmpty()) "" else "&created_at=lt.${enc(before)}"), s))
            for (i in 0 until a.length()) a.getJSONObject(i).let { j ->
                out += Msg(j.getString("role"), if (j.isNull("content")) "" else j.getString("content"), time(j.getString("created_at")), Msg.callsFromJson(j.optJSONArray("tool_calls")),
                    if (j.isNull("tool_call_id")) null else j.getString("tool_call_id"), provider = if (j.isNull("provider_id")) null else j.getString("provider_id"), id = j.getString("id"), chat = j.optString("charla_id").let { if (it == s.user) "" else it })
                before = j.getString("created_at")
            }
            if (a.length() < PAGE) break
        }
        return out.reversed()
    }

    fun summaries(): List<Summary> { val s = current(); return JSONArray(call("GET", "/rest/v1/resumenes?select=charla_id,texto,hasta&limit=500", s)).let { a -> List(a.length()) { i -> a.getJSONObject(i).let { j -> Summary(j.getString("texto"), time(j.getString("hasta")), j.optString("charla_id").let { if (it == s.user) "" else it }) } } } }

    fun summary(x: Summary) { val s = current(); call("POST", "/rest/v1/resumenes?on_conflict=charla_id", s, JSONObject().put("charla_id", x.chat.ifEmpty { s.user }).put("texto", x.text).put("hasta", Instant.ofEpochMilli(x.until).toString()), "resolution=merge-duplicates,return=minimal") }

    fun memories(): List<String> = facts().map { it.second }

    private fun facts(): List<Pair<String, String>> = JSONArray(call("GET", "/rest/v1/memoria?select=id,dato&order=created_at.asc", current())).let { a -> List(a.length()) { i -> a.getJSONObject(i).let { it.getString("id") to it.getString("dato") } } }

    /** Deja en la nube exactamente [now]: agrega lo nuevo y borra lo que la persona hizo olvidar. */
    fun memories(now: List<String>) {
        val there = facts(); val s = current()
        val gone = there.filter { it.second !in now }.map { it.first }
        if (gone.isNotEmpty()) call("DELETE", "/rest/v1/memoria?id=in.(${gone.joinToString(",")})", s, prefer = "return=minimal")
        val fresh = now.filter { d -> there.none { it.second == d } }
        if (fresh.isNotEmpty()) call("POST", "/rest/v1/memoria", s, JSONArray().apply { fresh.forEach { put(JSONObject().put("dato", it)) } }, "return=minimal")
    }

    // ---- Cómo es ADA con esta persona ----

    fun bond(): Pair<String, Long>? = JSONArray(call("GET", "/rest/v1/vinculo?select=texto,cuando&limit=1", current())).optJSONObject(0)?.let { it.getString("texto") to time(it.getString("cuando")) }
    fun habits(): Pair<String, Long>? = JSONArray(call("GET", "/rest/v1/habitos?select=datos,cuando&limit=1", current())).optJSONObject(0)?.let { it.getString("datos") to time(it.getString("cuando")) }
    fun habits(text: String, at: Long) { val s = current(); call("POST", "/rest/v1/habitos?on_conflict=user_id", s, JSONObject().put("user_id", s.user).put("datos", text).put("cuando", Instant.ofEpochMilli(at).toString()), "resolution=merge-duplicates,return=minimal") }
    fun bond(text: String, at: Long) { val s = current(); call("POST", "/rest/v1/vinculo?on_conflict=user_id", s, JSONObject().put("user_id", s.user).put("texto", text).put("cuando", Instant.ofEpochMilli(at).toString()), "resolution=merge-duplicates,return=minimal") }

    // ---- Equipos. Lo que dicen va cifrado: acá solo pasan letras sin sentido. ----

    class Row(val id: String, val data: String, val seen: Long)
    /** La hora de la base, para comparar sin depender del reloj de cada equipo. */
    fun now() = clock() + drift
    @Volatile private var drift = 0L

    fun devices(): List<Row> = JSONArray(call("GET", "/rest/v1/dispositivos?select=id,datos,visto&order=visto.desc&limit=50", current())).let { a -> List(a.length()) { i -> a.getJSONObject(i).let { Row(it.getString("id"), it.getString("datos"), time(it.getString("visto"))) } } }
    fun device(id: String, data: String) { call("POST", "/rest/v1/dispositivos?on_conflict=id", current(), JSONObject().put("id", id).put("datos", data).put("visto", "now"), "resolution=merge-duplicates,return=minimal") }
    /** Avisa que sigue prendido. False: lo sacaron de la lista. */
    fun beat(id: String): Boolean = JSONArray(call("PATCH", "/rest/v1/dispositivos?id=eq.$id&select=id", current(), JSONObject().put("visto", "now"), "return=representation")).length() > 0
    fun forgetDevice(id: String) { call("DELETE", "/rest/v1/dispositivos?id=eq.$id", current(), prefer = "return=minimal") }

    fun order(id: String, to: String, data: String) { call("POST", "/rest/v1/ordenes", current(), JSONObject().put("id", id).put("para", to).put("pedido", data), "return=minimal") }
    fun orders(to: String): List<Pair<String, String>> = JSONArray(call("GET", "/rest/v1/ordenes?select=id,pedido&para=eq.$to&respuesta=is.null&order=created_at.asc&limit=5", current())).let { a -> List(a.length()) { i -> a.getJSONObject(i).let { it.getString("id") to it.getString("pedido") } } }
    fun answer(id: String, data: String) { call("PATCH", "/rest/v1/ordenes?id=eq.$id", current(), JSONObject().put("respuesta", data), "return=minimal") }
    fun answered(id: String): String? = JSONArray(call("GET", "/rest/v1/ordenes?select=respuesta&id=eq.$id&respuesta=not.is.null", current())).optJSONObject(0)?.getString("respuesta")
    fun forgetOrder(id: String) { call("DELETE", "/rest/v1/ordenes?id=eq.$id", current(), prefer = "return=minimal") }

    // ---- El puente con Duet. Acá ADA solo lee, marca lo que contó y deja pedidos. ----

    fun news() = JSONArray(call("GET", "/rest/v1/avisos_duet?select=*&or=(visto.is.null,tipo.eq.tarea)&order=actualizado.desc&limit=100", current()))
    /** Si Duet lo cambió mientras tanto, no marca: lo nuevo todavía no se contó. */
    fun mark(id: String, stamp: String, what: String) { call("PATCH", "/rest/v1/avisos_duet?id=eq.${enc(id)}&actualizado=eq.${enc(stamp)}", current(), JSONObject().put(what, Instant.ofEpochMilli(now()).toString()), "return=minimal") }
    fun toDuet(text: String, reply: String?) { call("POST", "/rest/v1/para_duet", current(), JSONObject().put("texto", text).put("en_respuesta_a", reply ?: JSONObject.NULL), "return=minimal") }
    fun sentToDuet() = JSONArray(call("GET", "/rest/v1/para_duet?select=texto,creado,estado,respuesta&order=creado.desc&limit=20", current()))
    fun claim(): Boolean { val s = current(); call("POST", "/rest/v1/ada_dueno?on_conflict=unico", s, JSONObject().put("user_id", s.user), "resolution=ignore-duplicates,return=minimal")
        return JSONArray(call("GET", "/rest/v1/ada_dueno?select=user_id&limit=1", s)).length() > 0 }

    /** Borra una sola charla. */
    fun drop(chat: String) { val s = current(); listOf("mensajes", "resumenes").forEach { call("DELETE", "/rest/v1/$it?charla_id=eq.${enc(chat.ifEmpty { s.user })}", s, prefer = "return=minimal") } }

    /** Borra todas las charlas guardadas. */
    fun wipe() { val s = current(); listOf("mensajes", "resumenes").forEach { call("DELETE", "/rest/v1/$it?user_id=eq.${s.user}", s, prefer = "return=minimal") } }

    // ---- HTTP ----

    private fun call(method: String, path: String, s: Session?, body: Any? = null, prefer: String? = null): String {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            patch(c, method); c.connectTimeout = 8000; c.readTimeout = 20000; c.instanceFollowRedirects = false
            c.setRequestProperty("apikey", key); c.setRequestProperty("content-type", "application/json")
            s?.let { c.setRequestProperty("authorization", "Bearer ${it.access}") }; prefer?.let { c.setRequestProperty("prefer", it) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toString().toByteArray()) } }
            val code = c.responseCode
            c.date.let { if (it > 0) drift = it - clock() }
            if (code in 200..299) return c.inputStream.use { it.readBytes().decodeToString() }
            throw error(code, c.errorStream?.use { it.readBytes().decodeToString() } ?: "", s != null)
        } catch (e: IOException) {
            throw CloudError("No pude conectarme a tu base. Si pasó una semana sin uso, Supabase la pausa: se reanuda desde su página.")
        } finally { c.disconnect() }
    }

    /** Android acepta PATCH; el Java de las pruebas no, y PostgREST no entiende el rodeo habitual. */
    private fun patch(c: HttpURLConnection, m: String) = try { c.requestMethod = m } catch (e: java.net.ProtocolException) { c.requestMethod = "POST"; c.setRequestProperty("x-http-method-override", m) }

    private fun error(code: Int, body: String, data: Boolean): CloudError {
        val j = runCatching { JSONObject(body) }.getOrNull(); val what = j?.optString("error_code").orEmpty().ifEmpty { j?.optString("code").orEmpty() }
        return when {
            what == "invalid_credentials" -> CloudError("El correo o la contraseña no coinciden.", true)
            what == "email_not_confirmed" -> CloudError("Falta confirmar el correo: abrí el mensaje que te mandó Supabase.", true)
            what == "user_already_exists" || what == "email_exists" -> CloudError("Ese correo ya tiene cuenta: tocá Entrar.")
            what == "weak_password" -> CloudError("La contraseña es muy débil. Probá una más larga.")
            what == "signup_disabled" -> CloudError("Las cuentas nuevas están desactivadas en tu proyecto.")
            what.startsWith("refresh_token") || what == "session_not_found" || what == "bad_jwt" -> CloudError("Se venció el ingreso. Entrá de nuevo.", true)
            what == "42P01" || what == "PGRST205" -> CloudError("Faltan las tablas de la copia: hay que correr una vez schema.sql en tu Supabase. Lo copiás desde Ajustes, en Copia en la nube.")
            what == "42501" -> CloudError("La base no da permiso: volvé a correr schema.sql.")
            code == 401 -> if (data) CloudError("Se venció el ingreso. Entrá de nuevo.", true) else CloudError("La clave pública no es válida.")
            code == 540 -> CloudError("Tu proyecto de Supabase está pausado. Se reanuda desde su página.")
            code == 429 -> CloudError("Demasiados intentos. Esperá un rato.")
            else -> CloudError("Supabase contestó con un error ($code).")
        }
    }

    companion object {
        private const val PAGE = 500
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun time(s: String) = OffsetDateTime.parse(s).toInstant().toEpochMilli()

        /** Qué tienen de malo los datos pegados, o null si sirven. La clave secreta saltea las reglas: nunca va en un teléfono. */
        fun problem(url: String, key: String): String? = when {
            !Regex("https://[a-z0-9.-]+(:\\d+)?/?").matches(url.trim()) -> "La dirección tiene que ser como https://abcd.supabase.co"
            key.startsWith("sb_secret_") || role(key) == "service_role" -> "Esa es la clave secreta y no se puede usar acá. Copiá la pública (publishable o anon)."
            key.isBlank() -> "Falta la clave pública."
            else -> null
        }
        private fun role(jwt: String) = runCatching { JSONObject(String(Base64.getUrlDecoder().decode(jwt.split(".")[1]))).optString("role") }.getOrNull()
    }
}
