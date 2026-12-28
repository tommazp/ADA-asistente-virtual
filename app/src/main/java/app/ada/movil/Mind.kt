package app.ada.movil

import app.ada.movil.core.ElevenLabs
import app.ada.movil.core.Finder
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import app.ada.movil.core.Claude
import app.ada.movil.core.*
import app.ada.movil.core.Prompt
import app.ada.movil.core.Setup
import app.ada.movil.core.SentenceCutter
import app.ada.movil.core.llm.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

/** Junta lo que ADA necesita para pensar: las IA cargadas, la charla y su copia. Hay una sola en toda la app. */
class Mind private constructor(private val app: Context) {
    private val store = Store(app)
    private val pool = Executors.newSingleThreadScheduledExecutor()
    private val es = Locale("es", "AR")
    val db = HistoryDb(app)
    val cooldowns = Cooldowns({ store.cooldowns }, { store.cooldowns = it })
    val sync = Sync(store, db, pool, { Book.get(app) }) { showOld() }
    val courier = Courier(app, store)
    val photos = Photos(app)
    val files = Files(app, photos)
    val remote = Remote({ sync.cloud() }, { store.deviceCode.takeIf { it.isNotEmpty() && sync.signedIn() }?.let(Link::key) })
    val art = Pictures({ store.searchKey }, store.testServer?.let { "$it/tavily" } ?: WebSearch.BASE, store.testServer?.let { "$it/commons" } ?: Pictures.COMMONS, store.testServer != null)
    val finder = Finder({ store.youtubeKey }, { store.searchKey }, { store.found }, { store.found = it }, store.testServer?.let { "$it/youtube" } ?: Finder.YT, store.testServer?.let { "$it/tavily" } ?: WebSearch.BASE)
    /** Reconoce canciones. El audio pasa de la memoria a la conexión: no se guarda. */
    val tune = Tune({ store.auddKey }, { store.acrKey.split('\n').takeIf { it.size == 3 }?.let { Tune.Acr(it[0], it[1], it[2]) } }, ::listen,
        store.testServer?.let { "$it/audd" } ?: "https://api.audd.io/", store.testServer?.let { "$it/acr" }, store.testServer?.let { "$it/deezer" } ?: "https://api.deezer.com", store.testServer?.let { "$it/letras" } ?: "https://lrclib.net/api")
    val apps = Apps(store)
    val phone = Phone(app, store, courier, finder, db, photos, art, remote, files, ::stamp, apps)
    val post = Post(app, store, sync, pool)
    val weather = Weather({ store.city }, store.testServer?.let { "$it/clima" }, keep = { store.skyKept = it; Widgets.sky(app) })
    val butler = Butler(app, store, post, weather) { phone.consent }
    val speed = Speed({ store.speeds }, { store.speeds = it })
    @Volatile private var ready: List<Provider>? = null

    private val history = History(db)
    val web = WebSearch({ store.searchKey }, store.testServer?.let { "$it/tavily" } ?: WebSearch.BASE)
    private fun manner() = Prompt.system(store.name, store.memories, if (store.learns) store.bond else "", store.deviceNames, others(), store.opened, Book.get(app).habits.brief(), Shelf.get(app).desk.brief(System.currentTimeMillis()), store.mode.style, store.length, apps.all.map { it.label }, apps.mail() != null)
    /** ¿Se puede charlar en vivo ahora? */
    fun live() = store.live && usable("gemini") && online()
    /** Todo lo que tiene que saber para charlar en vivo. [greeted]: con qué atendió. */
    fun liveBrief(greeted: String, duet: Int): String {
        val last = db.shown(14).joinToString("\n") { (if (it.role == "user") "${store.name.ifBlank { "La persona" }}: " else "Vos: ") + Attach.said(it.text).replace(Regex("\\s+"), " ").take(500) }
        return history.system(manner()) + "\n\n" + Prompt.live(stamp(System.currentTimeMillis()), greeted, last, duet)
    }
    val router = Router(
        { line() },
        history, cooldowns, phone, web,
        { manner() }, ::online, hour = ::hour, log = ::log,
        answering = { store.answering = it.spec.id }, timed = { p, ms -> speed.note(p.spec.id, ms) }, modelGone = { if (it.spec.id == "openrouter") pool.execute { refreshFree() } },
        choice = { val m = chosen(); Choice(m?.tag.orEmpty(), store.effort) }, photo = { photos.base64(it) }, hedge = 1900,
    )

