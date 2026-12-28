package app.ada.movil

import android.os.SystemClock
import app.ada.movil.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/** Un pedacito de micrófono, ya sin la voz de ella. [person]: se oye a alguien. [sure]: lo que se oye es de fiar. */
class Heard(val audio: FloatArray, val person: Boolean, val sure: Boolean)

/**
 * Una llamada en vivo: el micrófono va directo a Gemini y su voz vuelve sin pasar por texto.
 * Vale solo mientras dura [turn]; apenas pasa otra cosa, se corta. Lo que hace con el teléfono sigue siendo de ADA.
 */
internal class Vivo(val turn: Int, private val host: Host, private val voice: Voice, private val store: Store) : Live.Out {
    interface Host {
        fun alive(turn: Int): Boolean
        fun show(p: Phase, text: String)
        /** Qué decirle de entrada, según el modelo. */
        fun setup(model: String): JSONObject
        fun run(name: String, input: JSONObject, asked: String): Result
        /** Quedó dicho: va a la charla guardada. */
        fun kept(said: String, answer: String, images: List<String>, cut: Boolean)
        /** Terminó bien. */
        fun finish(said: String)
        /** No se pudo seguir en vivo. [asked]: lo que pidió y quedó sin contestar. [heard]: lo que dijo antes de que abriera. */
        fun fail(why: Live.Trouble, asked: String, heard: List<Heard>)
        fun sounded(ms: Long)
        /** Está contestando una pregunta del teléfono. */
        fun asking(): Boolean
        /** Si está compartiendo la pantalla, la mira y la pasa. */
        fun eye(see: (String) -> Unit) {}
        /** Terminó de decir esto. true si era para el teléfono y no hay que contestar. */
        fun said(text: String): Boolean = false
    }
    class Result(val text: String, val ok: Boolean = true, /** Fotos para mostrarle a la persona. */ val images: List<String> = emptyList(), /** Lo que tiene que ver la IA, en base 64. */ val look: List<String> = emptyList(), /** Quedó algo sonando o a la vista: no sigue escuchando. */ val leaves: Boolean = false)

    private val live = Live(store.providerKey("gemini"), store.testServer?.let { it.replace("http://", "ws://") + "/vivo" } ?: Live.BASE, out = this)
    private val works = Executors.newSingleThreadExecutor()
    private val before = ArrayList<Heard>()
    private val zeros = FloatArray(512)
    private val heard = StringBuilder(); private val said = StringBuilder(); private val images = ArrayList<String>()
    private val dropped = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var flow: Voice.Flow? = null; private var mine: Message? = null
    private var count = 0; private var loud = 0
    @Volatile private var over = false; @Volatile private var busy = 0
    private val began = now(); @Volatile private var lastAt = began; @Volatile private var loudAt = 0L; @Volatile private var askedAt = 0L; @Volatile private var mutedAt = 0L
    /** Después de lo que está diciendo, se corta: se despidió o puso algo a sonar. */
    @Volatile var ending = false
    @Volatile private var everything = ""
    /** En este pedido ya hizo algo: si se corta, no se vuelve a pedir. */
    @Volatile private var acted = false
    /** Lo que venga de este turno no se dice. */ @Volatile private var skip = false
    @Volatile private var eyed = 0L
    private fun now() = SystemClock.elapsedRealtime()
    private val alive get() = !over && host.alive(turn)

    fun start() = live.start(host::setup)
    /** Lo que ya había dicho cuando se abrió. */
    fun first(audio: FloatArray) { val pad = FloatArray(audio.size + 16_000 * 7 / 10) { if (it < audio.size) audio[it] else 0f }; synchronized(before) { for (i in pad.indices step 512) before += Heard(FloatArray(512) { k -> pad.getOrElse(i + k) { 0f } }, true, true) }; loudAt = now(); lastAt = now() }

