package app.ada.movil.core.llm

import app.ada.movil.core.*
import org.json.JSONArray
import org.json.JSONObject

/** Ninguna IA pudo contestar. [offline]: el problema es la conexión del teléfono. */
class Unavailable(val offline: Boolean, message: String, fatal: Boolean = false) : AdaError(message, fatal)

/** Elige qué IA contesta y pasa a la siguiente si una falla, sin perder la charla ni repetir acciones. */
class Router(
    private val providers: () -> List<Provider>,
    private val history: History,
    private val cool: Cooldowns,
    private val tools: Tools,
    private val search: WebSearch?,
    private val system: () -> String,
    private val online: () -> Boolean = { true },
    private val clock: () -> Long = System::currentTimeMillis,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    private val hour: (Long) -> String = { it.toString() },
    private val log: (String) -> Unit = {},
    private val answering: (Provider) -> Unit = {},
    private val modelGone: (Provider) -> Unit = {},
    /** Cuánto tardó en decir la primera palabra. */
    private val timed: (Provider, Long) -> Unit = { _, _ -> },
    /** El modelo y el esfuerzo elegidos a mano. */
    private val choice: () -> Choice = { Choice() },
    /** Una imagen guardada, en base 64; null si ya no está. */
    private val photo: (String) -> String? = { null },
    /** Si en estos milisegundos no dijo nada, se le pregunta a la vez a otra IA y contesta la que arranque primero. 0: nunca. */
    private val hedge: Long = 0,
) {
    private class Pick(val p: Provider, val model: String) { val id = p.spec.id; val tag = "$id|$model" }
    private class Done(val by: String, val result: String)

    private val live: MutableSet<Provider> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Corta la respuesta en curso, aunque esté esperando a la red. */
    fun abort() { live.forEach { it.abort() } }

    /** Lo que dura un turno: se arma una vez, para que lo ya enviado no cambie entre un paso y el siguiente. */
    private inner class Turn(text: String, val deep: Boolean, attached: List<String>) {
        /** Solo las imágenes: lo que dicen los archivos ya viene en el texto. */
        val images = attached.filterNot(Attach::isRef)
        val choice = this@Router.choice()
        val effort = if (deep) Effort.HIGH else choice.effort
        val system = history.system(this@Router.system())
        val messages = arrayListOf(Msg("user", text, history.now(), images = attached))
        val shown = ArrayList<String>()
        private val read = HashMap<String, String?>()
        val done = HashMap<String, Done>()
        val phone = tools.definitions()
        private val withSearch = JSONArray().apply { phone.objects().forEach { put(it) }; if (search?.available() == true) put(search.definition()) }
        private val windows = HashMap<String, List<Msg>>()
        val first = messages[0].tokens

        fun tools(s: Spec) = if (s.nativeSearch) phone else withSearch

        fun request(k: Pick, half: Boolean): Request {
            val deep = deep && Deep.isDeep(k.model); val s = k.p.spec
            // Lo que piensa también ocupa lugar en la respuesta.
            val room = if (deep) 8192 else if (effort == Effort.FAST) (if (s.window > 16_000) maxOf(s.maxTokens, 4096) else null) else if (s.window <= 8_000) (if (effort == Effort.HIGH) 3072 else 2048) else maxOf(s.maxTokens, 8192)
            val used = Msg.tokens(system) + Msg.tokens(tools(s).toString()) + first
            val list = if (!half) windows.getOrPut(s.id) { history.forWindow(s.window, used) } + messages else history.forWindow(s.window / 2, used) + messages.map { if (it.role == "tool") it.copy(text = it.text.take(1200)) else it }
            val seen = if (Sight.sees(k.model)) recent(list) else emptyMap()
            if (!half) return Request(system, list, tools(s), k.model, maxTokens = room, deep = deep, effort = effort, images = seen)
            return Request(system, list, tools(s), k.model, plain = true, maxTokens = room, deep = deep, effort = effort, images = seen)
        }

        /** Las últimas imágenes, si se mandaron hace poco: volver a mandar todas gastaría de más. */
        private fun recent(list: List<Msg>): Map<String, String> {
            val from = list.withIndex().filter { it.value.role == "user" }.takeLast(4).firstOrNull()?.index ?: 0
            val names = list.drop(from).filter { it.role != "assistant" }.flatMap { it.images }.filterNot(Attach::isRef).takeLast(MAX_IMAGES)
            return names.mapNotNull { n -> read.getOrPut(n) { photo(n) }?.let { n to it } }.toMap()
        }
        /** Conviene un modelo que vea: hay una imagen en este pedido o en lo que se venía hablando. */
        fun visual() = messages.any(::pictured) || history.forWindow(16_000, 0).filter { it.role == "user" }.takeLast(2).any(::pictured)
        private fun pictured(m: Msg) = m.images.any { !Attach.isRef(it) }

        /** Lo que quedó hecho antes de una falla se anota igual, con cada acción junto a su resultado. */
        fun salvage(said: String): List<Msg> {
            val results = messages.filter { it.role == "tool" }.map { it.callId }.toSet()
            val missing = messages.flatMap { it.calls }.filter { it.id !in results }.map { Msg("tool", "No se llegó a hacer.", history.now(), callId = it.id, failed = true) }
            return messages + missing + Msg("assistant", said.ifBlank { "La respuesta quedó cortada." }, history.now())
        }
    }

    @Synchronized fun ask(text: String, out: Stream, deep: Boolean = false, images: List<String> = emptyList()): Reply {
        val turn = Turn(text, deep, images); val said = StringBuilder(); val links = LinkedHashMap<String, String>()
        var last: Pick? = null
        fun say(s: String) { if (s.isNotBlank()) { if (said.isNotEmpty()) said.append('\n'); said.append(s.trim()) } }
        try {
            repeat(MAX_STEPS) {
                val (who, a) = step(turn, last, out); last = who
                a.links.forEach { (t, u) -> links.putIfAbsent(u, t) }
                say(a.text)
                turn.messages += Msg("assistant", a.text, history.now(), a.calls, provider = who.tag, raw = a.raw, images = if (a.calls.isEmpty()) turn.shown.toList() else emptyList())
                if (a.calls.isEmpty()) {
                    history.add(kept(turn.messages))
                    return Reply(said.toString(), links.map { it.value to it.key }.take(4), turn.shown.toList())
                }
                a.calls.forEach { c ->
                    if (out.cancelled()) throw Cancelled()
                    turn.messages += run(c, who, turn, out, links)
                }
            }
            throw AdaError("Me enredé con eso y no lo pude terminar.")
        } catch (e: Throwable) {
            if (turn.done.isNotEmpty()) runCatching { history.add(kept(turn.salvage(said.toString()))) }
            if (out.cancelled()) throw Cancelled()
            // Que nadie la tome por no hecha y la repita.
            if (e is Unavailable && turn.done.keys.any { k -> !k.startsWith(WebSearch.NAME) && FREE.none { k.startsWith(it) } }) throw AdaError("Eso lo hice, pero me quedé sin conexión para contestarte.".takeIf { e.offline } ?: "Eso lo hice, pero no llegué a contestarte.")
            throw e
        } finally {
            live.clear()
        }
    }

    private fun kept(l: List<Msg>) = l.map { m -> Glance.forget(m.text).let { if (it == m.text) m else m.copy(text = it) } }

    private fun run(c: Call, who: Pick, turn: Turn, out: Stream, links: MutableMap<String, String>): Msg {
        fun result(text: String, failed: Boolean = false) = Msg("tool", text, history.now(), callId = c.id, failed = failed)
        val input = c.input() ?: return result("Los datos llegaron mal armados. Mandalos de nuevo como JSON.", true)
        val same = c.name + canonical(input)
        // Si cambió la IA a mitad de camino, la nueva no vuelve a hacer lo que ya hizo la anterior.
        turn.done[same]?.takeIf { it.by != who.tag && c.name !in FREE }?.let { return result("Eso ya estaba hecho, no se repitió. Resultado: ${it.result}") }
        return try {
            val r = if (c.name == WebSearch.NAME && search != null) {
                out.onStatus("Buscando en internet…")
                search.run(input).also { r -> r.links.take(3).forEach { (t, u) -> links.putIfAbsent(u, t) } }.text
            } else tools.run(c.name, input)
            val pics = tools.pictures(); turn.shown += pics.map { it.name }.filter { it !in turn.shown }
            turn.done[same] = Done(who.tag, r); result(r).copy(images = pics.filter { it.look }.map { it.name })
        } catch (e: Exception) {
            if (e !is Cancelled) log("acción ${c.name}: ${e.message ?: e.javaClass.simpleName}")
            result(e.message ?: "No se pudo hacer.", true)
        }
    }

    /** Primero el modelo principal de cada IA, en el orden elegido; después, los de repuesto. */
    private fun picks(prefer: Pick?, deep: Boolean, chosen: String, visual: Boolean = false): List<Pick> {
        val all = providers(); val most = all.maxOfOrNull { it.models.size } ?: 0
        val list = (0 until most).flatMap { i -> all.mapNotNull { p -> p.models.getOrNull(i)?.let { Pick(p, it) } } }
        if (visual) return list.sortedBy { (if (Sight.sees(it.model)) 0 else 10) + (if (it.tag == prefer?.tag) 0 else if (it.tag == chosen) 1 else 2) }
        return list.sortedBy { if (it.tag == prefer?.tag) 0 else if (deep && Deep.isDeep(it.model)) 1 else if (it.tag == chosen) 2 else 3 }
    }

    private fun blocked(k: Pick) = cool.get(k.id) ?: cool.get(k.tag)

    private fun step(turn: Turn, prefer: Pick?, out: Stream): Pair<Pick, Answer> {
        val every = picks(prefer, turn.deep, turn.choice.tag, turn.visual())
        // Lo que se acaba de mandar lo tiene que mirar alguien que vea; si no, inventaría.
        val all = if (turn.images.isEmpty()) every else every.filter { Sight.sees(it.model) }
        if (all.isEmpty() && every.isNotEmpty()) throw Unavailable(false, "Para mirar imágenes necesito conectar Gemini, Cloudflare, OpenRouter o Claude. Las que tenés ahora solo leen texto.", true)
        if (all.isEmpty()) throw Unavailable(false, "Todavía no tengo ninguna inteligencia artificial cargada. Poné una clave gratis en Ajustes y empezamos.", true)
        if (!online()) throw Unavailable(true, "No tengo conexión a internet.")
        val start = clock(); val noNet = LinkedHashMap<String, Pick>(); var tried = 0
        for (k in all) {
            if (blocked(k) != null || k.id in noNet) continue
            if (noNet.size >= 2 && noNet.size == tried) break
            if (tried > 0 && clock() - start > (if (turn.effort == Effort.HIGH) 3 * BUDGET else BUDGET)) break
            tried++
            var half = false; var again = false
            while (true) {
                if (out.cancelled()) throw Cancelled()
                var spoke = false
                val asked = clock()
                try {
                    val rivals = if (hedge <= 0 || half || again || turn.deep || Deep.isDeep(k.model) || turn.effort != Effort.FAST) emptyList() else all.dropWhile { it !== k }.drop(1).filter { it.id != k.id && it.id !in noNet && !it.p.spec.paid && blocked(it) == null }.distinctBy { it.id }.take(2)
                    if (rivals.isNotEmpty()) {
                        // Al que se eligió a mano se lo espera el doble.
                        val (who, a) = race(listOf(k) + rivals, if (k.tag == turn.choice.tag) hedge * 3 / 2 else hedge, turn, out) { spoke = true }
                        log("contesta ${who.tag}"); answering(who.p); return who to a
                    }
                    live += k.p
                    val a = k.p.chat(turn.request(k, half), object : Stream by out { override fun onText(delta: String) { if (delta.isNotBlank() && !spoke) { spoke = true; if (!Deep.isDeep(k.model) && turn.effort == Effort.FAST) timed(k.p, clock() - asked) }; out.onText(delta) } })
                    if (out.cancelled()) throw Cancelled()
                    // Otra contestó: lo de aquellas no era la conexión del teléfono.
                    noNet.values.forEach { cool.block(it.id, Kind.NETWORK, SHORT) }
                    log("contesta ${k.tag}"); answering(k.p)
                    return k to a
                } catch (f: Failure) {
                    if (out.cancelled()) throw Cancelled()
                    log("falla ${k.tag}: ${f.kind}")
                    if (!spoke && f.kind == Kind.CONTEXT && !half) { half = true; continue }
                    if (!spoke && f.kind == Kind.SERVER && !again && clock() - asked < 1500) { again = true; pause(700); continue }
                    if (f.kind == Kind.NETWORK) noNet[k.id] = k else penalize(k, f)
                    if (spoke) throw AdaError("Se me cortó la respuesta. Pedímelo de nuevo.")
                    break
                }
            }
        }
        throw nobody(all, noNet.isNotEmpty() && noNet.size == tried)
    }

    /** Un intento dentro de la carrera. */
    private class Lane(val k: Pick) { val began = System.nanoTime(); fun ms() = (System.nanoTime() - began) / 1_000_000; @Volatile var over = false }

    /**
     * Le pregunta a la primera; si tarda, también a las que siguen, y se queda con la que arranque antes. Las demás se cortan.
     * Nadie repite nada: las acciones se hacen después, con la respuesta ya elegida. Si fallan todas, lanza la falla de la primera.
     */
    private fun race(ks: List<Pick>, hedge: Long, turn: Turn, out: Stream, spoke: () -> Unit): Pair<Pick, Answer> {
        val won = java.util.concurrent.atomic.AtomicReference<Lane?>(); val ends = java.util.concurrent.LinkedBlockingQueue<Pair<Lane, Result<Answer>>>()
        val lanes = ArrayList<Lane>(); var first: Failure? = null
        fun start(k: Pick) {
            val request = turn.request(k, false); val l = Lane(k); lanes += l; live += k.p; if (lanes.size > 1) log("tarda, pruebo también ${k.tag}")
            fun mine() = won.compareAndSet(null, l).also { if (it) { spoke(); timed(k.p, l.ms()) } } || won.get() === l
            pool.execute { ends += l to runCatching { k.p.chat(request, object : Stream {
                override fun onText(delta: String) { if (delta.isBlank() && won.get() == null) return; if (mine()) out.onText(delta) }
                override fun onStatus(status: String) { if (mine()) out.onStatus(status) }
                override fun cancelled() = out.cancelled() || won.get().let { it != null && it !== l }
            }) } }
        }
        fun drop(but: Lane?) { val l = lanes.filter { it !== but && !it.over }; if (l.isNotEmpty()) pool.execute { l.forEach { it.k.p.abort() } }; lanes.forEach { if (it !== but) live -= it.k.p } }
        start(ks[0])
        while (true) {
            val e = ends.poll(if (won.get() == null && lanes.size < ks.size) hedge else 60_000, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (out.cancelled()) { drop(null); throw Cancelled() }
            if (e == null) { if (won.get() == null && lanes.size < ks.size) start(ks[lanes.size]); continue }
            val (l, r) = e; l.over = true; val w = won.get()
            if (w != null && w !== l) continue
            r.onSuccess { a -> if (w != null || won.compareAndSet(null, l)) { drop(l); lanes.filter { it !== l && !it.over }.forEach { timed(it.k.p, it.ms()) }
                first?.let { log("falla ${ks[0].tag}: ${it.kind}"); penalize(ks[0], it) }; return l.k to a } }
            val f = r.exceptionOrNull() ?: continue
            if (f !is Failure) { drop(null); throw f }
            if (l === lanes[0]) { first = f; if (w == null && lanes.size == 1) throw f }
            if (w === l) { drop(l); if (l !== lanes[0]) { log("falla ${l.k.tag}: ${f.kind}"); if (f.kind != Kind.NETWORK) penalize(l.k, f) }; if (l === lanes[0]) throw f; throw AdaError("Se me cortó la respuesta. Pedímelo de nuevo.") }
            if (l !== lanes[0]) { log("falla ${l.k.tag}: ${f.kind}"); if (f.kind != Kind.NETWORK) penalize(l.k, f) }
            if (lanes.all { it.over }) { if (lanes.size < ks.size) start(ks[lanes.size]) else throw first!! }
        }
    }

    private fun penalize(k: Pick, f: Failure) {
        val whole = if (k.p.spec.shared) k.id else k.tag
        when (f.kind) {
            Kind.AUTH -> cool.block(k.id, f.kind, Cooldowns.FOREVER)
            Kind.CREDIT -> cool.block(k.id, f.kind, 6 * HOUR)
            Kind.RATE -> cool.block(whole, f.kind, (f.wait ?: 60_000).coerceIn(1_000, 24 * HOUR))
            Kind.DAILY -> cool.block(whole, f.kind, (f.wait ?: HOUR).coerceIn(60_000, 25 * HOUR))
            Kind.MODEL -> { cool.block(k.tag, f.kind, 24 * HOUR); modelGone(k.p) }
            Kind.CONTEXT -> {}
            else -> cool.block(k.id, f.kind, SHORT)
        }
    }

    private fun nobody(all: List<Pick>, network: Boolean): Unavailable {
        if (network) return Unavailable(true, "No tengo conexión a internet.")
        val blocks = all.map { blocked(it) }
        if (blocks.all { it?.kind == Kind.AUTH }) return Unavailable(false, "Las claves que cargaste no funcionan. Revisalas en Ajustes.", true)
        val back = blocks.filterNotNull().filter { it.until != Cooldowns.FOREVER }
        val limit = back.filter { it.kind == Kind.RATE || it.kind == Kind.DAILY }
        if (limit.isNotEmpty() && limit.size == back.size) {
            val t = limit.minOf { it.until }
            return Unavailable(false, if (t - clock() < 2 * 60_000) "Llegué al límite de pedidos por minuto. Probá en un ratito." else "Se me terminó el cupo por ahora. Vuelvo a tener a las ${hour(t)}.")
        }
        return Unavailable(false, "Ninguna de las inteligencias artificiales me está contestando. Probá en un rato.")
    }

    /** Resume lo viejo cuando la charla se alarga. Si nadie puede, el historial se recorta solo al enviarlo. */
    fun tidy() {
        val old = history.old() ?: return
        quiet(History.SUMMARY_PROMPT, history.summaryRequest(old), "resume")?.let { history.summarized(it, old) }
    }

    /** Un pedido que la persona no ve, a la primera IA que pueda. */
    fun quiet(system: String, text: String, what: String): String? {
        val ask = listOf(Msg("user", text, clock()))
        for (p in providers().sortedBy { it.spec.paid }) {
            val k = Pick(p, p.light); if (blocked(k) != null) continue
            try {
                val a = p.chat(Request(system, ask, JSONArray(), k.model, maxTokens = 1500), object : Stream { override fun onText(delta: String) {}; override fun onStatus(status: String) {}; override fun cancelled() = false })
                log("$what ${k.tag}"); return a.text
            } catch (f: Failure) {
                log("no $what ${k.tag}: ${f.kind}")
                if (f.kind == Kind.NETWORK) return null
                penalize(k, f)
            }
        }
        return null
    }

    companion object {
        /** Mirar y moverse por la pantalla se puede repetir: no cambia nada. */
        private val FREE = setOf("ver_pantalla", "mirar_pantalla", "deslizar", "buscar_en_charlas", "leer_charla", "leer_archivo", "mostrar_imagenes", "mostrar_canciones", "ver_habitos", "ver_conexion", "ver_correo", "leer_correo")
        private const val MAX_STEPS = 20
        private val pool = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "ada-ia").apply { isDaemon = true } }
        private const val MAX_IMAGES = 4
        private const val SHORT = 30_000L
        private const val HOUR = 3_600_000L
        /** Pasado esto sin respuesta, es mejor avisar que seguir probando. */
        private const val BUDGET = 40_000L

        /** «Anda», «Clave inválida»… para el botón Probar. */
        fun check(p: Provider): String = try {
            p.chat(Request("", listOf(Msg("user", "Contestá solo: ok", System.currentTimeMillis())), JSONArray(), p.models.first(), maxTokens = 1024),
                object : Stream { override fun onText(delta: String) {}; override fun onStatus(status: String) {}; override fun cancelled() = false })
            OK
        } catch (f: Failure) { describe(f.kind) + if (f.said != null && f.kind in listOf(Kind.AUTH, Kind.BAD, Kind.MODEL)) ". Motivo: ${f.said}" else "" }

        const val OK = "Anda"
        fun describe(k: Kind) = when (k) {
            Kind.AUTH -> "Clave inválida"; Kind.RATE, Kind.DAILY -> "Límite alcanzado"; Kind.CREDIT -> "Sin saldo"; Kind.NETWORK -> "Sin conexión"
            Kind.MODEL -> "El modelo no está disponible"; else -> "No contesta"
        }

        private fun canonical(v: Any?): String = when (v) {
            is JSONObject -> v.keys().asSequence().sorted().joinToString(",", "{", "}") { "$it:${canonical(v.get(it))}" }
            is JSONArray -> (0 until v.length()).joinToString(",", "[", "]") { canonical(v.get(it)) }
            else -> v.toString()
        }
    }
}
