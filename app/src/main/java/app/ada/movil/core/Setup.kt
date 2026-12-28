package app.ada.movil.core

import app.ada.movil.core.llm.Effort

/** Algo para conectar: una IA, un servicio con clave o una app. */
class Plug(val id: String, val label: String, val names: String)

/** Un pedido sobre la propia ADA: qué modelo usar, cuánto pensar o qué conectar. */
class Setup(val model: String? = null, val effort: Effort? = null, val connect: String? = null, val list: Boolean = false, val asks: Boolean = false) {
    companion object {
        /** Apps que se conectan solas por MCP: se abre su página, se da el permiso y listo. */
        class App(val id: String, val label: String, val url: String, val names: String, val about: String)
        val KNOWN = listOf(
            App("notion", "Notion", "https://mcp.notion.com/mcp", "notion|nocion", "Tus páginas y bases de datos."),
            App("canva", "Canva", "https://mcp.canva.com/mcp", "canva|camba", "Tus diseños y carpetas."),
            App("todoist", "Todoist", "https://ai.todoist.net/mcp", "todoist|todo ist", "Tus tareas y proyectos."),
            App("linear", "Linear", "https://mcp.linear.app/mcp", "linear", "Tus tareas de programación."),
            App("clickup", "ClickUp", "https://mcp.clickup.com/mcp", "click ?up", "Tus tareas, listas y documentos."),
            App("jira", "Jira y Confluence", "https://mcp.atlassian.com/v1/mcp", "jira|atlassian|confluence", "Tus tareas y páginas de Atlassian."),
            App("huggingface", "Hugging Face", "https://huggingface.co/mcp?login", "hugging ?face", "Modelos, datos y demostraciones de inteligencia artificial."))
        const val GITHUB = "https://api.githubcopilot.com/mcp/"

        /** Los nombres más largos van primero: «Claude Code» antes que «Claude». */
        val SERVICES = listOf(
            Plug("code", "Claude Code", "cla?ude? co(?:de|ude?|digo)|cloud code"),
            Plug("gemini", "Gemini", "(?:google )?gemini|google ai(?: studio)?"),
            Plug("groq", "Groq", "groq|grok|groc"),
            Plug("cloudflare", "Cloudflare", "cloudflare|cloud flare|cloudfler"),
            Plug("nvidia", "NVIDIA (Nemotron)", "nvidia|envidia|nemotron|nemo tron"),
            Plug("openrouter", "OpenRouter", "open ?router"),
            Plug("claude", "Claude", "claude|claud|anthropic"),
            Plug("youtube", "YouTube", "you ?tube(?: music)?|yutub"),
            Plug("tavily", "Tavily (buscar en internet)", "tavily|tabili|internet|busquedas"),
            Plug("elevenlabs", "ElevenLabs (voz natural)", "eleven ?labs|voz(?: natural)?"),
            Plug("audd", "AudD (reconocer canciones)", "audd|aud d|reconocer canciones"),
            Plug("acrcloud", "ACRCloud (reconocer tarareos)", "acr ?cloud|a c r ?cloud|tarareos?|reconocer tarareos?"),
            Plug("supabase", "Supabase (copia en la nube)", "supabase|supa base|(?:copia en la )?nube"),
            Plug("chamigo", "Duet", "chamigo|(?:claude )?duet"),
            Plug("correo", "Tu correo", "(?:mi |el )?(?:correo(?: electronico)?|e ?mail|mail|gmail|yahoo)"), Plug("github", "GitHub", "git ?hub|guit ?hub|git jab"),
        ) + KNOWN.map { Plug(it.id, it.label, it.names) }
        fun service(id: String) = SERVICES.first { it.id == id }
        private val ANY = SERVICES.joinToString("|") { it.names }

        private val MODELS = listOf(
            "auto" to "automatic[oa]|(?:el )?que quieras|(?:el )?que elijas",
            "gemini-3.5-flash-lite" to "gemini(?: 3 5)?(?: flash)? ?lite", "gemini" to "gemini(?: 3 8)?(?: flash)?",
            "openai/gpt-oss-20b" to "gpt ?oss 20(?: ?b)?", "groq" to "groq|grok|groc|gpt ?oss(?: 120(?: ?b)?)?",
            "nemotron-3-ultra" to "(?:nemotron|nemo tron|nvidia)(?: 3)? ultra", "nemotron-3.5-lightning" to "(?:nemotron|nemo tron|nvidia|envidia)(?: 3 5)?(?: lightning)?|lightning",
            "claude-opus-5-6" to "(?:claude )?opus(?: 5 6)?", "claude-sonnet-5-6" to "(?:claude )?son+et(?: 5 6)?", "claude-haiku-5-5" to "(?:claude )?haiku(?: 5 5)?", "claude" to "claude",
            "cloudflare" to "cloudflare|cloud flare|gemma(?: 4)?", "openrouter" to "open ?router",
        )
        private val NAME = MODELS.joinToString("|") { it.second }
        private const val LEVEL = "rapido|bajo|minimo|medio|normal|alto|maximo|a fondo"
        private const val VERB = "usa|usar|usame|cambia|cambiar|cambiame|cambiate|pasa|pasar|pasate|elegi|elegir"

        private val PICK = Regex("(?:(?:$VERB)(?: a| al| el| la| por| de)*(?: modelo| ia)?(?: a| al| el| por| en)*|(?:pone|poneme|poner|activa)(?: el| en)* modelo(?: a| al| el| en)*|modelo) ($NAME)(?: (?:(?:con|en|y) )?(?:el )?(?:esfuerzo |modo )?($LEVEL))?")
        private val EFFORT = Regex("(?:(?:$VERB|pone|poneme|poner|subi|subir|baja|bajar|con) )?(?:el |tu )?esfuerzo(?: a| al| en)?(?: modo)? ($LEVEL)")
        private val MORE = Regex("(?:subi|subile|aumenta)(?: el| al)? esfuerzo"); private val LESS = Regex("(?:baja|bajale|reduci)(?: el| al)? esfuerzo")
        private val ASKS = Regex("(?:que|cual) (?:modelo|ia|inteligencia(?: artificial)?) (?:estas usando|usas|tenes|tenes puest[oa]|es)|con que (?:modelo|ia) (?:estas|contestas)")

        private const val KEY = "(?:clave|claves|api|apis|key|keys|api key|cuenta|plugin)"
        private val CONNECT = Regex("(?:quiero |necesito |ayudame a |me |como |para )*(?:(?:conectar|conecta|conectame|conectarte|conectate|conecto|vincular|vincula|vinculame|desconectar|desconecta)(?: la| el| mi| tu| una| con| a| al| $KEY| de| del)*|(?:agregar|agrega|cargar|carga|poner|pone|pongo|cambiar|cambia|quitar|quita|sacar|saca|borrar|borra|conseguir|consigo|saco|hago|hacer|creo|crear|obtengo|pegar|pego)(?: la| el| mi| una)* $KEY(?: de| del| para| a| la| el)*) ($ANY)")
        private val WHERE = Regex("(?:donde|como|de donde) (?:consigo|saco|hago|obtengo|creo|pongo|pego|cargo)(?: la| mi| una)* $KEY(?: de| del| para| la| el)* ($ANY)")
        private val LIST = Regex("(?:(?:abri|abrime|mostrame|ver|ve a|anda a|quiero ver)(?: las| mis| tus)* )?conexiones|(?:que|cuales) (?:tenes|tengo|cosas tenes|conexiones tenes|conexiones tengo|hay)(?: ya)? ?(?:conectad[oa]s?)?|(?:que|cuales) (?:apps |cosas |servicios )?(?:puedo|se puede|podes) conectar|(?:quiero |necesito )?(?:conectar|agregar) (?:una |otra |mis |mas )?(?:app|apps|api|apis|clave|claves|key|keys|plugin|plugins|cosas|servicio|servicios)")
        private val EDGE = setOf("che", "ada", "hada", "por", "favor", "podes", "podrias", "dale", "bueno", "ok", "ahora", "gracias")

        /** Solo cuando la frase entera es eso; ante la duda, null y contesta la IA. */
        fun parse(text: String): Setup? {
            val t = Wake.words(text).dropWhile { it in EDGE }.dropLastWhile { it in EDGE }.joinToString(" "); if (t.isEmpty() || t.length > 90) return null
            if (ASKS.matches(t)) return Setup(asks = true)
            if (MORE.matches(t)) return Setup(effort = Effort.HIGH); if (LESS.matches(t)) return Setup(effort = Effort.FAST)
            EFFORT.matchEntire(t)?.let { return Setup(effort = level(it.groupValues[1])) }
            PICK.matchEntire(t)?.let { m -> return Setup(model = MODELS.first { Regex(it.second).matches(m.groupValues[1]) }.first, effort = m.groupValues[2].takeIf { it.isNotEmpty() }?.let(::level)) }
            if (LIST.matches(t) && t !in setOf("que tenes", "que tengo", "que hay", "cuales tenes", "cuales tengo", "cuales hay")) return Setup(list = true)
            (CONNECT.matchEntire(t) ?: WHERE.matchEntire(t))?.let { m -> return Setup(connect = named(m.groupValues[1])) }
            return null
        }
        private fun named(n: String) = SERVICES.first { Regex(it.names).matches(n) }.id
        private fun level(s: String) = when (s) { "medio", "normal" -> Effort.MEDIUM; "alto", "maximo", "a fondo" -> Effort.HIGH; else -> Effort.FAST }
        /** Un servicio nombrado en cualquier parte del texto. */
        fun mentioned(text: String): String? { val t = Wake.words(text).joinToString(" "); return SERVICES.firstOrNull { Regex("\\b(?:${it.names})\\b").containsMatchIn(t) }?.id }
    }
}