    init { phone.butler = butler; Tint.now = Tint.of(store.tint); Report.start(app); db.chat = store.chat }

    private fun log(t: String) {
        Log.i("ADA", t)
        if (t.startsWith("falla ") || t.startsWith("no ")) Report.note(Faults.AI, t.removePrefix("falla "))
        // Que la persona diga que no, no es un error. Del motivo queda solo el principio.
        else if (t.startsWith("acción ") && "a persona" !in t && "ya no está" !in t && "mirar_pantalla" !in t) Report.note(Faults.ACTION, t.removePrefix("acción ").substringBefore(". ").take(140))
    }

    // ---- Charlas ----

    /** Los temas de las demás charlas, para que sepa de cuál le hablan. */
    private fun others(): List<String> = db.chats().filter { it.id != db.chat }.take(12).map { c -> "«${c.title}»" + (db.summary(c.id)?.text?.replace('\n', ' ')?.take(160)?.let { ": $it" } ?: "") }

    /** Abre una charla. Espera a que la IA suelte la anterior, así que va fuera del hilo de la pantalla. */
    fun open(id: String) = synchronized(router) { db.chat = id; store.chat = id; State.update { copy(chat = id, messages = shown(), partial = "") } }
    fun fresh() { if (db.shown(1).isNotEmpty() || db.chats().any { it.id == db.chat }) open(UUID.randomUUID().toString()) else open(db.chat) }
    fun remove(id: String) {
        if (sync.signedIn()) store.cloudGone += "=$id"
        synchronized(router) { db.remove(id); if (id == db.chat) open(db.chats().firstOrNull()?.id ?: UUID.randomUUID().toString()) }
        pool.execute { tidyFiles(0) }; sync.soon()
    }
    fun rename(id: String, title: String) = db.rename(id, title.trim().take(60).ifEmpty { Titles.EMPTY })
    /** «Charla nueva», «volvé a la charla del viaje»: null si no se refería a eso. */
    fun visit(said: String): String? {
        val w = Titles.order(said) ?: return null
        if (w.isEmpty()) { fresh(); return "Dale, empezamos de cero." }
        val c = Titles.pick(db.chats(), w) { it.title } ?: return null
        open(c.id); return "Listo, volvimos a ${c.title}."
    }
    /** Una charla entera, para llevársela en un archivo. */
    fun export(id: String): String { val t = db.chats().firstOrNull { it.id == id }?.title ?: Titles.EMPTY; val f = SimpleDateFormat("d/M/yyyy HH:mm", es)
        return "# $t\n\n" + db.of(id).joinToString("\n\n") { m -> "**${if (m.role == "user") store.name.ifBlank { "Yo" } else "ADA"}, ${f.format(Date(m.at))}**\n\n" + Attach.said(m.text).ifBlank { "[Imagen]" } + m.images.filter(Attach::isFile).joinToString("") { "\n\n[Archivo: ${Attach.name(it)}]" } + Song.all(m.images).joinToString("") { "\n\n[Canción: ${it.name}]" } } }
    private fun tidyFiles(age: Long = 24 * 3_600_000L) { val k = db.photos(); photos.forgetScreens(); photos.clean(k, age); files.clean(k, age) }

    private fun line(): List<Provider> {
        val all = ready ?: store.order.filter { usable(it) }.map { provider(it) }.also { ready = it }
        if (!store.fastest) return all
        return speed.order(all.map { it.spec.id }) { Specs.of(it).paid }.map { id -> all.first { it.spec.id == id } }
    }

    /** Anota en la charla algo que se resolvió sin ninguna IA, para que después sepan de qué se habló. */
    /** Fotos de ejemplo para lo que se acaba de contestar, si el tema las pide. Tarda, así que va aparte. */
    fun examples(asked: String, answer: String): List<String> = runCatching {
        if (!Examples.maybe(asked, answer)) return emptyList()
        val what = Examples.read(router.quiet(Examples.PROMPT, Examples.request(asked, answer), "ejemplos")) ?: return emptyList()
        phone.gather(what, Examples.COUNT).map { it.first }
    }.getOrDefault(emptyList())
    fun note(said: String, answer: String, images: List<String> = emptyList()) = history.add(listOf(Msg("user", said, history.now()), Msg("assistant", answer, history.now(), images = images)))