    fun hear(h: Heard) {
        if (!alive) return
        // Mientras suena su voz y todavía no se la puede restar bien, mejor silencio: se interrumpiría sola.
        val hers = State.now.phase == Phase.SPEAKING; val mute = !h.person || hers && !h.sure
        val a = if (mute) zeros else h.audio
        if (!mute) { var e = 0f; for (v in a) e += v * v; if (sqrt(e / a.size) > 0.015f) { loudAt = now(); loud++; if (loud == 6 && now() - eyed > 4000) { eyed = now(); host.eye { j -> if (alive && live.ready) live.see(j) } } } else loud = 0 }
        if (!live.ready) synchronized(before) { if (!live.ready) { before += Heard(a, h.person, h.sure); if (before.size > 600) before.removeAt(0); return } }
        // Lo que se guardó mientras abría lo manda onReady, siempre primero.
        synchronized(before) { live.hear(a) }
    }
    /** Le está hablando encima del saludo. */
    val over8 get() = loud >= 8

    /** Mira el reloj. Se llama seguido, haya o no micrófono. */
    fun tick() {
        if (!alive) return
        val n = now()
        if (State.now.muted) { if (mutedAt == 0L) { mutedAt = n; live.mute() } else if (n - mutedAt > 6 * 60_000) finish(); return }
        if (mutedAt > 0) { mutedAt = 0; lastAt = n }
        if (!live.ready) { if (n - began > 8_000) broken(Live.Trouble.NETWORK); return }
        if (busy > 0 || host.asking()) { lastAt = n; askedAt = if (askedAt > 0) n else 0; return }
        if (askedAt > 0 && n - maxOf(askedAt, loudAt, lastAt) > 15_000 || askedAt > 0 && n - askedAt > 40_000) { if (ending) finish() else broken(Live.Trouble.NETWORK); return }
        if (askedAt > 0 && State.now.phase == Phase.LISTENING && n - maxOf(loudAt, lastAt) > 400) host.show(Phase.THINKING, State.now.hearing.text)
        if (State.now.phase == Phase.LISTENING && askedAt == 0L && (n - maxOf(lastAt, loudAt) > QUIET || n - lastAt > 45_000)) finish()
    }

    fun close() { if (!claim()) return; synchronized(this) { if (said.isNotEmpty()) { voice.stop(); commit(true) } }; stop() }
    private fun stop() { live.close(); works.shutdownNow() }
    /** Se termina una sola vez, lo pida quien lo pida. */
    @Synchronized private fun claim() = alive.also { if (it) over = true }
    private fun finish() { if (!claim()) return; stop(); host.finish(everything) }
    private fun broken(why: Live.Trouble) { if (!claim()) return; val pending = synchronized(this) { if (said.isEmpty() && !acted) heard.toString().trim() else "" }; val early = synchronized(before) { if (live.ready) emptyList() else before.toList() }
        val talking = synchronized(this) { flow != null }; if (talking) commit(); stop(); host.fail(why, pending, early) }
    fun unlocked() { if (alive) live.tell("Listo, ya desbloqueé el celular. Hacé lo que te pedí.") }

    override fun onReady() { trouble = ""; synchronized(before) { before.forEach { live.hear(it.audio) }; before.clear() }; lastAt = now() }

    @Synchronized override fun onHeard(text: String) {
        if (!alive) return
        lastAt = now(); heard.append(text); val s = heard.toString().trim(); if (s.isEmpty()) return
        val m = mine
        if (m != null) { val x = m.with(text = s); mine = x; State.update { copy(said = s, messages = messages.map { if (it === m) x else it }) }; return }
        askedAt = now()
        State.update { copy(talking = true, hearing = hearing.next(s, false), said = "", reply = reply?.takeIf { it.cut }) }
        if (Wake.isStop(s)) { voice.stop(); finish() }
    }
    /** Empieza a contestar: lo que dijo la persona pasa a la charla. */
    private fun answering() { askedAt = 0; val s = heard.toString().trim()
        if (mine == null && s.isNotEmpty() && !skip && host.said(s)) { skip = true; heard.clear(); State.update { copy(hearing = Hearing(), talking = false) }; return }
        if (mine == null && s.isNotEmpty()) { val m = Message(true, s); mine = m; if (Wake.isGoodbye(s, true)) ending = true; State.update { copy(said = s, hearing = Hearing(), talking = false, reply = null, messages = (messages + m).takeLast(60)) } } }