/** Reconoce una clave escrita en la charla, para guardarla cifrada en vez de mandársela a una IA. */
object Keys {
    /** [service]: de qué es; null si no se sabe. [forbidden]: no hay que usarla nunca en el teléfono. */
    class Found(val key: String, val service: String?, val forbidden: Boolean = false)

    private val KINDS = listOf(
        Regex("nvapi-[\\w-]{16,}") to "nvidia", Regex("gsk_\\w{16,}") to "groq", Regex("sk-or-[\\w-]{16,}") to "openrouter",
        Regex("sk-ant-oat[\\w-]{16,}") to "code", Regex("sk-ant-[\\w-]{16,}") to "claude", Regex("tvly-[\\w-]{10,}") to "tavily",
        Regex("sk_[0-9a-fA-F]{24,}") to "elevenlabs", Regex("AQ\\.[\\w.-]{16,}") to "gemini", Regex("sb_publishable_[\\w-]{10,}") to "supabase",
        // Las de Google son iguales para Gemini y para YouTube.
        Regex("AIza[\\w-]{30,}") to null, Regex("github_pat_\\w{30,}|gh[po]_\\w{30,}") to "github",
    )
    private val SECRET = Regex("sb_secret_[\\w-]{6,}")
    private val OTHER = Regex("(?<![\\w./-])(?=[\\w-]*\\d)(?=[\\w-]*[A-Za-z])[\\w-]{30,}(?![\\w/-])")
    private val LINK = Regex("https?://\\S+")

    fun find(text: String): Found? {
        val t = LINK.replace(text, " "); val said = Setup.mentioned(OTHER.replace(t, " "))
        SECRET.find(t)?.let { return Found(it.value, "supabase", true) }
        for ((r, id) in KINDS) r.find(t)?.let { return Found(it.value, id ?: said.takeIf { s -> s == "gemini" || s == "youtube" }) }
        return OTHER.find(t)?.let { Found(it.value, said) }
    }
    /** De qué es, solo por cómo empieza. */
    fun kind(key: String): String? = KINDS.firstOrNull { it.first.matches(key) }?.second
}
