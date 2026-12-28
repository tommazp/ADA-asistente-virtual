package app.ada.movil.core

import org.json.JSONObject

/** Una acción ya entendida: qué herramienta y con qué datos. [closed]: no puede seguir, así que se hace apenas se oye. */
class Act(val tool: String, val data: Map<String, Any>, val closed: Boolean) { fun json() = JSONObject(data) }

/** Órdenes de acción que se cumplen sin preguntarle a ninguna IA. Ante la duda devuelve null y decide la IA. */
object Fast {
    private val WORD = Regex("[\\p{L}\\p{N}]+")
    private val LEAD = setOf("che", "ada", "hada", "por", "favor", "podes", "podrias", "dale", "bueno", "ahora", "ok", "a", "ver", "quiero", "que", "necesito", "me")
    private val TAIL = setOf("por", "favor", "gracias", "dale", "ada", "che", "ahora")
    private const val YT = "(?:youtube|you tube|yutub|yutube|iutub|yutu|iutube|youtub|yotube|youtu)"
    private const val MUSIC = "(?:music|miusic|miusik|musik|musi|miusi|musica|muzik)"

    private val PAUSE = Regex("(pausa|pausala|pausalo|pausar|para|corta|frena|deten|detene|saca)( la| el)? (musica|cancion|tema|video|reproduccion)|pausa|pausala|pausalo|pone pausa")
    private val RESUME = Regex("(segui|continua|reanuda|retoma)( con)?( la| el)? (musica|cancion|tema|video|reproduccion)|play|pone play|dale play|reanuda|despausa|despausala|pone musica")
    private val NEXT = Regex("(siguiente|proxima|proximo|otra|otro|pasa|pasala|pasalo|salta|saltala|cambia)( la| el| de| a la| al)?( siguiente| proxima| proximo)?( cancion| tema| video)?")
    private val BACK = Regex("((pone|volve a|volve|repeti|anda a)( la| el| al| a la)? )?(anterior|cancion anterior|tema anterior|video anterior)|volve (a la cancion|al tema) anterior")

    private val PLAY = Regex("^(pone|poneme|ponme|ponganme|reproduci|reproduce|reproducir|reproducime|reproduceme|toca|tocame|escuchar|escucha|quiero escuchar|quiero ver|ver|mostrame|hace sonar)\\b")
    private val CUE = Regex("\\b(cancion|canciones|tema|temas|album|albun|albumes|disco|musica|video|videos|playlist|play list|lista|videoclip|trailer|recital)\\b")
    /** Lo que también se «pone» y no es música. */
    private val OTHER = Regex("\\b(alarma|alarmas|temporizador|timer|cronometro|volumen|brillo|recordatorio|evento|cita|turno|linterna|wifi|bluetooth|modo|silencio|vibrar|pantalla|calendario|agenda|nota|lista de (compras|tareas|super)|mensaje|mail|correo|despertador|atencion|pilas|celular|telefono|foto|fotos|mapa|ubicacion|clima|hora|noticias|tele)\\b")
    private val MORE = Regex("\\b(y|e) (subi|baja|pone|abri|manda|mandale|decile|avisa|avisame|apaga|prende|despues|busca|llama|recordame|deci|decime|contame|agenda|cerra)\\b|\\bdespues\\b|\\bluego\\b")

    private val VERBS = mapOf("pauso" to "pausa", "pausar" to "pausa", "entro" to "entra", "entraba" to "entra", "reproducia" to "reproduci", "reproducio" to "reproduci", "reproducion" to "reproduci", "reproduccion" to "reproduci",
        "abry" to "abri", "abrio" to "abri", "abria" to "abri", "abris" to "abri", "abrir" to "abri", "ponen" to "pone", "ponme" to "poneme", "puse" to "pone", "bajo" to "baja", "subio" to "subi", "subir" to "subi", "apago" to "apaga", "prendio" to "prende", "aprende" to "prende", "prendo" to "prende")
    /** El oído suele cambiarle la terminación al verbo de la orden: solo se corrige al principio, o después de «y». */
    fun fix(w: List<String>): List<String> { val first = w.indexOfFirst { it !in LEAD }; return w.mapIndexed { i, x -> if (i == first || i > 0 && w[i - 1] == "y" && x.startsWith("repro")) VERBS[x] ?: x else x } }

