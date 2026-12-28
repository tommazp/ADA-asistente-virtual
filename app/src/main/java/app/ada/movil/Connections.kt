package app.ada.movil

import android.content.Context
import app.ada.movil.core.Routine
import app.ada.movil.core.Setup
import app.ada.movil.core.To
import app.ada.movil.core.llm.Kind
import app.ada.movil.core.llm.Router
import app.ada.movil.core.llm.Specs

/** Todo lo que se le puede conectar a ADA, en un solo lugar: qué falta, cómo se consigue, guardar, probar y sacar. */
class Connections(private val c: Context, private val store: Store, private val mind: Mind) {
    class Info(val id: String, val what: String, val steps: List<Pair<String, String>>, val hint: String = "Pegá la clave acá")
    enum class How { MCP, MAIL, KEY, ROUTINE, SETTINGS, APP }

    private fun ai(id: String) = Specs.all.any { it.id == id }
    fun how(id: String) = when (id) { "supabase" -> How.SETTINGS; "chamigo" -> How.APP; "code" -> How.ROUTINE; "correo" -> How.MAIL; in Setup.KNOWN.map { it.id } -> How.MCP; else -> How.KEY }

    fun info(id: String): Info = when (id) {
        "youtube" -> Info(id, "Para que la música y los videos arranquen solos. Es gratis y alcanza para unas 100 búsquedas por día.", listOf("Activar la API de YouTube" to "https://console.cloud.google.com/apis/library/youtube.googleapis.com", "Crear la clave" to "https://console.cloud.google.com/apis/credentials"))
        "tavily" -> Info(id, "Para buscar noticias, precios y resultados en internet. Son 1.000 búsquedas gratis por mes.", listOf("Crear la clave en Tavily" to "https://app.tavily.com/home"))
        "elevenlabs" -> Info(id, "Para que hable con una voz única, creada desde Voces. El plan gratis alcanza para unos minutos por mes; cuando se terminan, sigo con la voz bajada.", listOf("Crear la clave en ElevenLabs" to "https://elevenlabs.io/app/settings/api-keys"))
        "audd" -> Info(id, "Reconoce la canción que está sonando. Sin clave ya anda, unas 10 veces por día. Con tu cuenta son 300 gratis en 14 días y después es pago, desde 5 dólares por mes.", listOf("Crear la clave en AudD" to "https://dashboard.audd.io/"))
        "acrcloud" -> Info(id, "Compara la melodía, así que reconoce mucho mejor lo que tarareás y las versiones. Son 14 días de prueba gratis y después es pago. Al crear el proyecto elegí «Audio & Video Recognition», «Recorded Audio» y la opción que incluye «Cover Song (Humming)».", listOf("Crear el proyecto en ACRCloud" to "https://console.acrcloud.com/"), "Access Secret")
        "code" -> Info(id, "Para que Claude Code arranque solo cuando le pedís algo. Creá una rutina, agregale un disparador API y copiá la dirección y la clave.", listOf("Crear la rutina" to "https://claude.ai/code/routines"), "Pegá la clave de la rutina")
        "supabase" -> Info(id, "Una copia de la charla en tu propia nube, por si reinstalás. Pide dirección, clave pública y una cuenta.", listOf("Crear el proyecto en Supabase" to "https://supabase.com/dashboard/new"))
        "github" -> Info(id, "Para que te cuente cómo vienen tus proyectos, los pedidos y los errores, y anote los nuevos. Antes de cambiar algo te pregunto.", listOf("Crear la clave: elegí «All repositories» y tocá «Generate token»" to "https://github.com/settings/personal-access-tokens/new?name=ADA&description=Asistente+del+telefono&expires_in=366&contents=read&issues=write&pull_requests=write&actions=read"))
        "correo" -> Info(id, "Para que te lea lo que llegó, busque y conteste. Ando con Gmail y con Yahoo. Entro directo desde el teléfono, no borro nada ni marco como leído, y antes de mandar te pregunto.", emptyList())
        in Setup.KNOWN.map { it.id } -> Info(id, Setup.KNOWN.first { it.id == id }.about + " Antes de cambiar algo te pregunto.", emptyList())
        "chamigo" -> Info(id, "Tu agente, que trabaja con tu correo, tu calendario y tus documentos. Las cuentas se conectan dentro de su app.", emptyList())
        else -> Specs.of(id).let { s -> Info(id, "${if (s.paid) "Es pago: cada pedido descuenta saldo." else "Es gratis. ${s.limit}"} ${s.data}", listOf("Crear la clave de ${s.label.substringBefore(" (")}" to s.keyUrl)) }
    }

    fun has(id: String): Boolean = when (id) {
        "youtube" -> store.youtubeKey.isNotEmpty(); "tavily" -> store.searchKey.isNotEmpty(); "elevenlabs" -> store.voiceKey.isNotEmpty(); "audd" -> store.auddKey.isNotEmpty(); "acrcloud" -> store.acrKey.isNotEmpty()
        "code" -> store.codeUrl.isNotEmpty() && store.codeToken.isNotEmpty(); "supabase" -> store.cloudOn && mind.sync.signedIn()
        "chamigo" -> c.packageManager.getLaunchIntentForPackage(To.DUET.pkg) != null
        "github", in Setup.KNOWN.map { it.id } -> mind.apps.get(id) != null; "correo" -> store.mail.isNotEmpty()
        else -> mind.has(id)
    }

    /** Algo conectado que no está andando. */
    fun trouble(id: String) = ai(id) && mind.has(id) && mind.cooldowns.get(id)?.kind in setOf(Kind.AUTH, Kind.CREDIT)
    fun status(id: String): String = when {
        id == "chamigo" -> if (has(id)) "La app está instalada" else "Falta instalar la app de Duet"
        !has(id) -> "Sin conectar"
        id == "correo" -> store.mail.substringBefore('\n')
        mind.apps.get(id) != null -> mind.apps.get(id)!!.tools.size.let { "Conectado, sé hacer $it ${if (it == 1) "cosa" else "cosas"}" }
        ai(id) && id in store.off -> "Conectado, pero apagado en Ajustes"
        ai(id) -> mind.status(id).let { if (it.startsWith("Lista.")) "Conectado" else it }
        else -> "Conectado"
    }

    private fun key(id: String) = when (id) { "youtube" -> store.youtubeKey; "tavily" -> store.searchKey; "elevenlabs" -> store.voiceKey; "audd" -> store.auddKey; "acrcloud" -> store.acrKey; "code" -> store.codeToken; else -> store.providerKey(id) }
    private fun put(id: String, v: String) {
        when (id) { "youtube" -> store.youtubeKey = v; "tavily" -> store.searchKey = v; "elevenlabs" -> store.voiceKey = v; "audd" -> store.auddKey = v; "acrcloud" -> store.acrKey = v; "code" -> store.codeToken = v; else -> { store.providerKey(id, v); mind.cooldowns.clear(id); if (v.isNotEmpty()) store.off = store.off - id } }
        mind.reload()
    }

    /** Guarda la clave cifrada y la prueba. Si no sirve, vuelve a dejar la que estaba. Tarda: va fuera del hilo de la pantalla. */
    fun connect(id: String, key: String, extra: String = ""): Pair<Boolean, String> {
        val label = Setup.service(id).label.substringBefore(" ("); val before = key(id)
        if (id == "cloudflare") { val a = extra.ifEmpty { store.account }; if (!Regex("[0-9a-fA-F]{32}").matches(a)) return false to "Falta el número de cuenta de Cloudflare: 32 letras y números."; store.account = a }
        if (id == "acrcloud") { val (h, k) = extra.split('\n').map { it.trim() }.let { it.getOrElse(0) { "" }.removePrefix("https://").trimEnd('/').lowercase() to it.getOrElse(1) { "" } }
            if (!Regex("[\\w.-]+\\.acrcloud\\.(com|cn)").matches(h)) return false to "Falta la dirección del proyecto, como identify-us-west-2.acrcloud.com."
            if (k.length < 12) return false to "Falta la Access Key."
            val r = mind.tune.testAcr(app.ada.movil.core.Tune.Acr(h, k, key)); if (r != Router.OK) return false to "No la guardé: ${r.replaceFirstChar { it.lowercase() }}"
            put(id, "$h\n$k\n$key"); return true to "Listo, conecté $label." }
        if (id == "github") { val s = mind.apps.connect(id, label, Setup.GITHUB, key); mind.reload(); return s.ok to s.said }
        if (id == "code") { val u = extra.ifEmpty { store.codeUrl }; if (!Routine.valid(u)) return false to "Falta la dirección de la rutina."; store.codeUrl = u; put(id, key); return true to "Listo, conecté Claude Code. Se prueba con el primer pedido." }
        put(id, key)
        val r = test(id)
        if (r == Router.OK) return true to "Listo, conecté $label."
        val wrong = r.startsWith(Router.describe(Kind.AUTH)) || "no es válida" in r
        if (wrong) { put(id, before); return false to "Esa clave de $label no funciona, así que no la guardé. Fijate de copiarla entera." }
        return true to "Guardé la clave de $label, pero la prueba no salió bien: ${r.trimEnd('.').replaceFirstChar { it.lowercase() }}."
    }

    fun test(id: String): String = when (id) { "youtube" -> mind.finder.test(); "tavily" -> mind.testSearch(); "elevenlabs" -> mind.testVoice(); "audd" -> mind.tune.testAudd(store.auddKey); "acrcloud" -> store.acrKey.split('\n').let { if (it.size == 3) mind.tune.testAcr(app.ada.movil.core.Tune.Acr(it[0], it[1], it[2])) else "Falta la clave" }; "code" -> Router.OK; "github", in Setup.KNOWN.map { it.id } -> mind.apps.test(id) ?: Router.OK; "correo" -> store.mail.split('\n').let { m -> if (m.size < 2) "Falta conectarlo" else mind.apps.mail(m[0], m[1], false).let { if (it.ok) Router.OK else it.said } }; else -> mind.test(id) }
    fun remove(id: String) { if (id == "correo") { store.mail = ""; return }; if (mind.apps.get(id) != null) { mind.apps.remove(id); return }; put(id, ""); if (id == "code") store.codeUrl = "" }

    fun summary(): String {
        val on = Setup.SERVICES.filter { it.id != "chamigo" && has(it.id) }.map { it.label.substringBefore(" (") } + mind.apps.all.filter { it.id.startsWith("mcp:") }.map { it.label }
        return if (on.isEmpty()) "Todavía no hay nada conectado." else "Tenés conectado " + (if (on.size == 1) on[0] else on.dropLast(1).joinToString(", ") + " y " + on.last()) + "."
    }
}
