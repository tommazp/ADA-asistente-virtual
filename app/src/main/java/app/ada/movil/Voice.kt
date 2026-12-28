package app.ada.movil

import android.content.Context
import android.media.*
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.ada.movil.core.ElevenLabs
import app.ada.movil.core.Even
import app.ada.movil.core.Gauge
import app.ada.movil.core.Pace
import app.ada.movil.core.Played
import app.ada.movil.core.Packs
import app.ada.movil.core.Pauses
import app.ada.movil.core.Phrases
import app.ada.movil.core.Bites
import app.ada.movil.core.Runway
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.*

/**
 * La voz. Pide las frases a ElevenLabs por adelantado y las reproduce en
 * orden; si ElevenLabs no está o falla, sigue con la voz del sistema.
 */
class Voice(private val context: Context, private val store: Store, private val onProblem: (String?) -> Unit) {
    /** Para repetir algo más despacio. */
    @Volatile var slow = false
    private class Line(@Volatile var text: String, val turn: Int, /** Solo para no dejar un silencio: no es parte de la respuesta. */ val filler: Boolean = false) { @Volatile var rate = ElevenLabs.RATE; val audio = LinkedBlockingQueue<ByteArray>(); @Volatile var failed = false
        /** Cuándo empezó a armarse, y si ya está entera. */ @Volatile var began = 0L; @Volatile var whole = false; @Volatile var live = false
        /** Qué parte del reproductor ocupa, en muestras, para saber hasta dónde se la oyó. */
        @Volatile var out: Out? = null; @Volatile var start = 0L; @Volatile var end = -1L; @Volatile var spoken = false }

    /** La cortaron: qué se llegó a oír y qué quedó sin decir, desde la frase cortada. */
    class Cut(val said: String, val left: List<String>)
    /** Todo lo que va sonando, para sacárselo al micrófono. */
    val played = Played()
    /** Está hablando con la voz del sistema directamente: no se sabe qué suena, así que no se puede restar. */
    @Volatile var blind = false; private set
    private val even = Even()
    /** Lo que viene diciendo en esta respuesta. */
    private val script = ArrayList<Line>()
    private val cuts = LinkedHashMap<Int, Cut>()
    /** Empieza una respuesta. Lo que devuelve sirve para preguntar después si la cortaron. */
    @Synchronized fun open(): Int { script.clear(); return turn }
    val now get() = turn
    /** Ya le mandó audio al parlante, pero todavía no se sabe en qué momento está sonando. */
    val starting get() = out != null && !played.ready
    @Synchronized fun cut(id: Int): Cut? = cuts[id]

    private val runway = Runway(store.runway) { store.runway = it }
    private fun mine() = store.voice.let { v -> v.startsWith("local:") || !v.startsWith("tel:") && (v.isEmpty() || store.voiceKey.isEmpty()) } && Packs.first(speaker.dir) != null
    /** De a cuánto conviene cortar lo que dice, con la voz de ahora. */
    fun bites(): Bites { if (!mine()) return Bites(12, 60, 140); runway.speed = store.pace.toDouble().coerceIn(0.5, 2.0); return runway.bites() }
    /** La respuesta todavía se está escribiendo: aunque se quede sin frases un momento, el reproductor sigue abierto. */
    fun expect() { more = turn }
    /** Ya no llega más texto. */
    fun complete() { more = -1 }
    @Volatile private var more = -1