    fun parse(text: String): Act? {
        val found = WORD.findAll(text).toList(); if (found.isEmpty() || found.size > 22) return null
        val w = fix(found.map { Wake.plain(it.value) })
        if (Orders.parse(text) != null) return null
        var a = 0; var b = w.size
        while (a < b && w[a] in LEAD && !(w[a] == "quiero" && w.getOrNull(a + 1) in setOf("escuchar", "ver")) && !(w[a] == "a" && w.getOrNull(a + 1) != "ver")) a++
        while (b > a + 1 && w[b - 1] in TAIL) b--
        if (a >= b) return null
        val t = w.subList(a, b).joinToString(" ")
        if ("no" == w[a]) return null

        fun music(x: String) = Act("musica", mapOf("accion" to x), true)
        when {
            PAUSE.matches(t) -> return music("pausar")
            RESUME.matches(t) -> return music("reproducir")
            NEXT.matches(t) && t !in setOf("otra", "otro", "cambia", "pasa", "salta") -> return music("siguiente")
            BACK.matches(t) -> return music("anterior")
        }
        // Desde acá se copian las palabras como se dijeron, con tildes y mayúsculas.
        val joined = StringBuilder(); val at = IntArray(b - a + 1)
        for (i in a until b) { at[i - a] = joined.length; joined.append(w[i]).append(' ') }; at[b - a] = joined.length
        fun said(from: Int, to: Int): String {
            val i = (0 until b - a).firstOrNull { at[it] >= from } ?: return ""; val k = (0 until b - a).lastOrNull { at[it] < to } ?: return ""
            return if (k < i) "" else text.substring(found[a + i].range.first, found[a + k].range.last + 1).trim(' ', ',', '.')
        }

        if (MORE.containsMatchIn(t) && !Regex("^(abri|abre|entra|anda|ve|andate)( a| en)? $YT( $MUSIC)? y (pone|poneme|reproduci|reproduce|busca)").containsMatchIn(t)) return null

        Regex("^(llevame|guiame|como llego|como voy|indicame como llegar|navega)( a| al| hasta)( la| el)? (.+)$").find(t)?.let { m ->
            val r = m.groups[4]!!.range; val place = said(r.first, r.last + 1)
            if (Regex("^(mi |lo de )|^(casa|trabajo|laburo)$").containsMatchIn(m.groupValues[4]) || place.isEmpty()) return null
            return Act("mapa", mapOf("lugar" to place, "como_llegar" to true), false)
        }
        alarm(t)?.let { return it }
        remind(t, ::said)?.let { return it }
        media(t, ::said)?.let { return it }
        Regex("^(abri|abrime|abre|abrir|entra|entrar|anda|ve)( a| en)?( la| el)?( app| aplicacion)?( de)? (.+)$").find(t)?.let { m ->
            val r = m.groups[6]!!.range; val name = said(r.first, r.last + 1)
            if (m.groupValues[1] in setOf("anda", "ve", "entra", "entrar") && m.groupValues[2].isEmpty()) return null
            if (m.groupValues[6].split(" ").size > 3 || Regex("\\b(y|que|con|para|mi|mis|chat|conversacion|pagina|puerta|ventana)\\b").containsMatchIn(m.groupValues[6])) return null
            return Act("abrir_app", mapOf("nombre" to name, "directo" to true), false)
        }
        return null
    }