    @Synchronized override fun onSound(pcm: ByteArray) {
        if (!alive || pcm.isEmpty()) return
        if (flow == null) answering(); if (skip) return
        val f = flow ?: run { voice.flow().also { flow = it; it.text(said.toString()); if (loudAt > 0) host.sounded(now() - loudAt); host.show(Phase.SPEAKING, said.toString()) } }
        lastAt = now(); f.push(pcm)
    }
    @Synchronized override fun onSaid(text: String) {
        if (!alive) return
        answering(); if (skip) return; lastAt = now(); said.append(text); val s = said.toString().trim(); flow?.text(s); State.update { copy(partial = s, saying = Live.tail(s)) }
    }
    @Synchronized override fun onCut() { if (!alive) return; skip = false; voice.stop(); commit(true); if (busy == 0) host.show(Phase.LISTENING, "Te escucho…"); lastAt = now() }

    @Synchronized override fun onTurn() {
        if (!alive || busy > 0) return
        if (skip) { skip = false; heard.clear(); askedAt = 0; lastAt = now(); if (State.now.phase != Phase.LISTENING) host.show(Phase.LISTENING, ""); return }
        val any = flow != null || said.isNotEmpty(); commit()
        // Lo oyó y eligió no contestar: no era para ella.
        if (!any) { askedAt = 0; if (State.now.phase == Phase.THINKING) host.show(Phase.LISTENING, "Te escucho…"); return }
        val n = ++count
        Thread({
            voice.awaitSilence()
            synchronized(this) { if (!alive || n != count || flow != null || busy > 0) return@Thread; lastAt = now(); loudAt = 0 }
            if (ending || !store.followUp) finish() else host.show(Phase.LISTENING, "Seguime contando…")
        }, "ada-vivo-turno").start()
    }

    /** Cierra el intercambio: a la pantalla y a la charla guardada. */
    private fun commit(cut: Boolean = false) {
        val f = flow; flow = null; f?.end(); askedAt = 0; count++
        val a = said.toString().trim(); val q = heard.toString().trim(); if (a.isEmpty() && images.isEmpty()) return
        val part = if (cut && f != null) voice.cut(f.id)?.said.orEmpty() else a; val pics = images.toList()
        val m = Message(false, if (cut) (if (part.isBlank()) "…" else "$part…") else a, images = pics, cut = cut)
        State.update { copy(messages = (messages + m).takeLast(60), partial = "", reply = m, saying = "") }
        host.kept(q, if (cut) part else a, pics, cut); if (q.isNotEmpty()) everything = "$everything\n$q".trim().takeLast(2000); acted = false
        heard.clear(); said.clear(); images.clear(); mine = null
    }

    override fun onCalls(calls: List<Live.Call>) {
        if (!alive) return
        val no = synchronized(this) { answering(); if (!skip) { flow?.end(); flow = null; busy++ }; skip }
        if (no) { live.answer(calls.map { it to JSONObject().put("error", "cancelado") }); return }
        acted = true
        try { works.execute {
            val done = ArrayList<Pair<Live.Call, JSONObject>>()
            try {
                for (c in calls) {
                    if (!alive) return@execute
                    if (c.id in dropped) continue
                    val r = try { host.run(c.name, c.input, synchronized(this) { heard.toString().trim() }) } catch (e: Cancelled) { return@execute } catch (e: Exception) { Result(e.message?.takeIf { e is IllegalArgumentException || e is AdaError } ?: "No se pudo hacer.", false) }
                    if (r.leaves) ending = true; acted = true
                    synchronized(this) { images += r.images.filter { it !in images } }; r.look.forEach(live::see)
                    done += c to JSONObject().put(if (r.ok) "result" else "error", r.text.take(8000))
                }
                if (alive) live.answer(done.filter { it.first.id !in dropped })
            } finally { synchronized(this) { busy--; lastAt = now(); if (heard.isNotEmpty()) askedAt = now() } }
        } } catch (e: java.util.concurrent.RejectedExecutionException) {}
    }
    override fun onDropped(ids: List<String>) { dropped += ids }
    override fun onEnd(why: Live.Trouble, ready: Boolean) = broken(why)

