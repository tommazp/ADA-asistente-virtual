package app.ada.movil

import app.ada.movil.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** Las otras apps conectadas por MCP y el correo. Las claves y los permisos quedan cifrados; de lo que viaja no se anota nada. */
class Apps(private val store: Store) {
    /** [key]: una clave pegada a mano; si no, el permiso que dio la persona en la página de la app. */
    class App(val id: String, val label: String, val url: String, val key: String = "", val permit: Permit? = null, val tools: List<McpTool> = emptyList()) {
        fun json(): JSONObject = JSONObject().put("id", id).put("label", label).put("url", url).put("key", key).put("permit", permit?.json()).put("tools", JSONArray(tools.map { it.json() }))
        fun with(permit: Permit? = this.permit, tools: List<McpTool> = this.tools) = App(id, label, url, key, permit, tools)
        companion object { fun of(j: JSONObject) = App(j.getString("id"), j.getString("label"), j.getString("url"), j.optString("key"), j.optJSONObject("permit")?.let(Permit::of), j.optJSONArray("tools")?.objects()?.map(McpTool::of).orEmpty()) }
    }
    private val local get() = store.testServer != null
    @Volatile private var kept: List<App>? = null
    private val lines = java.util.concurrent.ConcurrentHashMap<String, Mcp>()

    val all: List<App> get() = kept ?: runCatching { JSONArray(store.apps.ifEmpty { "[]" }).objects().map(App::of) }.getOrDefault(emptyList()).also { kept = it }
    fun get(id: String) = all.firstOrNull { it.id == id }
    @Synchronized private fun save(a: App) { val l = all; put(if (l.any { it.id == a.id }) l.map { if (it.id == a.id) a else it } else l + a) }
    private fun put(l: List<App>) { kept = l; store.apps = if (l.isEmpty()) "" else JSONArray(l.map { it.json() }).toString() }
    @Synchronized fun remove(id: String) { lines.remove(id); put(all.filter { it.id != id }) }

    /** Lo que pasó al querer conectar: listo, o la página donde la persona da el permiso. */
    class Step(val ok: Boolean, val said: String, val page: String? = null)

    /** Tarda: va fuera del hilo de la pantalla. */
    fun connect(id: String, label: String, url: String, key: String = ""): Step = try {
        if (!Net.safe(url, local)) Step(false, "La dirección tiene que empezar con https.")
        else if (key.isNotEmpty()) ready(App(id, label, url, key))
        else { val p = Permit.begin(url, local); if (p == null) ready(App(id, label, url)) else { store.appPending = App(id, label, url, permit = p.first).json().toString(); Step(true, "Dame el permiso en la página que se abrió. Al terminar, volvés acá.", p.second) } }
    } catch (e: Exception) { Step(false, e.said()) }

    /** El navegador volvió con la respuesta. */
    fun back(uri: String): Step = try {
        val a = App.of(JSONObject(store.appPending.ifEmpty { throw McpError("No había ninguna conexión empezada.") })); val p = a.permit!!.finish(uri, local); store.appPending = ""; ready(a.with(p))
    } catch (e: Exception) { Step(false, e.said()) }

    private fun ready(a: App): Step { val m = line(a) { it }; val t = try { m.tools() } catch (e: McpError) { return Step(false, if (e.auth) "${a.label} no aceptó la clave, así que no la guardé." else e.said()) }
        if (t.isEmpty()) return Step(false, "${a.label} contestó, pero no ofrece nada para usar."); lines[a.id] = m; save(a.with(tools = t)); return Step(true, "Listo, conecté ${a.label}. Puedo hacer ${t.size} ${if (t.size == 1) "cosa" else "cosas"} ahí.") }
    private fun Throwable.said() = if (this is McpError || this is MailError) message!! else "No me pude conectar. Probá de nuevo."

    /** Por GitHub se piden solo las partes que sirven hablando. */
    private fun line(a: App, now: (App) -> App) = Mcp(real(a.url), if (a.id == "github") mapOf("X-MCP-Toolsets" to "context,repos,issues,pull_requests,actions,users") else emptyMap(), local) { val x = now(a); x.key.ifEmpty { x.permit?.token.orEmpty() } }
    private fun real(u: String) = store.testServer?.let { t -> if (u.startsWith(t)) u else "$t/mcp" } ?: u
    @Synchronized private fun fresh(id: String, force: Boolean = false): App { val a = get(id)!!; val p = a.permit ?: return a; if (p.refresh.isEmpty() || !force && !p.stale()) return a; return a.with(permit = p.renew(local)).also { save(it) } }
    private fun line(id: String) = lines.getOrPut(id) { line(get(id)!!) { get(id) ?: it } }

    fun test(id: String): String? = try { fresh(id); val t = line(id).tools(); save(get(id)!!.with(tools = t)); null } catch (e: Exception) { e.said() }

    fun call(a: App, tool: String, args: JSONObject): String { fresh(a.id)
        return try { line(a.id).call(tool, args) } catch (e: McpError) { if (!e.auth || a.permit?.refresh.isNullOrEmpty()) throw if (e.auth) McpError("Hay que volver a conectar ${a.label} en Conexiones.") else e
            // El permiso venció antes de lo que decía: se renueva una sola vez.
            fresh(a.id, true); line(a.id).call(tool, args) } }

    /** Para que la IA sepa qué hay, sin gastar de más: los nombres y los datos de cada cosa. */
    fun brief(): String { val l = all; val most = 3600 / maxOf(1, l.size)
        return l.joinToString(" ") { a -> val s = StringBuilder(); var n = 0; for (t in a.tools.sortedBy { !it.reads }) { if (s.length + t.line.length > most) break; s.append(if (n++ == 0) "" else "; ").append(t.line) }; "${a.label}: $s" + (if (n < a.tools.size) "; y ${a.tools.size - n} más, que se ven con ver_conexion" else "") + "." } }
    fun named(n: String) = all.firstOrNull { it.label.equals(n.trim(), true) } ?: all.firstOrNull { val x = Wake.plain(it.label); val y = Wake.plain(n).trim(); y.isNotEmpty() && (x in y || y in x) }

    // ---- Correo ----

    fun mail(): Mail? = store.mail.split('\n').takeIf { it.size == 2 }?.let { mail(it[0], it[1]) }
    private fun mail(user: String, pass: String) = store.testMail?.let { (i, s) -> Mail(user, pass) { _, p -> java.net.Socket("127.0.0.1", if (p == 993) i else s) } } ?: Mail(user, pass)
    fun mail(user: String, pass: String, keep: Boolean): Step = try { mail(user.trim(), pass).test(); if (keep) store.mail = "${user.trim()}\n$pass"; Step(true, "Listo, conecté tu correo.") } catch (e: Exception) { Step(false, e.said()) }

    companion object {
        /** El nombre con que queda una app agregada a mano. */
        fun id(url: String) = "mcp:" + url.trim().lowercase()
        fun name(url: String) = runCatching { URI(url.trim()).host.removePrefix("www.").removePrefix("mcp.").substringBeforeLast('.').substringAfterLast('.').replaceFirstChar { it.uppercase() } }.getOrNull().orEmpty().ifEmpty { "Mi app" }
    }
}