    private fun alarm(t: String): Act? {
        val m = Regex("^(?:(?:pone|poneme|crea|activa|programa)(?: una| la)? alarma (?:a|para|de) las?|despertame a las?) (.+)$").find(t) ?: return null
        val wakes = t.startsWith("despertame"); var r = m.groupValues[1]
        val part = Regex(" (?:de|a|por) la (manana|tarde|noche|madrugada)$").find(r)?.groupValues?.get(1)
        r = r.replace(Regex(" (?:de|a|por) la (manana|tarde|noche|madrugada)$"), "")
        val h12: Int; val min: Int
        val x = Regex("^(\\d{1,2})(?: (\\d{2}))?$").find(r)
        if (x != null) { h12 = x.groupValues[1].toInt(); min = x.groupValues[2].toIntOrNull() ?: 0 } else {
            val p = r.split(" "); h12 = Numbers.of(p.take(1)) ?: return null
            val rest = p.drop(1).joinToString(" ")
            min = when (rest) { "", "en punto" -> 0; "y media" -> 30; "y cuarto" -> 15; "menos cuarto" -> -15; else -> Numbers.of(rest.removePrefix("y ").split(" "))?.takeIf { n -> Numbers.all(rest.removePrefix("y ").split(" ")) && n in 1..59 } ?: return null }
        }
        if (h12 !in 0..23 || min > 59) return null
        // Sin saber si es de día o de noche, que pregunte la IA.
        val h = when { h12 > 12 || h12 == 0 -> h12; part == "tarde" || part == "noche" -> if (h12 == 12) (if (part == "noche") 0 else 12) else h12 + 12; part != null || wakes -> h12 % 12; else -> return null }
        val total = (h * 60 + min + 1440) % 1440
        return Act("poner_alarma", mapOf("hora" to total / 60, "minuto" to total % 60), part != null)
    }

    private const val SPAN = "((?:media|un|una|\\w+)(?: y \\w+)?) (segundos?|minutos?|horas?)( y media| y cuarto)?"
    /** «Recordame en veinte minutos sacar la pizza», o al revés. */
    private fun remind(t: String, said: (Int, Int) -> String): Act? {
        val verb = "^(?:recordame|recorda me|avisame|haceme acordar)"
        val a = Regex("$verb (?:en|dentro de) $SPAN(?: que| de)? (.+)$").find(t); val b = if (a == null) Regex("$verb(?: que| de)? (.+) (?:en|dentro de) $SPAN$").find(t) else null
        val m = a ?: b ?: return null; val k = if (a != null) 0 else 1
        val s = seconds(m.groupValues[1 + k], m.groupValues[2 + k], m.groupValues[3 + k]) ?: return null
        val what = m.groups[if (a != null) 4 else 1]!!.range
        return Act("poner_temporizador", mapOf("segundos" to s, "etiqueta" to said(what.first, what.last + 1).replaceFirstChar { it.uppercase() }.ifEmpty { return null }), false)
    }
    private fun seconds(n: String, unit: String, extra: String): Int? {
        val u = if (unit.startsWith("hora")) 3600 else if (unit.startsWith("minuto")) 60 else 1
        val w = n.split(" "); if (n == "media") return u / 2
        val x = if (n == "un" || n == "una") 1 else Numbers.of(w)?.takeIf { Numbers.all(w) } ?: return null
        return (x * u + when (extra.trim()) { "y media" -> u / 2; "y cuarto" -> u / 4; else -> 0 }).takeIf { it in 1..86400 }
    }