    companion object {
        /** Cuánto espera callada antes de dar por terminada la charla. */
        const val QUIET = 11_000L
        /** Hasta cuándo no conviene volver a probar. */
        @Volatile var until = 0L
        /** Por qué no anduvo la última vez, para mostrarlo en Ajustes. */
        @Volatile var trouble = ""
        fun rest(why: Live.Trouble) { until = SystemClock.elapsedRealtime() + when (why) { Live.Trouble.NETWORK -> 60_000L; Live.Trouble.OVER -> 0L; Live.Trouble.KEY -> 24 * 3_600_000L; else -> 3_600_000L } }

        /** Lo que siempre dice igual, con la misma voz de la charla en vivo. */
        fun clip(c: android.content.Context, voice: String, text: String): File {
            val h = java.security.MessageDigest.getInstance("SHA-256").digest("vivo|$voice|$text".toByteArray())
            return File(File(c.cacheDir, "voz").apply { mkdirs() }, "vivo-" + h.take(12).joinToString("") { "%02x".format(it) } + ".pcm")
        }

        /** Le hace decir una vez cada frase fija y la guarda, para que atienda al instante. Se frena si la persona la necesita. */
        fun rehearse(c: android.content.Context, store: Store, texts: List<String>, free: () -> Boolean, first: () -> Unit = {}): Live.Trouble? {
            val name = store.liveVoice; val left = texts.filter { !clip(c, name, it).exists() }; if (left.isEmpty()) return null
            val opened = CountDownLatch(1); var trouble: Live.Trouble? = null; val turns = java.util.concurrent.LinkedBlockingQueue<Boolean>()
            val pcm = java.io.ByteArrayOutputStream(); val words = StringBuilder()
            val l = Live(store.providerKey("gemini"), store.testServer?.let { it.replace("http://", "ws://") + "/vivo" } ?: Live.BASE, out = object : Live.Out {
                override fun onReady() = opened.countDown()
                override fun onSound(b: ByteArray) { synchronized(pcm) { pcm.write(b) } }
                override fun onSaid(text: String) { synchronized(pcm) { words.append(text) } }
                override fun onTurn() { turns.offer(true) }
                override fun onEnd(why: Live.Trouble, ready: Boolean) { trouble = why; opened.countDown(); turns.offer(false) }
            })
            l.start { m -> Live.setup(m, name, "Sos ADA, una asistente argentina, cálida y con chispa. Te paso frases y las decís en voz alta exactamente como están escritas, con acento rioplatense y tono de charla. No agregues, no contestes y no cambies ninguna palabra.") }
            try {
                if (!opened.await(12, TimeUnit.SECONDS)) return Live.Trouble.NETWORK
                var told = false
                for (t in left) {
                    if (trouble != null || !free() || store.liveVoice != name) break
                    synchronized(pcm) { pcm.reset(); words.clear() }; turns.clear(); l.tell("Decí exactamente: «$t»")
                    if (turns.poll(20, TimeUnit.SECONDS) != true) break
                    val (b, w) = synchronized(pcm) { pcm.toByteArray() to words.toString() }
                    // Si agregó algo o cambió una palabra, no se guarda.
                    if (b.size < Live.RATE / 2 || Wake.words(w) != Wake.words(t)) continue
                    val f = clip(c, name, t); val tmp = File(f.path + ".tmp"); tmp.writeBytes(b); tmp.renameTo(f)
                    if (!told) { told = true; first() }
                }
                return trouble
            } finally { l.close() }
        }
    }
}