    /** Dijo algo sin que se lo pidieran. */
    fun said(answer: String, images: List<String> = emptyList()) = history.add(listOf(Msg("assistant", answer, history.now(), images = images)))

    /** Cambió algo en Ajustes. */
    fun reload() { ready = null }

    fun start() { pool.execute { showOld(); refreshFree(onlyIfOld = true); tidyFiles(); if (store.deviceCode.isNotEmpty() && sync.signedIn()) runCatching { phone.devices() } }; sync.soon() }

    /** Lo que puede esperar a que haya contestado. */
    fun after(said: String = "") { store.opened = ""; pool.execute { router.tidy(); photos.forgetScreens(); runCatching { learn(Bond.feedback(said)) }.onFailure { Log.w("ADA", "vínculo: ${it.javaClass.simpleName}") } }; sync.soon() }

    /** Algo para decir por iniciativa propia, o null. [silence]: están charlando y la persona se quedó callada. Tarda: va fuera del hilo de la pantalla. */
    fun spark(silence: Boolean): String? {
        val before = store.sparks; val moment = SimpleDateFormat("EEEE d 'de' MMMM, HH:mm", es).format(Date())
        val r = router.quiet(Spark.PROMPT, Spark.request(store.name, if (store.learns) store.bond else "", store.memories, db.shown(14).map { it.copy(text = Attach.said(it.text)) }, moment, silence, before, listOf(Book.get(app).habits.brief(), Shelf.get(app).desk.brief(System.currentTimeMillis())).filter { it.isNotEmpty() }.joinToString("\n")), "iniciativa") ?: return null
        return Spark.read(r, before)
    }
    /** Ya lo dijo: queda en la charla como cualquier otra cosa que dijo. */
    fun sparked(s: String) { store.sparks = (store.sparks + s).takeLast(12); store.opened = s; history.add(listOf(Msg("assistant", s, history.now()))) }

    /** Cada tanto relee lo último que hablaron y ajusta cómo es ADA con esta persona. */
    fun learn(now: Boolean = false) {
        if (!store.learns) return
        val talk = db.since(store.bondUntil, 40).map { it.copy(text = Attach.said(it.text)) }; if (talk.count { it.role == "user" } < (if (now) 1 else Bond.EVERY)) return
        val before = store.bond; val known = store.memories
        val said = router.quiet(Bond.PROMPT, Bond.request(before, known, talk), "vínculo") ?: return
        // Si no se entendió la respuesta, no se insiste con lo mismo.
        val r = Bond.read(said, known); store.bondUntil = talk.last().at; if (r == null || store.bond != before) return
        store.bond = r.bond; if (r.facts.isNotEmpty()) store.memories = (store.memories + r.facts).distinct().takeLast(80)
        sync.soon()
    }

    fun has(id: String) = store.providerKey(id).isNotEmpty() && (id != "cloudflare" || store.account.isNotEmpty())
    /** ¿Hay alguna IA cargada que entienda imágenes? */
    fun sees() = line().any { p -> p.models.any(Sight::sees) }
    fun usable(id: String) = has(id) && id !in store.off && !(store.avoidTraining && Specs.of(id).trains)

    // ---- Elegir modelo ----

    private fun modelsOf(id: String) = if (id == "claude") Store.MODELS.map { it.second } else provider(id).models
    /** Los que se pueden elegir con las claves cargadas. */
    fun models(): List<Model> = store.order.filter { usable(it) }.flatMap { id -> modelsOf(id).map { Models.of(id, it) } }
    /** El elegido, si todavía se puede usar; si no, elige ADA. */
    fun chosen(): Model? = store.chosen.takeIf { it.isNotEmpty() }?.let { c -> val id = c.substringBefore('|'); if (Specs.all.any { it.id == id } && usable(id) && c.substringAfter('|') in modelsOf(id)) Models.of(id, c.substringAfter('|')) else null }
    fun effort(): Effort? = Models.effort(chosen()?.provider, store.effort)
    fun choose(m: Model?) { if (m?.provider == "claude") store.model = m.id; store.chosen = m?.tag.orEmpty(); reload() }