    private val eleven = ElevenLabs({ store.voiceKey }, store.testServer ?: ElevenLabs.BASE)
    private val lines = LinkedBlockingQueue<Line>()
    private val fetch = Executors.newFixedThreadPool(2)
    /** La voz de adentro del teléfono arma una frase por vez. */
    private val own = java.util.concurrent.ThreadPoolExecutor(1, 1, 0L, TimeUnit.SECONDS, java.util.concurrent.PriorityBlockingQueue<Runnable>()) { r -> Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY); r.run() }, "ada-arma-voz") }
    private val order = java.util.concurrent.atomic.AtomicLong()
    /** Lo que se está por decir pasa adelante de lo que se guarda para después. */
    private inner class Job(val urgent: Boolean, val work: () -> Unit) : Runnable, Comparable<Job> {
        private val at = order.incrementAndGet()
        override fun compareTo(other: Job) = if (urgent != other.urgent) (if (urgent) -1 else 1) else at.compareTo(other.at)
        override fun run() {
            // Si está hablando o por hablar, lo que no apura espera su turno.
            if (!urgent && (pending > 0 || State.now.phase.let { it == Phase.LISTENING || it == Phase.THINKING || it == Phase.SPEAKING })) { android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { own.execute(this) } }, 3000); return }
            work()
        }
    }
    private fun soon(f: () -> Unit) = runCatching { own.execute(Job(true, f)) }
    private fun later(f: () -> Unit) = runCatching { own.execute(Job(false, f)) }
    private val speaker = Speaker(context) { store.threads(it) }
    private val cache = File(context.cacheDir, "voz").apply { mkdirs() }
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    @Volatile private var turn = 0
    /** Empezó a sonar algo. */
    @Volatile var onSound: () -> Unit = {}
    /** Empieza a sonar esta frase. */
    @Volatile var onLine: (String) -> Unit = {}
    @Volatile private var pending = 0
    private val lock = Object()
    private var previous = ""
    @Volatile private var blockedUntil = 0L
    @Volatile private var track: AudioTrack? = null

    private var tts: TextToSpeech? = null
    private val ttsReady = CountDownLatch(1)
    @Volatile private var ttsOk = false
    private val ttsDone = ConcurrentHashMap<String, CountDownLatch>()

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val t = tts
                for (l in listOf(Locale("es", "AR"), Locale("es", "US"), Locale("es", "MX"), Locale("es", "ES"))) {
                    if ((t?.setLanguage(l) ?: -9) >= TextToSpeech.LANG_AVAILABLE) { ttsOk = true; break }
                }
                t?.setAudioAttributes(attributes)
                t?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { ttsDone.remove(id)?.countDown() }
                    @Deprecated("") override fun onError(id: String?) { ttsDone.remove(id)?.countDown() }
                    override fun onStop(id: String?, interrupted: Boolean) { ttsDone.remove(id)?.countDown() }
                })
            }
            ttsReady.countDown()
        }
        Thread(::play, "ada-voz").apply { isDaemon = true; start() }
    }

    /** La charla en vivo está prendida: lo que siempre dice igual va con esa misma voz. */
    @Volatile var live: () -> Boolean = { false }
    private fun clip(text: String): File? = if (live()) Vivo.clip(context, store.liveVoice, text).takeIf { it.exists() } else null

    /** Una voz que ya llega hecha, de a pedacitos. */
    class Flow(/** Para preguntar después hasta dónde se la oyó. */ val id: Int, val push: (ByteArray) -> Unit, /** Lo que va diciendo. */ val text: (String) -> Unit, val end: () -> Unit)
    @Synchronized fun flow(): Flow {
        val id = open(); val l = Line("", id).apply { rate = app.ada.movil.core.Live.RATE; live = true }
        synchronized(lock) { if (pending++ == 0) audio.requestAudioFocus(focus) }
        script += l; lines += l
        return Flow(id, { l.audio += it }, { l.text = it }, { if (!l.whole) { l.whole = true; l.audio += END } })
    }

    /** Suma una frase a lo que está diciendo. */
    @Synchronized fun say(text: String, filler: Boolean = false) {
        val l = Line(text, turn, filler)
        synchronized(lock) { if (pending++ == 0) audio.requestAudioFocus(focus) }
        script += l; lines += l
        val before = previous; previous = text
        clip(text)?.let { f -> l.rate = app.ada.movil.core.Live.RATE; l.live = true; l.audio += f.readBytes(); l.whole = true; l.audio += END; return }
        val v = store.voice
        if (v.isEmpty() || v.startsWith("local:") || !v.startsWith("tel:") && (System.currentTimeMillis() < blockedUntil || store.voiceKey.isEmpty())) { local(l, v); return }
        if (v.startsWith("tel:")) { soon { phone(l) }; return }
        fetch.execute { load(l, before) }
    }

    /** Con la voz bajada que se eligió o, si no hay, con cualquiera de las bajadas. */
    private fun local(l: Line, wanted: String) {
        val v = wanted.takeIf { speaker.has(it) } ?: Packs.first(speaker.dir)
        if (v == null) { soon { phone(l) }; return }
        soon { inside(l, v) }
    }
    private fun inside(l: Line, v: String) {
        val f = file(l.text, v)
        try {
            if (f.exists()) { l.rate = Packs.parse(v)!!.first.rate; l.audio += f.readBytes(); return }
            val gone = { if (l.turn >= 0) l.turn != turn else pending > 0 }; if (gone()) { l.failed = l.turn < 0; return }
            val keep = l.turn < 0 || l.text in Phrases.fixed(store.name); val all = java.io.ByteArrayOutputStream(); l.began = android.os.SystemClock.elapsedRealtime()
            speaker.speak(l.text, v, { b, r -> l.rate = r; l.audio += b; all.write(b) }, gone)
            if (l.turn >= 0 && !gone() && all.size() > 0) runway.learn(l.text.length, android.os.SystemClock.elapsedRealtime() - l.began, Pauses(l.rate).push(all.toByteArray()).size / 2 * 1000L / l.rate)
            if (keep && !gone() && all.size() > 0) { val t = File(f.path + ".tmp"); t.writeBytes(all.toByteArray()); t.renameTo(f) }
            if (v == store.voice) onProblem(null)
        } catch (e: Throwable) { android.util.Log.w("ADA", "voz de adentro", e); l.failed = true; onProblem("No pude usar la voz bajada. Mientras tanto uso la del teléfono.") } finally { l.whole = true; l.audio += END }
    }

    /** Baja la voz un momento, para oír mejor si le están hablando encima. */
    fun duck() { val t = track ?: return; softUntil = System.currentTimeMillis() + 1500; runCatching { t.setVolume(SOFT); played.gain = SOFT } }
    @Volatile private var softUntil = 0L

    /** Se calla ya mismo. */
    @Synchronized fun stop() {
        keepCut(); turn++; previous = ""
        runCatching { track?.pause(); track?.flush() }
        runCatching { tts?.stop() }
        ttsDone.values.forEach { it.countDown() }
    }

    private fun keepCut() {
        if (script.isEmpty()) return
        val o = out; val at = runCatching { o?.track?.playbackHeadPosition?.toLong() }.getOrNull() ?: 0L; played.cut(System.nanoTime() + HANG)
        val said = StringBuilder(); val left = ArrayList<String>()
        for (l in script) {
            if (l.filler) continue
            val whole = l.spoken || l.out != null && (l.out !== o || l.end in 0..at)
            if (whole && left.isEmpty()) { said.append(l.text).append(' '); continue }
            if (left.isEmpty() && l.out != null) {
                // Lo que falta escribir se calcula por lo largo del texto.
                val long = maxOf((if (l.end > 0) l.end else (o?.written ?: 0) / 2) - l.start, if (l.end > 0) 1L else l.text.length * (o?.rate ?: 16000) / 15L)
                val w = l.text.split(' '); said.append(w.take((w.size * (at - l.start).coerceAtLeast(0) / long).toInt().coerceIn(0, w.size)).joinToString(" "))
            }
            left += l.text
        }
        cuts[turn] = Cut(said.toString().trim(), left); if (cuts.size > 8) cuts.remove(cuts.keys.first()); script.clear()
    }

    fun awaitSilence() = synchronized(lock) { more = -1; while (pending > 0) lock.wait() }

    /** Deja listas las respuestas a la llamada, para que contesten al instante. */
    fun prepare(texts: List<String>) {
        val v = store.voice
        if (v.startsWith("tel:") || v.isEmpty() && Packs.first(speaker.dir) == null) { texts.forEach { t -> later { if (v == store.voice && !file(t, v.ifEmpty { "tel:" }).exists()) phone(Line(t, -1)) } }; return }
        val mine = if (speaker.has(v)) v else if (v.isEmpty()) Packs.first(speaker.dir) else null
        if (mine != null) { keepAll(texts, v, mine); return }
        if (v.isEmpty()) return
        if (store.voiceKey.isEmpty() || v.startsWith("tel:") || v.startsWith("local:")) return
        fetch.execute {
            for (t in texts) if (!file(t).exists()) {
                val l = Line(t, -1); load(l, "")
                if (l.failed) return@execute
            }
        }
    }

    /** De a una, así nunca le hace esperar a una respuesta. */
    private fun keepAll(texts: List<String>, chosen: String, v: String) {
        fun keep(t: String, tries: Int) { later { if (chosen == store.voice && !file(t, v).exists()) { val l = Line(t, -1); inside(l, v); if (l.failed && tries > 0) keep(t, tries - 1) } } }
        val id = Packs.parse(v)!!.first.id
        if (store.threads(id) == 0) later { if (chosen == store.voice) runCatching { speaker.tune(v) { pending > 0 } }.getOrNull()?.let { store.threads(id, it) } }
        texts.forEach { keep(it, 3) }
    }
    /** ¿Está guardado y suena sin esperar? */
    fun kept(text: String): Boolean { if (clip(text) != null) return true; val v = store.voice; return file(text, v.ifEmpty { Packs.first(speaker.dir) ?: "tel:" }).exists() }

    fun close() { stop(); tts?.shutdown(); fetch.shutdownNow(); soon { speaker.close() }; own.shutdown() }

    private fun file(text: String, voice: String = store.voice): File {
        val h = MessageDigest.getInstance("SHA-256").digest("2|$voice|${store.expressive}|$text".toByteArray())
        return File(cache, h.take(12).joinToString("") { "%02x".format(it) } + ".pcm")
    }

    private fun load(l: Line, before: String) {
        try {
            val f = file(l.text)
            if (f.exists()) { l.audio += f.readBytes(); l.audio += END; return }
            val keep = l.turn < 0 || l.text in Phrases.fixed(store.name)
            val all = java.io.ByteArrayOutputStream()
            eleven.speak(l.text, store.voice, store.expressive, before, { l.audio += it; if (keep) all.write(it) }, { l.turn >= 0 && l.turn != turn })
            if (keep && (l.turn < 0 || l.turn == turn)) { val t = File(f.path + ".tmp"); t.writeBytes(all.toByteArray()); t.renameTo(f) }
            onProblem(null)
        } catch (e: ElevenLabs.Problem) {
            if (e.fatal) blockedUntil = System.currentTimeMillis() + 5 * 60_000
            onProblem(e.message + " Mientras tanto uso otra. Podés cambiarla en Voces.")
            instead(l); return
        } catch (e: Exception) {
            // Sin conexión o muy lenta: lo que sigue de esta respuesta va con la misma voz de reemplazo, sin volver a esperar.
            if (l.turn >= 0) blockedUntil = maxOf(blockedUntil, System.currentTimeMillis() + 30_000)
            instead(l); return
        }
        l.audio += END
    }

    /** Falló ElevenLabs: si todavía no sonó nada de esta frase, la dice otra voz. */
    private fun instead(l: Line) { if (l.turn >= 0 && l.audio.isEmpty() && l !== sounding) local(l, "") else { l.failed = true; l.audio += END } }
    @Volatile private var sounding: Line? = null

    /** Las voces en español que trae el teléfono: nombre interno y cómo mostrarla. */
    fun phoneVoices(): List<Pair<String, String>> {
        ttsReady.await(6, TimeUnit.SECONDS)
        return runCatching { tts?.voices.orEmpty().filter { it.locale.language == "es" && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .sortedWith(compareBy({ listOf("AR", "UY", "US", "MX").indexOf(it.locale.country).let { i -> if (i < 0) 9 else i } }, { it.name })).take(24)
            .mapIndexed { i, v -> v.name to "Voz ${i + 1}, ${Locale("", v.locale.country).getDisplayCountry(Locale("es", "AR"))}" + if (v.isNetworkConnectionRequired) " (usa internet)" else "" } }.getOrDefault(emptyList())
    }

    fun retry() { blockedUntil = 0 }

    /** La voz del teléfono, a un archivo: así suena por el mismo camino que las otras y se sabe exactamente qué dice. */
    private fun phone(l: Line) {
        val voice = store.voice; val f = file(l.text, voice.ifEmpty { "tel:" }); val gone = { l.turn >= 0 && l.turn != turn }
        val t = File(cache, "tel-${System.nanoTime()}.wav")
        try {
            if (gone()) return
            if (f.exists()) { val b = f.readBytes(); l.rate = (b[0].toInt() and 255 or (b[1].toInt() and 255 shl 8) or (b[2].toInt() and 255 shl 16)); l.audio += b.copyOfRange(4, b.size); return }
            ttsReady.await(6, TimeUnit.SECONDS); if (!ttsOk) { l.failed = true; return }
            pick(); tts?.setSpeechRate(1f)
            val id = System.nanoTime().toString(); val done = CountDownLatch(1); ttsDone[id] = done
            if (tts?.synthesizeToFile(l.text, Bundle(), t, id) != TextToSpeech.SUCCESS || !done.await(12, TimeUnit.SECONDS)) { l.failed = true; return }
            if (gone()) return
            val (rate, pcm) = app.ada.movil.core.Wav.read(t.readBytes()) ?: run { l.failed = true; return }
            l.rate = rate; l.audio += pcm
            if (l.turn < 0 || l.text in Phrases.fixed(store.name)) f.writeBytes(byteArrayOf(rate.toByte(), (rate shr 8).toByte(), (rate shr 16).toByte(), 0) + pcm)
        } catch (e: Exception) { android.util.Log.w("ADA", "voz del teléfono", e); l.failed = true } finally { t.delete(); l.audio += END }
    }
    private fun pick() { store.voice.takeIf { it.startsWith("tel:") }?.removePrefix("tel:")?.let { n -> runCatching { tts?.voices?.firstOrNull { it.name == n }?.let { tts?.voice = it } } } }

    /** Le cuenta a [played] qué se está oyendo en este instante. */
    fun mark() {
        val o = out ?: return
        runCatching {
            val s = AudioTimestamp()
            if (o.track.getTimestamp(s) && s.framePosition > 0) { o.exact = true; played.sync(s.framePosition, s.nanoTime) }
            else if (!o.exact) o.track.playbackHeadPosition.let { if (it > 0) played.sync(it.toLong(), System.nanoTime()) }
        }
    }

    /** Un solo reproductor para todo lo que dice de corrido: entre una frase y otra no hay corte. */
    private class Out(val track: AudioTrack, val turn: Int, val rate: Int, pace: Float) { val pauses = Pauses(rate); val pace = Pace(rate, pace); @Volatile var written = 0L; @Volatile var exact = false }
    @Volatile private var out: Out? = null

    private fun play() {
        while (true) {
            var l = lines.take(); var n = 0
            while (true) {
                n++
                try { if (l.turn == turn) playLine(l) } catch (e: Exception) { android.util.Log.w("ADA", "voz", e) }
                l = lines.poll() ?: rest() ?: break
            }
            runCatching { finish() }
            synchronized(lock) { pending -= n; if (pending == 0) { audio.abandonAudioFocusRequest(focus); lock.notifyAll() } }
        }
    }

    /** Se quedó sin frases, pero la respuesta sigue llegando: espera la próxima sin cerrar. */
    private fun rest(): Line? {
        val o = out ?: return null; val until = System.currentTimeMillis() + 20_000
        while (more == turn && o.turn == turn && System.currentTimeMillis() < until) { State.voiceLevel = 0f; lines.poll(40, TimeUnit.MILLISECONDS)?.let { return it } }
        return lines.poll()
    }

    private var paced = -1
    /** Antes de arrancar espera lo justo para no frenarse después, si la voz de este teléfono se arma despacio. */
    private fun gather(l: Line) {
        if (l.began == 0L || l.filler || paced == l.turn) return
        paced = l.turn; val until = android.os.SystemClock.elapsedRealtime() + 1800
        while (l.turn == turn) {
            val now = android.os.SystemClock.elapsedRealtime(); if (now >= until) return
            val all = lines.filter { it.turn == l.turn }; val done = all.takeWhile { it.whole }; val left = all.drop(done.size)
            val wait = runway.hold(runway.lasts(l.text.length + done.sumOf { it.text.length }), left.map { it.text.length }, left.firstOrNull()?.began?.let { if (it > 0) now - it else 0 } ?: 0, more == turn)
            if (wait < 30) return
            Thread.sleep(minOf(wait, 40))
        }
    }

    private fun playLine(l: Line) {
        var any = false
        if (out?.turn != l.turn) finish()
        while (l.turn == turn) {
            val raw = l.audio.poll(100, TimeUnit.MILLISECONDS) ?: run { State.voiceLevel = 0f; null } ?: continue
            if (raw === END) break
            if (!any) gather(l); if (l.turn != turn) return
            any = true; sounding = l
            if (out != null && out?.rate != l.rate) finish()
            val o = out ?: Out(newTrack(l.rate), l.turn, l.rate, if (slow) minOf(store.pace, 1f) * 0.82f else store.pace).also { played.take(l.rate); out = it; track = it.track; it.track.play(); onSound() }
            if (l.out == null) { l.start = o.written / 2; l.out = o; even.start(if (l.live) "vivo" else store.voice); onLine(l.text) }
            if (!put(o, o.pace.push(o.pauses.push(even.apply(raw, l.rate))))) return
        }
        if (l.out != null && l.out === out) l.end = l.out!!.written / 2
        if (l.failed && !any && l.turn == turn) { finish(); system(l) }
    }

    /** Manda a sonar. Devuelve false si el reproductor dejó de andar. */
    private fun put(o: Out, b: ByteArray): Boolean {
            var i = 0
            while (i < b.size && o.turn == turn) {
                State.voiceLevel = peak(b, i)
                if (softUntil > 0 && System.currentTimeMillis() > softUntil) { softUntil = 0; runCatching { o.track.setVolume(1f); played.gain = 1f } }
                val n = o.track.write(b, i, minOf(STEP, b.size - i))
                if (n <= 0) { Gauge.count(Gauge.FAILS); finish(); return false }
                played.write(b, i, n); i += n; o.written += n
                if (!played.ready) mark()
            }
            return true
    }

    /** Deja que termine de sonar lo que falta y suelta el reproductor. */
    private fun finish() {
        val o = out ?: return
        try {
            if (o.turn == turn) {
                val rest = o.pace.end(); if (rest.isNotEmpty()) { val n = o.track.write(rest, 0, rest.size); if (n > 0) { played.write(rest, 0, n); o.written += n } }
                o.track.stop()
                val until = System.currentTimeMillis() + 4000
                while (o.turn == turn && o.track.playbackHeadPosition < o.written / 2 && System.currentTimeMillis() < until) Thread.sleep(10)
            }
        } finally { State.voiceLevel = 0f; out = null; track = null; played.cut(System.nanoTime() + TAIL); o.track.release() }
    }

    private fun newTrack(rate: Int) = AudioTrack.Builder().setAudioAttributes(attributes)
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(rate / 3, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))).build()
        // Que lo cortito suene apenas llega, sin esperar a que se llene.
        .also { if (android.os.Build.VERSION.SDK_INT >= 31) runCatching { it.setStartThresholdInFrames(rate / 20) } }

    private fun system(l: Line) {
        ttsReady.await(6, TimeUnit.SECONDS)
        if (!ttsOk) { onProblem("El teléfono no tiene una voz en español instalada."); return }
        tts?.setSpeechRate(store.pace)
        pick()
        val id = System.nanoTime().toString(); val done = CountDownLatch(1)
        ttsDone[id] = done
        blind = true
        try { if (tts?.speak(l.text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) return
        if (l.turn != turn) tts?.stop()
        onSound(); onLine(l.text); done.await(60, TimeUnit.SECONDS); if (l.turn == turn) l.spoken = true
        } finally { blind = false }
    }

    /** Volumen de lo próximo que va a sonar, para mover las ondas con su voz. */
    private fun peak(b: ByteArray, from: Int): Float {
        var m = 0; var i = from
        while (i + 1 < minOf(b.size, from + STEP)) { m = maxOf(m, kotlin.math.abs((b[i].toInt() and 255) or (b[i + 1].toInt() shl 8))); i += 8 }
        return m / 32768f
    }

    private companion object { val END = ByteArray(0); const val STEP = 1920; const val SOFT = 0.25f; const val TAIL = 200_000_000L; const val HANG = 60_000_000L }
}