    private fun media(whole: String, said: (Int, Int) -> String): Act? {
        var from = 0; var app = "musica"; var forced = false; var end = whole.length
        fun name(yt: MatchResult) = if (Regex(" $MUSIC\\b").containsMatchIn(yt.value)) "musica" else "youtube"
        Regex("^(?:abri|abre|entra|anda|ve|andate)(?: a| en)? $YT(?: $MUSIC)? y ").find(whole)?.let { from = it.range.last + 1; app = name(it); forced = true }
        Regex(" (?:en|de|desde|por)(?: el| la)?(?: app de| aplicacion de)? (?:$YT(?: $MUSIC)?|spotify|espotifai|spotifai)$").find(whole)?.let { end = it.range.first; app = if ("spot" in it.value || "espo" in it.value) "spotify" else name(it); forced = true }
        if (from >= end) return null
        var t = whole.substring(from, end)
        Regex("^(busca|buscame|buscar)( un| el| los)?( video| videos)?( de)? (.+)$").find(t)?.let { m ->
            if (!forced) return null
            val r = m.groups[5]!!.range; return Act("reproducir", mapOf("nombre" to said(from + r.first, from + r.last + 1), "tipo" to "buscar", "app" to app), false)
        }
        val verb = PLAY.find(t) ?: return null
        t = t.substring(verb.range.last + 1); var o = from + verb.range.last + 1
        fun cut(r: Regex): Boolean { val m = r.find(t) ?: return false; if (m.value.isEmpty()) return false; o += m.range.last + 1; t = t.substring(m.range.last + 1); return true }
        cut(Regex("^ (a|en|de)(?= )"))
        if (OTHER.containsMatchIn(t)) return null
        val sees = verb.value in setOf("ver", "quiero ver", "mostrame")
        if (Regex("^( mis?| las| los)?( canciones| temas| musica)?( que)?( me gustan| favoritas?| favoritos?| me gusta)$").matches(t)) return Act("reproducir", mapOf("nombre" to "mis me gusta", "tipo" to "favoritas", "app" to "musica"), true)
        val kind = when {
            cut(Regex("^(?: el| un| los)?( ultimo| nuevo)?( video clip| videoclip| videos?| trailer| recital)( musical| oficial)?( que se llama| llamado| titulado)?( de(l)?(?= ))?")) -> { if (app == "musica" && !forced) app = "youtube"; "video" }
            cut(Regex("^( el| un)?( ultimo| nuevo)?( album| albun| disco)( completo| entero)?( que se llama| llamado| titulado)?( de(?= ))?")) -> "album"
            cut(Regex("^( la| una| mi)?( playlist| play list| lista de reproduccion| lista)( que se llama| llamada| de(?= ))?")) -> "lista"
            cut(Regex("^( la| el)( cancion| tema)( que se llama| llamada| llamado)?")) -> "cancion"
            cut(Regex("^( un| una| algun| alguna| los| las)?( temas?| cancion(es)?| musica| algo)( de(?= ))")) -> "artista"
            else -> "cualquiera"
        }
        t = t.trim(); if (t.isEmpty() || t.length < 2) return null
        if (kind == "cualquiera") {
            if (sees && !forced) return null
            val open = verb.value in setOf("pone", "poneme", "ponme", "ponganme", "toca", "tocame", "escucha", "hace sonar")
            // «Poné la mesa»: con un artículo y nada que hable de música, que lo vea la IA.
            if (open && !forced && !CUE.containsMatchIn(t) && (Regex("^(el|la|los|las|un|una|mi|mis|tu|al|en|que|eso|esto|esta|este|esa|ese|lo|algo|mas|menos|otra|otro)\\b").containsMatchIn(t) || t.split(" ").size > 8)) return null
        }
        if (Regex("^(eso|esto|esa|ese|esta|este|algo|otra|otro|uno|una|lo mismo|la misma|(un|una|el|la|algun|alguna) (tema|cancion|video|disco|album)|musica|temas?|cancion(es)?|videos?)$").matches(t)) return null
        val q = said(o, end); if (q.isEmpty()) return null
        return Act("reproducir", mapOf("nombre" to q, "tipo" to kind, "app" to app), false)
    }
}

object Numbers {
    private val UNITS = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince",
        "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve")
    private val TENS = mapOf("treinta" to 30, "cuarenta" to 40, "cincuenta" to 50)
    fun of(w: List<String>): Int? { val f = w.firstOrNull() ?: return null; f.toIntOrNull()?.let { return it }; if (f == "una") return 1; val u = UNITS.indexOf(f); if (u >= 0) return u; return TENS[f]?.let { it + if (w.getOrNull(1) == "y") UNITS.indexOf(w.getOrElse(2) { "" }).takeIf { n -> n in 1..9 } ?: 0 else 0 } }
    fun all(w: List<String>) = w.all { it.toIntOrNull() != null || it in UNITS || it in TENS || it == "y" }
}