    /** «Usá Nemotron», «poné esfuerzo alto»: lo cambia y cuenta qué quedó. */
    fun setup(s: Setup): String? {
        if (s.connect != null || s.list) return null
        s.model?.let { w ->
            if (w == "auto") choose(null) else {
                val m = models().firstOrNull { it.provider == w && (w != "claude" || it.id == store.model) } ?: models().firstOrNull { it.id == w || it.id.substringAfterLast('/').startsWith(w) }
                if (m == null) { val id = Specs.all.firstOrNull { s0 -> s0.id == w || s0.models.any { w in it } }?.id ?: if (w.startsWith("claude")) "claude" else "nvidia"
                    return if (has(id)) "Ese modelo no lo puedo usar ahora. Fijate en Ajustes si ${Specs.of(id).label} está apagado." else "Para eso falta conectar ${Specs.of(id).label}. Decime «conectar ${Specs.of(id).label.substringBefore(" (")}» y te muestro cómo." }
                choose(m)
            }
        }
        s.effort?.let { store.effort = it }
        val m = chosen(); val e = effort(); val who = if (m == null) "elijo yo el modelo" else "uso ${m.name}"
        return (if (s.asks) "Ahora " else "Listo, ahora ") + who + (if (e == null) (if (s.effort != null) ". Ese modelo no deja elegir el esfuerzo" else "") else ", con esfuerzo ${e.label.lowercase()}") + "."
    }

    /** ¿Hay cargada alguna clave que dé Nemotron Ultra? */
    fun canDeep() = store.order.any { usable(it) && provider(it).models.any(Deep::isDeep) }

    private fun provider(id: String): Provider {
        val s = Specs.of(id); val base = store.testServer?.let { "$it/$id" } ?: s.base.replace("{cuenta}", store.account); val key = store.providerKey(id)
        if (id == "claude") return Claude(key, store.model, base, ::stamp)
        return OpenAiCompat(s, key, base, store.freeModels.takeIf { id == "openrouter" && it.isNotEmpty() } ?: s.models, ::stamp)
    }

    /** Hace un pedido mínimo. Tarda: va fuera del hilo de la pantalla. */
    fun test(id: String): String {
        if (id == "cloudflare" && store.account.isEmpty()) return "Falta el número de cuenta"
        val r = Router.check(provider(id))
        if (r == Router.OK) cooldowns.clear(id) else if (r.startsWith(Router.describe(Kind.AUTH))) cooldowns.block(id, Kind.AUTH, Cooldowns.FOREVER)
        // Con el número de cuenta equivocado, Cloudflare dice que esa dirección no existe.
        return if (id == "cloudflare" && r.startsWith(Router.describe(Kind.MODEL))) "Revisá el número de cuenta" else r
    }

    /** Gemini es la única de las gratis que escucha audio. null si no está conectada o no contestó. */
    private fun listen(wav: ByteArray, ask: String): String? {
        if (!usable("gemini")) return null
        val p = provider("gemini") as OpenAiCompat
        for (m in Specs.of("gemini").models) {
            if (cooldowns.get("gemini|$m") != null || cooldowns.get("gemini") != null) continue
            runCatching { p.hear(m, wav, ask) }.onFailure { log("no canción $m: ${it.javaClass.simpleName}") }.getOrNull()?.let { return it }
        }
        return null
    }

    /** Consulta mínima que no gasta créditos. Una clave puede servir para hablar y no para esto. */
    fun testVoice(): String {
        val c = URL((store.testServer ?: ElevenLabs.BASE) + "/v1/models").openConnection() as HttpURLConnection
        return try { c.connectTimeout = 5000; c.readTimeout = 8000; c.instanceFollowRedirects = false; c.setRequestProperty("xi-api-key", store.voiceKey)
            when (c.responseCode) { 200 -> Router.OK; 401 -> if ("permission" in (c.errorStream?.use { it.readBytes().decodeToString() } ?: "")) Router.OK else "Clave inválida"; 403 -> Router.OK; else -> "No contesta" }
        } catch (e: java.io.IOException) { "Sin conexión" } finally { c.disconnect() }
    }

    fun testSearch(): String = try { WebSearch({ store.searchKey }, store.testServer?.let { "$it/tavily" } ?: WebSearch.BASE).run(JSONObject().put("consulta", "hora en Buenos Aires")); Router.OK } catch (e: IllegalArgumentException) { e.message!! }

    @Volatile private var warmed = 0L
    /** Mientras la persona todavía habla, abre las conexiones que va a usar, sin mandar nada. */
    fun warm() {
        if (store.testServer != null || System.currentTimeMillis() - warmed < 30_000) return
        warmed = System.currentTimeMillis()
        val next = (chosen()?.provider?.let { id -> line().firstOrNull { it.spec.id == id } } ?: line().firstOrNull())?.spec?.base
        for (u in listOfNotNull(next, Finder.YT.takeIf { store.youtubeKey.isNotEmpty() }, ElevenLabs.BASE.takeIf { store.voiceKey.isNotEmpty() })) Thread {
            runCatching { val b = URL(u); (URL(b.protocol, b.host, "/").openConnection() as HttpURLConnection).run { requestMethod = "HEAD"; instanceFollowRedirects = false; connectTimeout = 3000; readTimeout = 3000; responseCode; (errorStream ?: inputStream)?.close() } }
        }.start()
    }

    /** Una línea para Ajustes. */
    fun status(id: String): String {
        val s = Specs.of(id)
        if (!has(id)) return "Sin clave. ${s.limit}"
        if (store.avoidTraining && s.trains) return "No se usa: entrena con tus datos."
        val b = cooldowns.of(id, provider(id).models) ?: return "Lista. ${s.limit}"
        return when (b.kind) {
            Kind.AUTH -> "Revisar clave."
            Kind.CREDIT -> "Sin saldo."
            Kind.RATE, Kind.DAILY -> "Llegó a su límite. Vuelve a las ${hour(b.until)}."
            else -> "No contestó recién. Pruebo de nuevo en un momento."
        }
    }

    fun forgetChat() { synchronized(router) { db.clear(); db.chat = ""; store.chat = "" }; pool.execute { photos.clean(emptySet(), 0); files.clean(emptySet(), 0) }; store.cloudGone = emptyList(); store.cloudWipe = sync.signedIn(); State.update { copy(messages = emptyList(), chat = "") }; sync.soon() }

    fun offline(text: String): String? = Offline.answer(text, phone, { val d = Date(); SimpleDateFormat("H:mm", es).format(d).let { if (it.startsWith("1:")) "Es la $it." else "Son las $it." } }, { "Hoy es ${SimpleDateFormat("EEEE d 'de' MMMM", es).format(Date())}." })

    private fun shown() = db.marks().let { k -> db.shown(40).map { Message(it.role == "user", if (it.role == "user") Attach.said(it.text) else SentenceCutter.unstamp(it.text), images = it.images, mark = k[it.id].orEmpty()) } }
    private fun showOld() { State.update { copy(chat = db.chat) }; State.restore(shown()) }

    private fun online(): Boolean {
        if (store.testServer != null) return true
        val m = app.getSystemService(ConnectivityManager::class.java)
        return m.getNetworkCapabilities(m.activeNetwork ?: return false)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private var refreshed = 0L
    private fun refreshFree(onlyIfOld: Boolean = false) {
        if (!usable("openrouter") || System.currentTimeMillis() - refreshed < (if (onlyIfOld) 24 else 1) * 3_600_000L) return
        refreshed = System.currentTimeMillis()
        runCatching {
            val c = URL((store.testServer?.let { "$it/openrouter" } ?: Specs.of("openrouter").base) + "/models").openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 20000
            try { FreeModels.pick(c.inputStream.use { it.readBytes().decodeToString() }, Specs.of("openrouter").models, System.currentTimeMillis()) } finally { c.disconnect() }
        }.onSuccess { if (it.isNotEmpty() && it != store.freeModels) { store.freeModels = it; reload() } }.onFailure { Log.w("ADA", "modelos gratis: ${it.javaClass.simpleName}") }
    }

    private fun stamp(at: Long) = SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy, HH:mm", es).format(Date(at)) + ", zona " + TimeZone.getDefault().id
    private fun hour(at: Long): String { val day = SimpleDateFormat("yyyyDDD", es); val h = SimpleDateFormat("H:mm", es).format(Date(at)); return if (day.format(Date(at)) == day.format(Date())) h else "$h de mañana" }

    companion object {
        @Volatile private var one: Mind? = null
        fun get(c: Context): Mind = one ?: synchronized(this) { one ?: Mind(c.applicationContext).also { one = it } }
    }
}
