package app.ada.movil

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.*
import android.media.audiofx.AcousticEchoCanceler
import android.os.*
import android.util.Log
import app.ada.movil.core.*
import app.ada.movil.core.llm.Deep
import app.ada.movil.core.llm.Offline
import app.ada.movil.core.llm.Specs
import app.ada.movil.core.llm.Stream
import app.ada.movil.core.llm.Unavailable
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Se resolvió sin pasar por ninguna IA. */
private class Done : Exception(null, null, false, false)

/** Corre siempre: escucha, piensa y contesta aunque la app esté cerrada y la pantalla apagada. */
class AdaService : Service(), Listener.Out {
    private lateinit var store: Store
    private lateinit var voice: Voice
    private lateinit var mind: Mind
    private lateinit var halo: Halo
    lateinit var bubble: Bubble; private set
    lateinit var island: Island; private set
    private lateinit var listener: Listener
    private val agent by lazy { Agent(this, store, mind) }
    @Volatile private var print = VoicePrint()
        set(v) { field = v; Wake.taught = v.phrases; Wake.misheard = v.misheard }
    private var recognizer: Recognizer? = null
    /** Lo que entró por el micrófono, ya sin la voz de ADA. */
    private val chunks = LinkedBlockingQueue<Heard>(1000)
    /** Le saca al micrófono su propia voz. */
    val echo by lazy { Echo(store.echoDelay) { store.echoDelay = it } }
    /** Busca con qué filtros se oye menos a sí misma en este teléfono. */
    val tuner by lazy { Tuner(store.tuning) { store.tuning = it } }
    /** Reconoce de quién es cada voz. */
    @Volatile var who: Who? = null; private set
    private val sound by lazy { getSystemService(AudioManager::class.java) }
    @Volatile private var noisyAt = 0L
    @Volatile private var noise = false
    /** ¿Está sonando algo por el parlante que no es ella? */
    private fun noisy(): Boolean {
        val n = SystemClock.elapsedRealtime(); if (n - noisyAt < 250) return noise
        noisyAt = n; noise = playing() && sound.getDevices(AudioManager.GET_DEVICES_OUTPUTS).none { it.type in EARS }
        return noise
    }
    private fun playing() = runCatching { sound.activePlaybackConfigurations.any { it.audioAttributes.usage.let { u -> u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME || u == AudioAttributes.USAGE_UNKNOWN } } }.getOrDefault(false)
    /** Lo que quedó sin decir cuando la cortaron, por si no era nadie; y lo que ya se había oído. */
    @Volatile private var left: List<String> = emptyList()
    @Volatile private var before = ""
    private val brain = Executors.newSingleThreadExecutor()
    private var wake: PowerManager.WakeLock? = null
    @Volatile private var running = false
    @Volatile private var turn = 0
    @Volatile private var ready = false
    /** Tocaron para hablar mientras se despertaba: apenas esté lista, contesta. */
    @Volatile private var eager = false
    private var lastGreeting: String? = null
    /** Está sonando el saludo, y ya se escucha el pedido. */
    @Volatile private var greeting = false
    /** Una pregunta a la persona (permiso o confirmación) que espera respuesta. */
    @Volatile private var asked: CompletableFuture<String?>? = null
    /** Cuándo preguntó algo Duet, y si todavía se está esperando la respuesta en voz alta. */
    @Volatile private var question = 0L
    @Volatile private var window = false
    // ---- Que se la pueda interrumpir hablándole encima ----
    /** Le hablaron encima de una pregunta suya: lo que sigue es la respuesta. */
    @Volatile private var cut = false
    /** Lo que había pedido y no llegó a contestarse, porque siguió hablando. */
    @Volatile private var carry: String? = null
    /** Lo último que se le pidió hablando, mientras se puede retomar. */
    @Volatile private var pendingText: String? = null
    /** En este pedido ya hizo algo que no se puede deshacer. */
    @Volatile private var touched = false
    @Volatile private var leaving = false
    /** Hay una IA contestando. */
    @Volatile private var working = false
    /** Cuándo se terminó de entender el pedido, para medir cuánto tarda en sonar. */
    @Volatile private var heardAt = 0L
    /** Cuánto tardó la IA en decir la primera palabra de este pedido; 0 si no hizo falta. */
    @Volatile private var wordAt = 0L

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this); store.stays(); halo = Halo(this, { interrupt() }, { bubble.summon(""); glow() }, { pause(!State.now.muted) }, { low(it) }, { if (State.now.phase != Phase.LISTENING) send(this, LISTEN) })
        voice = Voice(this, store) { if (it != null && it != State.now.voiceProblem) { Report.note(Faults.VOICE, it); Gauge.count(Gauge.FAILS) }; State.update { copy(voiceProblem = it) } }
        mind = Mind.get(this)
        mind.phone.consent = { ask(it) }; mind.phone.toDuet = { deliver(it, null) }; mind.phone.glimpse = ::glimpse; mind.phone.earshot = ::tune
        mind.courier.onSent = { to, sent, before -> Thread { mind.courier.watch(to, sent, before)?.let { (text, buttons) -> heard(to, text, buttons) } }.start() }
        val acts = object : Bubble.Acts {
            override fun talk() { pause(false); if (ready) { if (working || asked != null) interrupt() else voice.stop(); onCalled() } }
            override fun stop() = interrupt()
            override fun off() { store.on = false; android.widget.Toast.makeText(this@AdaService, "Me apagué. Para prenderme, abrí ADA", android.widget.Toast.LENGTH_LONG).show(); stopSelf() }
            override fun pause(on: Boolean) = this@AdaService.pause(on)
            override fun answer(text: String) = typed(text, emptyList())
            override fun again(text: String) = redo(text)
            override fun later() = dismiss()
        }
        bubble = Bubble(this, store, mind, acts); island = Island(this, store, acts, bubble); bubble.cede = { island.talks() }
        State.floating = { reveal(it); bubble.show(it); island.show(it); glow() }
        voice.live = { store.live && mind.usable("gemini") }
        voice.onLine = { t -> if (t !in Phrases.WAITING) { State.update { copy(saying = t) }; sounded() } }
        main.postDelayed(spark, 60_000)
    }
    /** Empezó a sonar la respuesta: anota cuánto tardó. */
    private fun sounded() { if (heardAt > 0 && SystemClock.elapsedRealtime() - heardAt > 60_000) heardAt = 0; if (heardAt > 0) { val ms = SystemClock.elapsedRealtime() - heardAt; store.lastDelay = ms; heardAt = 0; Gauge.time(Gauge.SOUND, ms); Gauge.time(Gauge.TOTAL, ms + listener.waited); if (store.diagnose) Report.trace("espera ${listener.waited} ms, primera palabra de la IA ${if (wordAt > 0) "${wordAt} ms (${Specs.all.firstOrNull { it.id == store.answering }?.label?.substringBefore(" (") ?: "?"})" else "sin IA"}, primer sonido $ms ms, eco sacado ${echo.removed.toInt().coerceAtLeast(0)} dB, retardo ${echo.delay / 16} ms"); if (ms > 5000) Report.note(Faults.SLOW, "Tardé más de ${if (ms > 10_000) 10 else 5} segundos en empezar a contestar") } }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == STOP) { store.on = false; stopSelf(); return START_NOT_STICKY }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { stopSelf(); return START_NOT_STICKY }
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(1, notification())
        } catch (e: Exception) {
            Log.w(TAG, "sin micrófono en segundo plano", e); Report.note(Faults.EAR, "Android no dejó escuchar en segundo plano", e)
            // Android cierra la app si un servicio pedido así no llega a mostrarse, aunque sea un instante.
            if (Build.VERSION.SDK_INT >= 34) runCatching { startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
            stopForeground(STOP_FOREGROUND_REMOVE); if (!Sleeper.start(this)) offerTap(this); stopSelf(); return START_NOT_STICKY
        }
        if (!running) begin()
        when (i?.action) {
            LISTEN -> { store.on = true; pause(false); if (!ready) eager = true else { if (working || asked != null) interrupt() else voice.stop(); onCalled() } }
            PAUSE -> pause(!State.now.muted)
            SAY -> i.getStringExtra("text")?.let { typed(it, i.getStringArrayListExtra("images").orEmpty()) }
            CONFIG -> { Vivo.until = 0; Vivo.trouble = ""; tuneEar(); voice.retry(); prepareVoice(); print = store.loadPrint(); mind.reload(); agent.check() }
            HANG -> interrupt()
            SAMPLE -> { voice.stop(); voice.retry(); voice.say(Phrases.greetings(store.name)[2] + " Así sueno yo."); prepareVoice() }
        }
        return START_STICKY
    }

    private fun prepareVoice() { voice.prepare(Phrases.fixed(store.name) + Phrases.WAITING); rehearse() }

    private fun begin() {
        running = true; instance = this; stopService(Intent(this, Sleeper::class.java))
        registerReceiver(userPresent, IntentFilter(Intent.ACTION_USER_PRESENT))
        getSystemService(NotificationManager::class.java).cancel(2)
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ada:oido").apply { acquire() }
        print = store.loadPrint()
        State.update { copy(phase = Phase.LOADING, problem = null) }
        prepareVoice(); mind.start(); agent.check(); Reminders.schedule(this)
        Thread({ think() }, "ada-oido").start()
    }

    /** Hilo que entiende lo que se oye. */
    private fun think() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        try {
            val r = Recognizer(assets); recognizer = r; tuneEar(); ears = r::transcribe; val w = Who({ r.features(it) }, store.voices) { store.voices = it }; who = w
            listener = Listener(r.segmenter, { a -> val b = SystemClock.elapsedRealtime(); r.transcribe(a).also { Gauge.time(Gauge.STT, SystemClock.elapsedRealtime() - b) } }, { print }, this, Near({ store.near }, store.usualLevel) { store.usualLevel = it }, { asked == null && question == 0L && (Mute.asks(it) || Offline.isQuick(it) || Fast.parse(it)?.closed == true) },
                { Mute.asks(it) || Glance.share(it) != null || Ring.asks(it) != null || Offline.isQuick(it) || Fast.parse(it) != null || Orders.parse(it) != null || Setup.parse(it) != null || DeskTalk.parse(it, java.time.LocalDateTime.now()) != null || Duet.asksNews(it) || Duet.asksTasks(it) || Wake.isStop(it) || Wake.isGoodbye(it, answered) || Wake.leaving(it) != null || Glance.asks(it) || Tune.parse(it) != null || Ear.asks(it) || asked != null && Orders.plainYes(it) != null }, { store.calm + rhythm.extra }, { store.barge }, { store.liveText && (State.now.aloud || MainActivity.visible) },
                { a, risky -> w.stranger(a, risky, store.onlyMe) }, ::noisy, w::isHer)
        } catch (e: Throwable) {
            Log.e(TAG, "reconocedor", e); Report.note(Faults.EAR, "No cargó el reconocimiento de voz", e)
            State.update { copy(phase = Phase.OFF, problem = "No pude cargar el reconocimiento de voz en este teléfono.") }; running = false; stopSelf(); return
        }
        Thread({ record() }, "ada-microfono").start()
        ready = true
        State.update { copy(phase = Phase.WAITING) }
        if (eager) { eager = false; main.post { if (ready) onCalled() } }
        while (running) {
            val c = chunks.poll(500, TimeUnit.MILLISECONDS); vivo?.tick(); if (c == null) continue
            if (store.testServer != null && chunks.size % 20 == 0) Log.i(TAG, "faltan ${chunks.size}")
            try { ear(c) } catch (e: Exception) { Log.e(TAG, "oido", e); Report.note(Faults.EAR, "Falló el oído", e) }
        }
    }

    /** Hilo que solo lee el micrófono, para no perder nada mientras se transcribe. */
    @android.annotation.SuppressLint("MissingPermission") // onStartCommand ya lo comprobó
    private fun record() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val calls = getSystemService(AudioManager::class.java)
        while (running) {
            // En pausa el micrófono queda suelto de verdad: Android apaga su puntito verde.
            if (State.now.muted || lent) { synchronized(gate) { if (State.now.muted || lent) gate.wait(1000) }; continue }
            holding = true
            var rec: AudioRecord? = null
            var system: AcousticEchoCanceler? = null; val asked = store.phoneFilter; val way = tuner.way; val filter = asked || way == Tuner.Way.CALL
            try {
                val min = AudioRecord.getMinBufferSize(Listener.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                rec = AudioRecord(if (filter) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.VOICE_RECOGNITION, Listener.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, Listener.RATE * 2))
                check(rec.state == AudioRecord.STATE_INITIALIZED)
                if (AcousticEchoCanceler.isAvailable()) system = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = filter || way == Tuner.Way.BOTH }
                rec.startRecording()
                val s = ShortArray(512); val beat = Beat(Listener.RATE); val stamp = AudioTimestamp(); var count = 0L; var exact = false; var deaf = 0
                var fake: ByteArray? = null; var at = 0
                while (running && asked == store.phoneFilter && !State.now.muted && !lent) {
                    // Se cambia de manera de escuchar solo mientras nadie habla.
                    if (count / 512 % 30 == 7L && State.now.phase == Phase.WAITING && tuner.idle()) { echo.restart(); if (tuner.way != way) break }
                    var n = 0
                    while (n < s.size) { val k = rec.read(s, n, s.size - n); if (k <= 0) error("micrófono $k"); n += k }
                    count += n
                    // Con la pantalla apagada, otra app puede quedarse con el micrófono: Android lo deja abierto pero entrega silencio. Se vuelve a pedir.
                    if (Build.VERSION.SDK_INT >= 29 && count / 512 % 62 == 31L) { deaf = if (rec.activeRecordingConfiguration?.isClientSilenced == true) deaf + 1 else 0
                        if (deaf == 5) { Report.note(Faults.EAR, if (getSystemService(PowerManager::class.java).isInteractive) "Otra app se quedó con el micrófono" else "Me sacaron el micrófono con la pantalla apagada"); Thread.sleep(400); break } }
                    if (voice.starting) voice.mark()
                    if (count / 512 % 6 == 1L) {
                        voice.mark()
                        if (rec.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS && stamp.framePosition > 0) { exact = true; beat.sync(stamp.framePosition, stamp.nanoTime) }
                    }
                    // Sin hora exacta, vale la primera lectura; si después llega algo antes de lo previsto, esa es mejor.
                    if (!exact) System.nanoTime().let { if (!beat.ready || beat.frameAt(it) < count || beat.frameAt(it) > count + Listener.RATE / 2) { beat.clear(); beat.sync(count, it) } }
                    if (fake == null) { fake = store.testAudio(); at = 0 }
                    if (store.testServer != null && fake == null) continue
                    fake?.let { f -> for (i in s.indices) { s[i] = if (at + 1 < f.size) ((f[at].toInt() and 255) or (f[at + 1].toInt() shl 8)).toShort() else 0; at += 2 }; if (at >= f.size) fake = null }
                    // En una llamada no escucha: lo que se dice ahí no es para ella.
                    val call = calls.mode == AudioManager.MODE_IN_CALL || calls.mode == AudioManager.MODE_IN_COMMUNICATION
                    val raw = FloatArray(512) { if (call) 0f else s[it] / 32768f }
                    val hers = voice.played.during(beat.timeAt(count - 512), 512); val o = echo.feed(raw, hers)
                    if (!call && !asked && hers != null && !voice.blind && hers.any { it > 0.03f || it < -0.03f }) tuner.note(o.sure && !o.person)
                    // Con la voz directa del sistema no hay con qué comparar: queda la defensa por el texto.
                    if (chunks.offer(if (voice.blind || voice.starting) Heard(raw, true, false) else Heard(o.audio, o.person, o.sure))) listener.captured += 512
                    State.level = if (call) 0f else s.maxOf { kotlin.math.abs(it.toInt()) } / 32768f
                }
            } catch (e: Exception) {
                Log.w(TAG, "micrófono", e); if (running) { Report.note(Faults.EAR, "Se cortó el micrófono", e); Thread.sleep(1500) }
            } finally {
                runCatching { system?.release() }; runCatching { rec?.stop() }; rec?.release(); holding = false
            }
        }
    }

    /** Mientras se escucha una canción, el micrófono lo usa [Take]: el oído de siempre la tomaría por alguien hablando. */
    @Volatile private var lent = false
    @Volatile private var holding = false
    @Volatile private var tuning = false

    /** Escucha unos segundos y averigua qué canción es. [hum]: la canta o la tararea la persona. */
    private fun tune(hum: Boolean): Tuned {
        val t = turn
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) throw IllegalArgumentException("Me falta el permiso del micrófono.")
        if (getSystemService(AudioManager::class.java).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }) throw IllegalArgumentException("Mientras estás en una llamada no escucho.")
        if (!store.mayTune) {
            val to = listOfNotNull(if (store.acrKey.isNotEmpty()) "ACRCloud" else if (hum) null else "AudD", "Gemini".takeIf { mind.usable("gemini") }); if (to.isEmpty()) return Tuned(emptyList(), Tuned.How.NONE, trouble = Tuned.Trouble.DEAF)
            if (Orders.yes(ask("Para reconocerla escucho ${Tune.SECONDS} segundos y le mando ese audio a ${to.joinToString(" y a ")}. No lo guardo. ¿Dale?").orEmpty()) != true) throw NoLook("Dale, no escucho nada.")
            store.mayTune = true
        }
        if (t != turn) throw Cancelled()
        val seconds = if (hum) Tune.SECONDS + 2 else Tune.SECONDS
        tuning = true; touched = true
        try {
            voice.stop()
            if (State.now.aloud) { val s = if (hum) "Dale, te escucho." else "Dale, escucho."; if (ready) listener.speaking = s; voice.say(s); show(Phase.SPEAKING, s); voice.awaitSilence(); if (ready) listener.speaking = "" }
            if (t != turn) throw Cancelled()
            // Lo que suene en este mismo teléfono tiene que volver a sonar para poder oírlo.
            val paused = held; hush(); if (paused) Thread.sleep(700)
            lent = true; val end = SystemClock.elapsedRealtime() + 2000; while (holding && SystemClock.elapsedRealtime() < end) Thread.sleep(20)
            var last = -1; fun tell(n: Int) { if (n != last) { last = n; show(Phase.THINKING, if (hum) "Tarareá ahora… $n" else "Escuchando la canción… $n") } }
            tell(seconds)
            val pcm = if (store.testServer != null) (store.testAudio() ?: ByteArray(0)).let { b -> ShortArray(b.size / 2) { ((b[it * 2].toInt() and 255) or (b[it * 2 + 1].toInt() shl 8)).toShort() } }
                else Take.record(seconds) { n, l -> State.level = l; tell(n); t == turn && running } ?: throw Cancelled()
            lend()
            if (t != turn) throw Cancelled()
            if (State.now.aloud) lower()
            if (!Tune.loud(pcm)) return Tuned(emptyList(), Tuned.How.QUIET)
            show(Phase.THINKING, "Viendo cuál es…")
            return mind.tune.hear(Tune.wav(pcm), hum).also { if (t != turn) throw Cancelled() }
        } finally { tuning = false; State.level = 0f; lend() }
    }
    private fun lend() { lent = false; synchronized(gate) { gate.notifyAll() } }

    /** «Ponela», «guardá la segunda»: sobre las canciones que se ven en la charla. */
    private fun tuned(text: String): Tune.Ask? { val l = State.now.messages.takeLast(6).filter { !it.mine }; val m = l.lastOrNull { it.images.any(Song::isRef) } ?: return null
        shownSongs = Song.all(m.images); return Tune.follow(text, shownSongs.size, m === l.last() && "¿La pongo?" in m.text) }
    private var shownSongs = emptyList<Song>()

    // ---- Charlar en vivo ----

    @Volatile private var vivo: Vivo? = null
    /** Lo que se dijo mientras no terminaba de abrir: lo escucha el oído de siempre. */
    @Volatile private var again: List<Heard>? = null
    private fun liveNow() = question == 0L && asked == null && SystemClock.elapsedRealtime() >= Vivo.until && mind.live()
    private fun hangLive() { vivo?.let { vivo = null; it.close() } }
    private val nothing = FloatArray(512)

    private fun ear(c: Heard) {
        again?.let { l -> again = null; l.forEach { listener.captured += it.audio.size; listener.feed(it.audio, it.person, it.sure) } }
        val v = vivo
        // Una pregunta del teléfono la contesta el oído de adentro: el permiso no depende de ninguna IA.
        if (v == null || asked != null) { listener.feed(c.audio, c.person, c.sure); return }
        if (v.turn != turn) { hangLive(); listener.feed(c.audio, c.person, c.sure); return }
        if (sound.mode == AudioManager.MODE_IN_CALL || sound.mode == AudioManager.MODE_IN_COMMUNICATION) { main.post { interrupt() }; return }
        // El oído de adentro sigue contando el tiempo, sin entender nada.
        listener.feed(nothing, false, true)
        v.hear(c); if (greeting && v.over8) { greeting = false; voice.stop() }
    }

    /** Atiende con la voz guardada, al instante, y mientras tanto abre la charla. */
    private fun greetLive() {
        State.update { copy(aloud = true, hearing = Hearing(), talking = false, said = "", reply = null, saying = "", partial = "") }
        val g = Phrases.next(Phrases.greetings(store.name), lastGreeting); lastGreeting = g; greeting = true
        val t = goLive(g, null, false); voice.say(g); show(Phase.SPEAKING, g); mail()
        brain.execute { voice.awaitSilence(); if (t == turn) { greeting = false; if (vivo == null) { listener.speaking = ""; listener.greeted(8.0) }; if (State.now.phase == Phase.SPEAKING && State.now.partial.isEmpty()) show(Phase.LISTENING, "Te escucho…") } }
    }
    private fun goLive(greeted: String, audio: FloatArray?, last: Boolean): Int {
        hangLive(); val t = ++turn; talked(); acted = false; touched = false; sounding = false; listener.busy(); lower()
        if (audio != null) { State.update { copy(aloud = true, partial = "", talking = false, reply = null, saying = "") }; show(Phase.THINKING, "") }
        val v = Vivo(t, liveHost(greeted, if (locked()) 0 else mind.post.offer().size), voice, store); if (audio != null) v.first(audio); v.ending = last; vivo = v; v.start(); return t
    }
    private fun liveHost(greeted: String, duet: Int) = object : Vivo.Host {
        override fun alive(turn: Int) = running && turn == this@AdaService.turn
        override fun show(p: Phase, text: String) = this@AdaService.show(p, text)
        override fun asking() = asked != null || tuning
        override fun sounded(ms: Long) { store.lastDelay = ms; Gauge.time(Gauge.TOTAL, ms) }
        override fun setup(model: String): JSONObject {
            if (newTopic) { newTopic = false; if (!MainActivity.visible) mind.fresh() }
            val own = mind.web.available(); val tools = mind.phone.definitions(); if (own) tools.put(mind.web.definition())
            fun plain(name: String, about: String) = tools.put(JSONObject().put("name", name).put("description", about))
            plain(Prompt.BYE, "Corta la llamada. Usala cuando la persona se despide o dice que no necesita nada más.")
            if (mind.post.on) plain(Prompt.DUET, "Lo nuevo que dejó Duet: respuestas, correos y avisos. Devuelve lo que hay para contarle.")
            return Live.setup(model, store.liveVoice, mind.liveBrief(greeted, duet), tools, search = !own, silence = rhythm.silence(store.calm))
        }
        override fun eye(see: (String) -> Unit) { if (State.now.sharing) looker.execute { val l = runCatching { peep()?.get(8, TimeUnit.SECONDS) }.getOrNull()?.takeIf { it.fresh() } ?: return@execute; l.pic?.let { p -> mind.photos.base64(p)?.let(see) } } }
        override fun said(text: String): Boolean { if (Mute.asks(text)) { main.post { pause(true) }; return true }
            when (Glance.share(text)) { Glance.Share.ON -> if (!State.now.sharing) main.post { share(true) }; Glance.Share.ALWAYS -> main.post { store.shareCalls = true; share(true) }; Glance.Share.OFF -> main.post { share(false) }; Glance.Share.NEVER -> main.post { store.shareCalls = false; share(false) }; null -> {} }
            Ring.asks(text)?.let { on -> main.post { low(on) } }
            return false }
        override fun run(name: String, input: JSONObject, asked: String): Vivo.Result {
            if (name == Prompt.BYE) return Vivo.Result("Listo. Despedite en dos o tres palabras.", leaves = true)
            if (name == app.ada.movil.core.llm.WebSearch.NAME) { show(Phase.THINKING, "Buscando en internet…"); return Vivo.Result(mind.web.run(input).text) }
            if (locked() && !(store.whileLocked && name == "musica")) { val l = vivo; main.post { needUnlock { l?.unlocked() } }; throw IllegalArgumentException("El celular está bloqueado. Decile que dale, pero que primero lo desbloquee. Cuando lo haga te avisa.") }
            show(Phase.THINKING, "Un momento…"); touched = true
            if (name == Prompt.DUET) { offered = 0; val l = telling.ifEmpty { mind.post.news() }; return Vivo.Result(if (l.isEmpty()) "No hay nada nuevo de Duet." else tell(l)) }
            // Para pausar, primero la pausa: si no, la música vuelve a arrancar al soltarla.
            val pause = name == "musica" && input.optString("accion") == "pausar"; val plays = name == "reproducir" || name == "musica" && !pause
            mind.phone.fresh(asked); if (plays) hush()
            val said = mind.phone.run(name, input); if (pause) hush(); val pics = mind.phone.pictures()
            return Vivo.Result(said, images = pics.map { it.name }, look = pics.filter { it.look }.mapNotNull { mind.photos.base64(it.name) }, leaves = plays || name == "mapa")
        }
        override fun kept(said: String, answer: String, images: List<String>, cut: Boolean) {
            answered = true; val a = if (cut) (answer.ifBlank { "" } + "… " + SentenceCutter.CUT_MARK).trim() else answer
            if (said.isNotEmpty()) mind.note(said, a, images) else if (a.isNotBlank()) mind.said(a, images)
        }
        override fun finish(said: String) { if (said.isNotEmpty()) mind.after(said); rest() }
        override fun fail(why: Live.Trouble, asked: String, heard: List<Heard>) {
            vivo = null; Vivo.rest(why); if (why != Live.Trouble.OVER) Report.note(Faults.AI, "charla en vivo: $why")
            if (why == Live.Trouble.KEY || why == Live.Trouble.LIMIT || why == Live.Trouble.REFUSED) { Vivo.trouble = Live.explain(why); State.add(Message(false, Live.explain(why), error = true)) }
            State.update { copy(talking = false, hearing = Hearing(), partial = "") }
            // Sigue como siempre, sin que tenga que volver a llamarla ni repetir.
            if (asked.isNotEmpty()) { main.post { answer(asked, FloatArray(0)) }; return }
            if (greeting) { listener.speaking = greeted; listener.greet(greeted); if (heard.any { it.person }) again = heard; return }
            val t = turn; Thread { voice.awaitSilence(); if (t == turn && vivo == null) { listener.speaking = ""; listener.listen(8.0); if (heard.any { it.person }) again = heard; show(Phase.LISTENING, "Te escucho…") } }.start()
        }
    }
    /** Deja grabado lo que dice siempre igual con la voz de la charla en vivo, cuando nadie la usa. */
    private fun rehearse(first: () -> Unit = {}) {
        if (!mind.live() || rehearsing || System.currentTimeMillis() - store.liveTried < 6 * 3_600_000L) return
        rehearsing = true; store.liveTried = System.currentTimeMillis()
        Thread({ try { val r = Vivo.rehearse(this, store, Phrases.fixed(store.name), { running && (State.now.phase == Phase.WAITING || State.now.phase == Phase.LOADING) }, first)
            if (r != null && r != Live.Trouble.OVER) { Report.note(Faults.AI, "voz en vivo: $r"); if (r != Live.Trouble.NETWORK) Vivo.trouble = Live.explain(r) } } catch (e: Exception) { Log.w(TAG, "ensayo", e) } finally { rehearsing = false } }, "ada-ensayo").start()
    }
    @Volatile private var rehearsing = false
    /** Eligió otra voz: la prepara y se la muestra. */
    fun meet() { Vivo.until = 0; Vivo.trouble = ""; store.liveTried = 0; val s = Phrases.greetings(store.name)[0]; if (voice.kept(s) && Vivo.clip(this, store.liveVoice, s).exists()) voice.say(s) else rehearse { if (State.now.phase == Phase.WAITING) voice.say(s) } }

    // ---- Lo que decide el oído ----

    /** Atiende siempre igual, aunque el teléfono esté bloqueado: el desbloqueo recién hace falta para cumplir el pedido. */
    override fun onCalled() { left = emptyList(); newCall(); if (locked() || !getSystemService(PowerManager::class.java).isInteractive) main.post { lightUp() }; greet() }

    /** La llamaron desde afuera de la app: lo próximo que pida va en una charla nueva. */
    @Volatile private var newTopic = false
    @Volatile private var hungUp = 0L
    private fun newCall() {
        // Si ya venían hablando, si ella sacó el tema o si Duet espera una respuesta, es la misma charla.
        if (callSince > 0 || SystemClock.elapsedRealtime() - hungUp < SAME_CALL || opened || question > 0 || asked != null) return
        newTopic = store.freshCalls && !MainActivity.visible
    }

    private fun greet() {
        hangLive(); if (liveNow() && !locked()) { greetLive(); return }
        State.update { copy(aloud = true, hearing = Hearing(), talking = false, said = "", reply = null, saying = "", partial = "") }
        val t = ++turn; mind.warm()
        val g = Phrases.next(Phrases.greetings(store.name), lastGreeting); lastGreeting = g
        // Contesta y ya escucha: si le hablan encima del saludo, no se pierde nada.
        val more = (if (locked()) 0 else mind.post.offer().size).let { if (it == 0) "" else { offered = SystemClock.elapsedRealtime(); telling = emptyList(); " Duet te dejó ${if (it == 1) "una cosa" else "${Duet.count(it)} cosas"}. ¿Te cuento?" } }
        greeting = true; listener.speaking = g + more; listener.greet(g + more)
        lower(); voice.say(g); if (more.isNotEmpty()) voice.say(more.trim()); show(Phase.SPEAKING, g + more); mail()
        brain.execute {
            voice.awaitSilence()
            if (t == turn) { greeting = false; listener.speaking = ""; listener.greeted(8.0); show(Phase.LISTENING, "Te escucho…") }
        }
    }

    /** Le hablan encima: se calla y escucha, como en una charla. */
    override fun onBarge(): Boolean {
        if (leaving || afterUnlock != null || !State.now.aloud) return false
        steps.clear()
        if (asked != null) { cut = true; voice.stop(); listener.speaking = ""; return true }
        if (listener.speaking.isBlank()) {
            // Todavía pensaba: lo que sigue se suma a lo que ya había dicho. Es que se apuró: la próxima espera un poco más.
            val said = pendingText ?: return false; if (touched || acted) return false
            if (heardAt > 0 && SystemClock.elapsedRealtime() - heardAt < 3500) rhythm.early()
            pendingText = null; carry = said; State.update { copy(messages = if (messages.lastOrNull()?.let { it.mine && it.text == said } == true) messages.dropLast(1) else messages) }
        }
        val v = voice.now; val talking = listener.speaking.isNotBlank()
        turn++; voice.stop(); mind.courier.cancel(); if (question > 0) window = true
        if (talking && question == 0L) voice.cut(v)?.let { left = it.left; before = it.said }
        if (talking) markCut(voice.cut(v)?.said.orEmpty())
        State.update { copy(partial = "") }; if (working) Thread { mind.router.abort() }.start()
        listener.speaking = ""; return true
    }
    /** La respuesta que se cortó queda marcada, y en la ventana solo lo que se llegó a oír. */
    private fun markCut(heard: String) { State.update {
        val r = reply; val part = partial.ifBlank { r?.text.orEmpty() }; whole = null; if (part.isBlank() || r?.cut == true) return@update this
        whole = r ?: Message(false, part)
        copy(reply = (r ?: Message(false, part)).with(if (heard.isBlank()) "…" else "$heard…", true), messages = if (r != null && messages.lastOrNull() === r) messages.dropLast(1) + r.with(cut = true) else messages, saying = "")
    } }
    /** La respuesta entera, por si la cortó un ruido y hay que seguir. */
    @Volatile private var whole: Message? = null
    private fun uncut() { val w = whole ?: return; State.update { copy(reply = w, messages = if (messages.lastOrNull()?.let { it.cut && it.text == w.text } == true) messages.dropLast(1) + w else messages) } }

    /** Cuánto espera a esta persona. */
    private val rhythm by lazy { Rhythm(store.rhythm) { store.rhythm = it } }

    override fun onHeard(text: String, talking: Boolean) {
        // Ya le están pidiendo algo: el saludo no sigue por encima.
        if (greeting && talking && Wake.words(text).size >= 2) voice.stop()
        // Terminó un pedazo: mientras espera a ver si sigue, va mirando la pantalla, y así no se demora después.
        if (!talking && text.isNotBlank() && State.now.sharing) peep()
        hears(text, talking)
    }
    private fun hears(text: String, talking: Boolean) = State.update {
        // Lo que había pedido antes de seguir hablando va junto.
        val all = if (text.isBlank()) "" else listOfNotNull(carry, text).joinToString(" ")
        // Recién cuando dice algo nuevo se va lo anterior.
        if (all.isBlank()) copy(talking = talking) else copy(talking = talking, hearing = hearing.next(all, !talking), said = "", reply = reply?.takeIf { it.cut })
    }
    private val gate = Object()
    /** Apaga el micrófono hasta que la persona lo vuelva a prender. Lo que está diciendo ella sigue. */
    fun pause(on: Boolean) {
        if (State.now.muted == on) return
        State.update { copy(muted = on, talking = false) }; State.level = 0f; synchronized(gate) { gate.notifyAll() }
        // Silenciarse es por esta charla: al cortar, vuelve a oír que la llamen.
        main.removeCallbacks(tired); passing = on && callSince > 0; if (passing) main.postDelayed(tired, 5 * 60_000L)
        if (on) hush() else if (State.now.phase == Phase.LISTENING) { lower(); if (vivo == null && ready && asked == null) listener.listen(12.0) }
        notice()
    }
    /** Se silenció adentro de una charla. */
    @Volatile private var passing = false
    /** Se olvidó la charla abierta y en silencio. */
    private val tired = Runnable { if (passing && State.now.muted) interrupt() }
    /** Corrigió lo que se había entendido, o pide lo mismo otra vez: contesta de nuevo, en voz alta. */
    fun redo(text: String) { if (text.isBlank()) return; interrupt(); if (ready) answer(text.trim(), FloatArray(0)) else typed(text.trim(), emptyList()) }

    override fun onDoubt() = voice.duck()
    override fun onFalseBarge() { if (carry == null) Report.note(Faults.EAR, "Me callé creyendo que me hablaban") }

    override fun onHearing() {
        // Si contesta encima de la pregunta, la pregunta sigue en pie.
        if (cut) { cut = false; if (asked != null) { show(Phase.LISTENING, "Te escucho…"); return } }
        newCall(); State.update { copy(aloud = true, hearing = Hearing(), said = "", reply = reply?.takeIf { it.cut }) }; turn++; mind.warm(); show(Phase.LISTENING, "Te escucho…")
    }
    override fun onCommand(text: String, audio: FloatArray) {
        val before = carry; carry = null; left = emptyList()
        heardAt = SystemClock.elapsedRealtime(); nudged = false; talked()
        // La llamó por su nombre y sin nada sonando: es la mejor muestra de su voz.
        if (listener.sampled) who?.let { w -> if (audio.isNotEmpty()) learner.execute { runCatching { w.learn(audio) } } }
        if (greeting) { greeting = false; listener.speaking = ""; voice.stop() }
        val left = Wake.leaving(text)
        when {
            Mute.asks(text) && asked == null -> { show(Phase.LISTENING, "Silenciado"); main.post { pause(true) } }
            Wake.isStop(text) -> if (asked != null) interrupt() else rest()
            // «Dale, gracias» a una pregunta es un sí, no una despedida.
            asked != null && Orders.plainYes(text) != null -> asked?.complete(text)
            Wake.isGoodbye(text, answered) && !(question > 0 && window && Orders.plainYes(text) != null) -> farewell()
            asked != null -> asked?.complete(text)
            store.whileLocked && simple(text) -> answer(text, audio)
            else -> whenUnlocked { if (Glance.share(text) == Glance.Share.ON && !MainActivity.visible) share(true); if (liveNow() && before == null && audio.isNotEmpty() && !Deep.asked(text)) goLive("", audio, left != null) else answer(listOfNotNull(before, left ?: text).joinToString(" "), audio, last = left != null) }
        }
    }
    private fun simple(t: String) = Offline.isQuick(t) && "temporizador" !in Wake.words(t) || Fast.parse(t)?.tool == "musica"
    override fun onSilence() { heardAt = 0; val before = carry; carry = null; val rest = left; left = emptyList(); if (asked == null && before == null && rest.isNotEmpty()) { resume(rest); return }; if (asked == null && before != null) { answer(before, FloatArray(0)); return }; if (asked != null) asked?.complete(null) else if (!nudge()) { if (opened) { opened = false; store.ignored++ }; rest() } }

    // ---- Sacar charla ella ----
    /** Habló sola y todavía no le contestaron. */
    @Volatile private var opened = false
    /** Ya siguió la charla una vez sin que le contesten: no insiste. */
    @Volatile private var nudged = false
    /** Lo último fue charla y no un pedido. */
    @Volatile private var chatty = false
    private val learner = Executors.newSingleThreadExecutor()
    private fun talked() { store.talkedAt = System.currentTimeMillis(); store.ignored = 0; opened = false }

    /** Venían charlando y se quedó callado: sigue ella, una sola vez. */
    private fun nudge(): Boolean {
        if (nudged || !chatty || opened || store.initiative == Spark.How.OFF || !store.followUp) return false
        nudged = true; val t = ++turn; show(Phase.THINKING, "Pensando qué contarte…"); listener.busy()
        brain.execute { val s = runCatching { mind.spark(true) }.getOrNull(); if (t == turn) { if (s == null) rest() else start(s, t, 10.0) } }
        return true
    }
    private val spark = object : Runnable { override fun run() { runCatching { seek() }.onFailure { Log.w(TAG, "iniciativa", it) }; main.removeCallbacks(this); main.postDelayed(this, 60_000) } }

    /** ¿Está ahí y es buen momento para hablarle? */
    internal fun there(): Boolean = !Focus.going && running && ready && State.now.phase == Phase.WAITING && !State.now.muted && asked == null && question == 0L &&
        getSystemService(PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked && !playing() && sound.mode == AudioManager.MODE_NORMAL
    private fun seek() {
        mail()
        val now = System.currentTimeMillis(); val c = java.util.Calendar.getInstance(); val day = c.get(java.util.Calendar.YEAR) * 1000L + c.get(java.util.Calendar.DAY_OF_YEAR)
        // La primera vez cuenta desde que se instaló: no arranca hablando sola.
        if (store.talkedAt == 0L) { store.talkedAt = now; return }
        val today = store.sparkDay.let { if (it.first == day) it.second else 0 }
        if (!Spark.due(store.initiative, now, c.get(java.util.Calendar.HOUR_OF_DAY), store.talkedAt, store.sparkedAt, today, store.ignored) || !there() || Bell.silent(this) || store.mode in QUIET_MODES) return
        store.sparkedAt = now; store.sparkDay = day to today + 1
        Thread {
            val s = runCatching { mind.spark(false) }.getOrNull() ?: return@Thread
            main.post { if (there()) speakFirst(s) }
        }.start()
    }
    /** Saca charla. Con el teléfono en silencio o en no molestar no habla: deja el aviso. */
    fun speakFirst(s: String, options: List<String> = emptyList(), from: String = "") {
        val m = getSystemService(NotificationManager::class.java)
        if (sound.ringerMode != AudioManager.RINGER_MODE_NORMAL || m.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) {
            mind.sparked(s); State.add(Message(false, s, from = from, options = options))
            m.createNotificationChannel(NotificationChannel("charla", "Cuando te saco charla", NotificationManager.IMPORTANCE_DEFAULT))
            Island.post(this, null, 4, Notification.Builder(this, "charla").setSmallIcon(R.drawable.ic_ada).setLargeIcon(logo()).setContentTitle("ADA").setContentText(s).setStyle(Notification.BigTextStyle().bigText(s)).setAutoCancel(true).setColor(GOLD)
                .setContentIntent(PendingIntent.getActivity(this, 6, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)), "charla"); return
        }
        opened = true; nudged = true; val t = ++turn; listener.busy()
        State.update { copy(aloud = true, hearing = Hearing(), talking = false, said = "", reply = null, saying = "", partial = "") }
        brain.execute { if (t == turn) start(s, t, 12.0, options, from) }
    }
    /** Dice algo por su cuenta y se queda escuchando. */
    private fun start(s: String, t: Int, wait: Double, options: List<String> = emptyList(), from: String = "") {
        mind.sparked(s); val m = Message(false, s, from = from, options = options); State.update { copy(messages = (messages + m).takeLast(60), reply = m) }
        val v = voice.open(); val chat = mind.db.chat; lower(); val cutter = SentenceCutter(voice.bites()) { x -> if (t == turn) { listener.speaking += " $x"; show(Phase.SPEAKING, x); voice.say(x) } }; cutter.push(s); cutter.end()
        voice.awaitSilence(); if (t != turn) { clip(chat, v); return }
        listener.speaking = ""; mind.warm(); listener.listen(wait); show(Phase.LISTENING, "Te escucho…")
    }

    /** Se había callado por nada: sigue desde la frase que quedó por la mitad. */
    private fun resume(rest: List<String>) {
        uncut(); val t = ++turn; val v = voice.open(); val chat = mind.db.chat; val said = before; listener.busy()
        rest.forEach { s -> listener.speaking += " $s"; voice.say(s) }; show(Phase.SPEAKING, rest.first())
        brain.execute {
            voice.awaitSilence()
            if (t != turn) { clip(chat, v, "$said "); return@execute }
            mind.db.cut(chat, null); listener.speaking = ""
            if (store.followUp) { listener.listen(10.0); show(Phase.LISTENING, "Seguime contando…") } else rest()
        }
    }
    /** Si la cortaron, en la charla queda anotado hasta dónde se la oyó. */
    private fun clip(chat: String, id: Int, already: String = "") { voice.cut(id)?.takeIf { it.left.isNotEmpty() }?.let { c -> mind.db.cut(chat, (already + c.said).trim().let { if (it.isEmpty()) "" else "$it… " } + SentenceCutter.CUT_MARK) } }

    /** «Gracias, bye bye»: se despide y cierra la charla. */
    private fun farewell() {
        interrupt()
        val t = turn; val s = Phrases.next(Phrases.byes(store.name), null)
        leaving = true; listener.busy(); listener.speaking = s; show(Phase.SPEAKING, s); voice.say(s)
        brain.execute { voice.awaitSilence(); leaving = false; if (t == turn) { listener.speaking = ""; rest() } }
    }

    /** Lee un mensaje a pedido, desde la pantalla. */
    fun aloud(text: String) {
        interrupt(); if (!ready) return
        val t = turn; State.update { copy(aloud = true, said = "", hearing = Hearing(), reply = messages.lastOrNull { it.text == text } ?: Message(false, text), saying = "") }; listener.busy()
        val cutter = SentenceCutter(voice.bites()) { s -> listener.speaking += " $s"; show(Phase.SPEAKING, s); voice.say(s) }; cutter.push(text); cutter.end()
        brain.execute { voice.awaitSilence(); if (t == turn) { listener.speaking = ""; rest() } }
    }
    /** «Ahora no» a la pregunta de Duet. */
    fun dismiss() { question = 0; State.update { copy(asking = null) } }

    private fun typed(text: String, images: List<String>) {
        if (images.isEmpty()) asked?.let { it.complete(text); return }
        val q = question; interrupt(); question = q
        answer(text, null, images = images)
    }

    /** Le hace una pregunta a la persona desde el hilo que piensa, y espera. null si no contestó. */
    private fun ask(q: String, wait: Double = 12.0): String? {
        val t = turn; val f = CompletableFuture<String?>(); val aloud = State.now.aloud || !MainActivity.visible
        cut = false; asked = f; touched = true; State.update { copy(asking = q) }
        try {
            if (aloud) {
                voice.awaitSilence(); if (t != turn) return null
                if (ready) { listener.busy(); listener.speaking = q }
                show(Phase.SPEAKING, q); voice.say(q); voice.awaitSilence()
                if (t != turn) return null
                if (ready && !f.isDone) { listener.speaking = ""; if (listener.mode != Listener.Mode.COMMAND) listener.listen(wait); show(Phase.LISTENING, q) }
            }
            return f.get(if (aloud) 45 + (wait - 12).toLong() else 90, TimeUnit.SECONDS).takeIf { t == turn }
        } catch (e: java.util.concurrent.TimeoutException) { return null } finally {
            asked = null; State.update { copy(asking = null) }
            if (t == turn) { if (ready) listener.busy(); show(Phase.THINKING, "") }
        }
    }

    // ---- El correo con Duet ----

    /** Lo que ofreció contar y lo que quedó por contar. */
    @Volatile private var offered = 0L
    @Volatile private var telling: List<Aviso> = emptyList()
    /** Mira si Duet dejó algo; el correo decide si ya es hora. */
    fun mail() { mind.post.check() }
    /** Algo importante: el aviso escrito ya salió, y si es buen momento, además lo dice. */
    fun announce(a: Aviso) { if (store.initiative != Spark.How.OFF && Bell.mayTalk(this)) { mind.post.about(a); speakFirst(Duet.spoken(a), a.options, To.DUET.label) } else State.add(Message(false, a.text, from = To.DUET.label, options = a.options)) }
    /** Lo cuenta y lo anota como contado. */
    private fun tell(l: List<Aviso>): String { val now = if (l.size > 2) l.take(2) else l; mind.post.told(now); telling = l.drop(2); if (telling.isNotEmpty()) offered = SystemClock.elapsedRealtime(); chips = if (l.size == 1) l[0].options else if (telling.isNotEmpty()) listOf("Sí", "No") else emptyList(); return Duet.tell(l) }
    /** Respuestas para tocar debajo de lo que está por decir. */
    @Volatile private var chips: List<String> = emptyList()

    /** El botón Mandar o lo corregido a mano, desde la pantalla. */
    fun draft(text: String?) { if (State.now.draft != null) asked?.complete(if (text == null) "sí" else EDITED + text) }

    /** Le lee el mensaje para Duet, pregunta y lo manda solo con el sí de la persona, dicho o tocado ahora. */
    private fun deliver(raw: String, reply: String?, notice: Boolean = false, polish: Boolean = false): String {
        val t = turn; var text = raw.trim().replaceFirstChar { it.uppercase() }; val byNotice = notice && Notices.canReply()
        if (!byNotice && !mind.post.on) return "El puente con Duet no está armado, así que ${mind.courier.send(To.DUET, text).said.replaceFirstChar { it.lowercase() }}"
        if (polish) { show(Phase.THINKING, "Preparando el mensaje…"); text = Confirm.clean(runCatching { mind.router.quiet(Confirm.WRITE, text, "mensaje") }.getOrNull(), text) }
        fun keep(why: String): String { Shelf.get(this).change { draft(text, reply) }; State.add(Message(false, text, draft = 1)); return why }
        var again = false; var tries = 0
        try {
            while (true) {
                if (t != turn) return keep("No lo mandé.")
                State.update { copy(draft = text) }
                val said = ask(if (again) "No te entendí. ¿Se lo mando a Duet?" else "Le escribo a Duet: «${text.trimEnd('.')}». ¿Lo mando?", 20.0) ?: return keep("No lo mandé. Te lo dejé en Borradores para Duet.")
                again = false
                if (said.startsWith(EDITED)) { text = said.removePrefix(EDITED).trim().ifEmpty { text }; continue }
                when (Confirm.hear(said)) {
                    Confirm.Said.NO -> return "Ok, no lo mando."
                    Confirm.Said.UNCLEAR -> { if (++tries > 2) return keep("No lo mandé. Te lo dejé en Borradores para Duet."); again = true }
                    Confirm.Said.CHANGE -> { show(Phase.THINKING, "Cambiando el mensaje…"); val now = Confirm.clean(runCatching { mind.router.quiet(Confirm.PROMPT, Confirm.request(text, said), "mensaje") }.getOrNull(), text); if (now == text) return keep("No pude cambiarlo, así que no lo mandé. Te lo dejé en Borradores para Duet."); text = now }
                    Confirm.Said.YES -> {
                        if (t != turn) return keep("No lo mandé.")
                        show(Phase.THINKING, "Mandándoselo a Duet…")
                        if (byNotice && mind.courier.answer(text)) { State.add(Message(false, text, draft = 2)); Shelf.get(this).did("Le contesté a Duet"); return "Listo, le contesté." }
                        try { mind.post.send(text, reply) } catch (e: app.ada.movil.core.llm.CloudError) { return keep("No pude dejárselo. ${e.message} Lo guardé en Borradores para Duet.") }
                        State.add(Message(false, text, draft = 2)); Shelf.get(this).did("Le dejé un mensaje a Duet"); return "Listo, se lo dejé. Lo ve en su próxima pasada."
                    }
                }
            }
        } finally { State.update { copy(draft = null) } }
    }

    /** Lo que resuelve sola en el teléfono, sin pasar por ninguna IA. null si no es para ella. */
    private fun own(text: String): String? {
        val now = SystemClock.elapsedRealtime(); val yes = Orders.plainYes(text)
        // «Sí» a «¿te cuento?».
        if (offered > 0 && now - offered < 90_000 && yes != null) { offered = 0; if (!yes) return "Dale."; return tell(telling.ifEmpty { mind.post.news() }) }
        mind.post.subject()?.let { a -> Duet.option(text, a)?.let { o -> mind.post.about(null); return deliver("Sobre «${a.title}»: ${o.replaceFirstChar { it.lowercase() }}", a.id) } }
        if (Duet.asksNews(text)) { if (!mind.post.on) return "El puente con Duet todavía no está armado. Se activa en Ajustes, en Copia en la nube."
            show(Phase.THINKING, "Mirando qué dejó Duet…"); if (!mind.post.refresh(true) && mind.post.trouble.isNotEmpty()) return "No pude ver lo de Duet. ${mind.post.trouble}"
            return tell(mind.post.news()) }
        mind.post.tasks().let { l -> if (l.isNotEmpty()) { if (Duet.asksTasks(text)) return Duet.tasksSaid(l).also { l.firstOrNull { it.status?.needs == true }?.let { a -> mind.post.told(listOf(a)); chips = a.options } }; Duet.about(text, l)?.let { a -> mind.post.about(a); chips = a.options; return Duet.progress(a) } } }
        if (Ear.asks(text)) return if (mind.butler.show(MainActivity.EAR)) "Dale. Leé las frases como hablás siempre." else "Abrí la app y tocá Test de oído, en Todo a mano."
        // Cocinando, «siguiente» es el paso que sigue y no la canción.
        val k = DeskTalk.parse(text, java.time.LocalDateTime.now()) ?: return null
        if (k is Ask.Style) return when (k.how) { Ask.How.AGAIN, Ask.How.SLOWER -> lastSaid().ifEmpty { return null }.also { voice.slow = k.how == Ask.How.SLOWER }; Ask.How.WRITTEN -> lastSaid().ifEmpty { return null }.let { x -> Shelf.get(this).change { note(x) }; "Listo, te lo guardé en las notas." }; Ask.How.SHORTER -> null }
        return mind.butler.answer(k)
    }
    private fun lastSaid() = State.now.messages.lastOrNull { !it.mine && !it.error && it.draft == 0 }?.text.orEmpty()

    // ---- Rutinas: un pedido atrás del otro ----

    private val steps = java.util.concurrent.ConcurrentLinkedQueue<String>()
    /** [asked]: la pidió recién y ya está contestando, así que los pasos siguen solos después. */
    fun routine(p: Plan, asked: Boolean = false) { steps.clear(); steps.addAll(p.steps); Shelf.get(this).did("Hice la rutina ${p.name}"); if (!asked) main.post { next() } }
    /** Mantener apretada la burbuja: mira la pantalla y la cuenta. */
    fun lookNow() { if (!ready) return; interrupt(); answer("Explicame lo que hay en la pantalla", FloatArray(0)) }
    private fun next() { val s = steps.poll() ?: return; answer(s, FloatArray(0)) }

    // ---- Lo que contesta Duet ----

    /** Si ya contó algo igual en los últimos diez minutos, por el aviso del teléfono o por la base. */
    fun once(vararg text: String): Boolean { val now = System.currentTimeMillis(); val keys = text.map { Screens.plain(it).take(80) }.filter { it.isNotEmpty() }
        synchronized(said) { said.values.removeAll { now - it > 10 * 60_000 }; val old = said.keys.any { o -> keys.any { k -> o.startsWith(k.take(40)) || k.startsWith(o.take(40)) || k.length > 11 && o.length > 11 && (k.take(40) in o || o.take(40) in k) } }; keys.forEach { said[it] = now }; return !old } }

    private val said = LinkedHashMap<String, Long>()
    fun heard(to: To, text: String, buttons: Boolean = false) {
        val now = System.currentTimeMillis(); if (text.isBlank() || !once(text)) return
        State.add(Message(false, text, from = to.label))
        // Solo lee en voz alta lo que contesta a un pedido reciente; lo demás queda escrito.
        if (now - (store.errands.lastOrNull { it.to == to.label }?.at ?: 0) > 10 * 60_000) return
        Thread {
            val end = System.currentTimeMillis() + 40_000
            while (State.now.phase != Phase.WAITING && System.currentTimeMillis() < end) Thread.sleep(200)
            if (running && ready && State.now.phase == Phase.WAITING && !getSystemService(KeyguardManager::class.java).isKeyguardLocked) runCatching { brain.execute { read(to, text, buttons) } }
        }.start()
    }

    private fun read(to: To, text: String, buttons: Boolean) {
        val t = ++turn; val asks = to == To.DUET && (buttons || Orders.isQuestion(text))
        State.update { copy(aloud = true, said = "", hearing = Hearing(), reply = Message(false, text, from = to.label), saying = "") }; listener.busy()
        val clean = SentenceCutter.clean(text); val short = if (clean.length > 500) clean.take(500).substringBeforeLast('.') + ". Lo demás te lo dejé escrito." else clean
        val cutter = SentenceCutter(voice.bites()) { s -> if (t == turn) { listener.speaking += " $s"; show(Phase.SPEAKING, s); voice.say(s) } }
        cutter.push("${to.label} dice: $short"); cutter.end()
        if (asks) { question = System.currentTimeMillis(); val q = question; State.update { copy(asking = "$CHAMIGO_ASKS${text.take(200)}") }; main.postDelayed({ if (question == q) dismiss() }, 5 * 60_000) }
        voice.awaitSilence()
        if (t != turn) return
        listener.speaking = ""; window = asks
        if (asks || store.followUp) { listener.listen(if (asks) 14.0 else 8.0); show(Phase.LISTENING, if (asks) "¿Qué le digo?" else "Te escucho…") } else rest()
    }

    /** Lo último fue una acción que se ve o se oye sola: no hace falta contarla. */
    private var acted = false
    /** Quedó algo sonando: no conviene seguir escuchando. */
    private var sounding = false

    // Mientras charlan, lo que esté sonando se pausa y después sigue solo; así se oye la voz y no la música.
    private val attention by lazy { AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build().let { a ->
        fun of(kind: Int) = AudioFocusRequest.Builder(kind).setAudioAttributes(a).setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS) held = false }.build()
        // En pausa no se cuela nada de lo que suena. Bajito todavía se oiría en el micrófono.
        of(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) to of(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) } }
    private var using: AudioFocusRequest? = null
    @Volatile private var held = false
    @Synchronized private fun lower() { if (!held) { held = true; using = (if (store.quiet) attention.first else attention.second).also { sound.requestAudioFocus(it) } } }
    @Synchronized private fun hush() { held = false; using?.let { sound.abandonAudioFocusRequest(it) }; using = null }

    /** Un toquecito, en vez de una frase, para avisar que ya está. */
    private fun tick() { runCatching { val g = ToneGenerator(AudioManager.STREAM_MUSIC, 45); g.startTone(ToneGenerator.TONE_PROP_ACK, 120); main.postDelayed({ g.release() }, 400) } }

    /** «Conectá NVIDIA», dicho en voz alta: la clave se pega en la pantalla. */
    private fun connect(id: String?): String {
        val opened = (MainActivity.visible || android.provider.Settings.canDrawOverlays(this)) && runCatching { startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.CONNECT).putExtra("id", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        val all = if (id == null) Connections(this, store, mind).summary() + " " else ""
        return all + if (!opened) "Abrime y tocá el botón de los cuatro cuadraditos." else if (id == null) "Te abrí la pantalla para sumar más." else "Te abrí ${Setup.service(id).label.substringBefore(" (")}. Seguí los pasos en la pantalla."
    }

    /** Lo que hay que preguntarle a la IA en vez de «contame de la segunda». */
    private var about = ""
    private fun direct(text: String, spoken: Boolean): Pair<String, List<Pair<String, String>>>? {
        val order = Orders.parse(text)
        if (order == null) when (Glance.share(text)) {
            Glance.Share.OFF -> { val was = State.now.sharing; share(false); acted = false; return (if (was) "Listo, ya no miro." else "No estoy mirando tu pantalla.") to emptyList() }
            Glance.Share.NEVER -> { store.shareCalls = false; share(false); acted = false; return "Dale, solo cuando me lo pidas." to emptyList() }
            Glance.Share.ALWAYS -> { store.shareCalls = true; acted = false; return (if (share(true)) "Dale. Cada vez que me llames voy a ver tu pantalla." else "Dale. Primero elegime como asistente del teléfono, que te abrí los ajustes.") to emptyList() }
            // Adelante está ella misma: queda prendida para cuando salga.
            Glance.Share.ON -> if (MainActivity.visible) { acted = false; return (if (share(true)) "Dale. Abrí lo que quieras mostrarme y te sigo desde ahí." else "Primero elegime como asistente del teléfono, que te abrí los ajustes.") to emptyList() }
            null -> {}
        }
        if (order == null && callSince > 0) Ring.asks(text)?.let { low(it); acted = false; return "Dale." to emptyList() }
        if (order == null) Far.parse(text)?.let { f -> if (store.deviceNames.isEmpty()) return@let
            show(Phase.THINKING, "Hablando con la compu…"); return mind.phone.device(f.action, f.data, -1, -1, f.where, true) to emptyList() }
        val quick = order == null && Offline.isQuick(text)
        val waiting = question > 0 && System.currentTimeMillis() - question < 5 * 60_000
        if (waiting && order == null && !quick && (spoken && window || Orders.yes(text) != null)) {
            question = 0; State.update { copy(asking = null) }
            val yes = Orders.plainYes(text)
            return deliver(when (yes) { true -> "Sí, confirmo."; false -> "No."; null -> text }, null, notice = true) to emptyList()
        }
        window = false
        Setup.parse(text)?.let { s -> acted = false; return (mind.setup(s) ?: connect(s.connect)) to emptyList() }
        // «Ya tomé agua», «marcá que leí»: se anota sin preguntarle a nadie.
        if (order == null) { val b = Book.get(this); HabitTalk.parse(text, b.habits)?.let { k -> acted = false; val h = k.habit ?: return b.habits.run { if (all.isEmpty()) "Todavía no tenés ninguno. Decime cuál querés empezar." else left().let { l -> if (l.isEmpty()) "Hoy ya está todo hecho." else "Te ${if (l.size == 1) "falta" else "faltan"} ${l.joinToString(", ") { it.name }}." } } to emptyList()
            val day = java.time.LocalDate.now().toEpochDay() - if (k.yesterday) 1 else 0
            return (if (k.undo) { b.change { undo(h.id, day) }; "Listo, saqué ${h.name}." } else b.check(h, day, k.times)) to emptyList() } }
        if (order == null) own(text)?.let { acted = false; return it to emptyList() }
        if (order == null) {
            tuned(text)?.let { a -> val s = shownSongs[a.which]; when (a.what) {
                Tune.What.PLAY -> { show(Phase.THINKING, "Buscando ${s.title}…"); hush(); val said = Songs.start(this, s); acted = !said.startsWith("Todavía no") && !said.startsWith("Preparé"); sounding = true; return said to emptyList() }
                Tune.What.SAVE -> { acted = false; return Songs.save(this, s) to emptyList() }
                Tune.What.ABOUT -> { about = Tune.about(s); return null } } }
            Tune.parse(text)?.let { hum -> val r = tune(hum); acted = false; mind.phone.display(r.songs); return Tune.told(r, hum) to emptyList() }
        }
        val cooking = store.mode == Mode.KITCHEN && Wake.words(text).joinToString(" ") in setOf("siguiente", "anterior")
        if (order == null && !cooking) Fast.parse(text)?.let { a ->
            if (a.tool == "reproducir") show(Phase.THINKING, "Buscando ${a.data["nombre"]}…")
            // Para pausar, primero la pausa: si no, la música vuelve a arrancar al soltarla.
            val pause = a.tool == "musica" && a.data["accion"] == "pausar"; if (!pause) hush()
            val said = try { mind.phone.run(a.tool, a.json()).also { if (pause) hush() } } catch (e: IllegalArgumentException) { if (a.tool == "abrir_app") return null; throw e }
            acted = !said.startsWith("Todavía no") && !said.startsWith("Abrí ") && !said.startsWith("Preparé") || a.tool == "abrir_app"
            // Un recordatorio no se ve: conviene escuchar que quedó.
            if (a.tool == "poner_temporizador") acted = false
            Shelf.get(this).did(said.trimEnd('.').take(120)); sounding = a.tool == "reproducir" || a.tool == "musica" && a.data["accion"] != "pausar" || a.tool == "mapa"
            return (if (a.tool == "musica") when (a.data["accion"]) { "pausar" -> "Pausado."; "reproducir" -> "Dale."; "siguiente" -> "Siguiente."; else -> "Vuelvo al anterior." } else said) to emptyList()
        }
        if (quick) { return mind.offline(text)?.let { acted = ACTION.containsMatchIn(Wake.plain(text)) && "alarma" !in it && "acepta" !in it; it to emptyList() } }
        if (order == null) return null
        if (order.to == To.DUET) { question = 0; State.update { copy(asking = null) }; return deliver(order.text, null, polish = true) to emptyList() }
        show(Phase.THINKING, "Se lo paso a ${order.to.label}…")
        val s = mind.courier.send(order.to, order.text)
        return s.said to if (s.link.isEmpty()) emptyList() else listOf("Ver la sesión de Claude Code" to s.link)
    }
    override fun onIgnored(text: String) { if (store.testServer != null) Log.i(TAG, "ignorado: $text") }
    override fun onStop() { val q = question; interrupt(); question = q }

    // ---- Con el teléfono bloqueado, primero hay que desbloquearlo ----

    private var afterUnlock: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { if (afterUnlock != null) interrupt() }
    private val userPresent = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = unlocked() }

    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked
    /** Escuchó algo que necesita el teléfono abierto y todavía no lo desbloquearon. */
    val needsUnlock get() = afterUnlock != null
    private var lastLocked: String? = null

    private fun whenUnlocked(go: () -> Unit) {
        if (!locked()) {
            // Apagada pero sin bloquear: se prende y sigue.
            if (!getSystemService(PowerManager::class.java).isInteractive) main.post { lightUp() }
            go(); return
        }
        turn++
        listener.busy()
        val ask = Phrases.next(Phrases.locked(store.name), lastLocked); lastLocked = ask
        listener.speaking = ask
        show(Phase.SPEAKING, ask); voice.say(ask)
        main.post { needUnlock(go) }
    }
    private fun needUnlock(go: () -> Unit) {
        afterUnlock = go
        main.removeCallbacks(giveUp); main.postDelayed(giveUp, if (store.testServer != null) 300_000 else 45_000)
        if (UnlockActivity.current?.need() != true) lightUp()
    }

    private fun lightUp() { runCatching { startActivity(Intent(this, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }.onFailure { Log.w(TAG, "pantalla", it) } }

    /** Avisan el sistema o la pantalla de desbloqueo; solo cuenta la primera vez. */
    fun unlocked() { main.post {
        // Lo desbloqueó por su cuenta mientras charlaban: se sigue igual, sin la pantalla de espera.
        val go = afterUnlock ?: run { if (!locked()) UnlockActivity.current?.leave(); return@post }
        if (locked()) { main.postDelayed({ unlocked() }, 200); return@post }
        afterUnlock = null; main.removeCallbacks(giveUp)
        if (heardAt > 0) heardAt = SystemClock.elapsedRealtime()
        voice.stop(); go()
        main.postDelayed({ UnlockActivity.current?.leave() }, 300)
    } }

    /** Ya le contestó algo en esta charla. */
    @Volatile private var answered = false
    private fun rest() { hangLive(); answered = false; heardAt = 0; turn++; window = false; listener.rest(); show(Phase.WAITING, ""); main.post { if (afterUnlock == null) UnlockActivity.current?.leave() } }

    fun interrupt() {
        hangLive()
        val v = voice.now; val talking = ready && State.now.phase == Phase.SPEAKING && listener.speaking.isNotBlank()
        if (callSince > 0) hungUp = SystemClock.elapsedRealtime()
        if (opened) { opened = false; store.ignored++ }
        steps.clear(); offered = 0; heardAt = 0; turn++; carry = null; pendingText = null; left = emptyList(); voice.stop(); asked?.complete(null); mind.courier.cancel(); question = 0; window = false
        if (talking) markCut(voice.cut(v)?.said.orEmpty())
        State.update { copy(asking = null, partial = "", talking = false, hearing = Hearing(), saying = "") }
        main.post { afterUnlock = null; UnlockActivity.current?.leave() }
        if (working) Thread { mind.router.abort() }.start()
        if (ready) { listener.speaking = ""; listener.rest() }
        show(Phase.WAITING, "")
    }

    /** [last]: ya se despidió, así que después de contestar no se sigue escuchando. */
    private fun answer(heard: String, audio: FloatArray?, last: Boolean = false, images: List<String> = emptyList()) {
        hangLive(); talked(); val t = ++turn; val mute = audio == null && !store.readTyped && MainActivity.visible
        State.update { copy(aloud = !mute, partial = "", said = heard, hearing = Hearing(), talking = false, reply = null, saying = "") }
        if (ready) listener.busy()
        pendingText = heard.takeIf { audio != null }; touched = false; acted = false; wordAt = 0
        show(Phase.THINKING, heard)
        brain.execute {
            if (t != turn) return@execute
            var text = heard
            if (audio != null && audio.isNotEmpty() && store.cloudEars && store.voiceKey.isNotEmpty() && !Offline.isQuick(heard) && Fast.parse(heard)?.closed != true) {
                runCatching { ElevenLabs({ store.voiceKey }, store.testServer ?: ElevenLabs.BASE).transcribe(audio) }.getOrNull()?.let { s -> val said = Wake.detect(s)?.command ?: s; if (said.isNotBlank()) text = said }
            }
            if (t != turn) return@execute
            if (text != heard) State.update { copy(said = text) }
            if (newTopic) { newTopic = false; if (audio != null && !MainActivity.visible) mind.fresh() }
            // Abrir la charla tarda un instante: si mientras tanto siguió hablando, esto va junto con lo que sigue.
            if (t != turn) return@execute
            State.add(Message(true, text, images = images))
            // Siguió hablando justo ahora: esto va a ir junto con lo que sigue.
            if (t != turn && carry == heard) { State.update { copy(messages = if (messages.lastOrNull()?.let { it.mine && it.text == text } == true) messages.dropLast(1) else messages) }; return@execute }
            // Sin nada escrito, igual hace falta decirle algo a la IA.
            val pics = images.count { !Attach.isRef(it) }
            if (text.isBlank()) text = if (images.any(Attach::isRef)) "Mirá esto y decime en pocas palabras qué es." else if (pics == 1) "¿Qué ves en esta imagen?" else "¿Qué ves en estas imágenes?"
            val asks = text; val chat = mind.db.chat; text = mind.files.join(text, images)
            var spoke = false; var stored = false; val v = voice.open(); val began = heardAt
            fun say(s: String) {
                if (t != turn) return
                // Todavía le están hablando: se aguanta hasta que haya un hueco, y si era para ella, esto ya no va.
                if (!spoke && !mute && ready && audio != null && !noisy()) { var n = 0; while (listener.overlap && t == turn && n++ < 45) Thread.sleep(40); if (t != turn) return }
                spoke = true; if (mute) return
                if (ready) listener.speaking += " $s"
                voice.say(s); show(Phase.SPEAKING, s)
            }
            /** Lo que ya está entero también va por partes: una voz lenta no puede armar todo de una. */
            fun tell(s: String) { if (s.length < 170) say(s) else SentenceCutter(voice.bites(), ::say).run { push(s); end() } }
            val cutter = SentenceCutter(voice.bites(), ::say); val live = StringBuilder(); var drawn = 0L
            fun draw(force: Boolean = false) { val n = SystemClock.elapsedRealtime(); if (t == turn && (force || n - drawn > 70)) { drawn = n; val s = live.toString(); State.update { copy(partial = s) } } }
            fun done(m: Message) { if (t == turn) State.update { copy(messages = (messages + m).takeLast(60), partial = "", reply = m) } }
            working = true; chatty = false
            // Contesta derecho. Solo si de verdad está tardando pide un momento, una vez.
            var asked1 = false
            fun stall(ms: Long) { if (audio != null && !mute) main.postDelayed({ if (t == turn && working && !spoke && !asked1 && !acted && !sounding && !tuning && asked == null && Fast.parse(asks) == null) {
                Phrases.WAITING.filter(voice::kept).ifEmpty { null }?.let { l -> asked1 = true; val f = Phrases.next(l, lastFiller); lastFiller = f; if (ready) listener.speaking += " $f"; voice.say(f, filler = true) } } }, ms) }
            stall(THOUGHT); var parted = false
            try {
                acted = false; sounding = false; mind.phone.fresh(asks)
                if (images.isEmpty()) mind.visit(text)?.let { s -> done(Message(false, s)); tell(s); throw Done() }
                chips = emptyList(); about = ""; if (images.isEmpty()) direct(text, audio != null)?.let { (s, links) -> val made = mind.phone.pictures().map { it.name }; mind.note(text, s, made); stored = true; done(Message(false, s, links, images = made, options = chips)); if (!acted || store.sayActions) tell(s) else if (!mute && !sounding) tick(); throw Done() }
                val deep = Deep.asked(asks) && mind.canDeep()
                if (deep) { say(Phrases.next(THINKING_WORDS, null)); show(Phase.THINKING, "Pensándolo a fondo…") }
                // «Explicame lo que hay en la pantalla»: la mira antes de preguntarle a la IA, así tarda menos.
                var sent = about.ifEmpty { text }; var shown = images
                val shares = State.now.sharing && audio != null && !locked()
                if (images.isEmpty() && (shares || Glance.asks(asks)) && !MainActivity.visible && !pointsAtMine(asks)) {
                    val asked2 = Glance.asks(asks) || Glance.share(asks) != null
                    // Compartiéndola, si esta app no se deja ver, igual contesta.
                    val l = if (shares) runCatching { (seen?.takeIf { SystemClock.elapsedRealtime() - seenAt < 6000 } ?: peep(true))?.get(8, TimeUnit.SECONDS) }.getOrNull() else null; seen = null; if (t != turn) throw Cancelled()
                    val (pic, words) = if (l != null && (l.pic != null || l.text.isNotBlank())) l.pic to l.text else if (shares && !asked2) null to "" else glimpse(); if (t != turn) throw Cancelled()
                    if (pic != null || words.isNotBlank()) sent = text + if (asked2) Glance.brief(words, pic != null) else Glance.along(words, pic != null)
                    if (pic != null) { shown = listOf(pic); State.update { copy(messages = messages.lastOrNull()?.takeIf { it.mine && it.text == asks }?.let { messages.dropLast(1) + Message(true, asks, images = shown) } ?: messages) } }
                }
                val r = mind.router.ask(sent, object : Stream {
                    override fun onText(delta: String) { if (live.isEmpty() && began > 0) { wordAt = SystemClock.elapsedRealtime() - began; Gauge.time(Gauge.TOKEN, wordAt) }; live.append(delta); draw(); if (t == turn && !mute) voice.expect(); cutter.push(delta) }
                    override fun onStatus(status: String) {
                        if (t != turn) return
                        touched = true; cutter.end(); if (live.isNotEmpty() && !live.endsWith("\n")) live.append("\n"); draw(true)
                        if (status.startsWith("Buscando")) stall(SEEKING)
                        show(Phase.THINKING, status)
                    }
                    override fun cancelled() = t != turn
                }, deep, shown)
                cutter.end(); voice.complete(); stored = true; answered = true; parted = Bye.mutual(asks, r.text)
                pendingText = null; done(Message(false, Phrases.direct(SentenceCutter.unstamp(r.text).trim()).ifEmpty { "Listo." }, r.links, images = r.images))
                if (!spoke) say("Listo.")
                if (r.links.isNotEmpty() && r.images.isEmpty() && store.examples) illustrate(asks, r.text, chat)
                chatty = !touched && !deep && Spark.chatty(asks, r.text)
                mind.after(asks)
            } catch (e: Done) {
            } catch (e: Cancelled) {
                // La cortaron a mitad de la respuesta: queda lo que llegó a decir, para que se entienda lo que sigue.
                val part = SentenceCutter.unstamp(live.toString()).trim()
                if (spoke && !touched && part.isNotEmpty() && mind.db.chat == chat) { mind.note(text, "$part…"); voice.awaitSilence(); clip(chat, v); State.update { copy(messages = (messages + Message(false, "$part…", cut = true)).takeLast(60)) } }
                return@execute
            } catch (e: NoLook) {
                if (t != turn) return@execute
                done(Message(false, e.message!!)); say(e.message!!)
            } catch (e: IllegalArgumentException) {
                if (t != turn) return@execute
                if ("a persona" !in e.message.orEmpty()) Report.note(Faults.ACTION, e.message.orEmpty().substringBefore(". ").take(140)); done(Message(false, e.message ?: "No se pudo hacer.", error = true)); say(e.message ?: "No se pudo hacer.")
            } catch (e: Unavailable) {
                if (t != turn) return@execute
                // Sin ninguna IA, lo simple lo hace sola.
                val alone = mind.offline(text); val s = alone ?: if (e.offline && store.name.isNotEmpty()) "No tengo conexión, ${store.name}." else e.message!!
                done(Message(false, s, error = alone == null)); say(s)
            } catch (e: AdaError) {
                if (t != turn) return@execute
                Report.note(Faults.AI, e.message!!); done(Message(false, e.message!!, error = true)); say(e.message!!)
            } catch (e: Exception) {
                if (t != turn) return@execute
                Log.e(TAG, "respuesta", e); Report.note(Faults.OTHER, "No pude contestar", e); done(Message(false, "Algo falló y no pude contestarte.", error = true)); say("Algo falló y no pude contestarte.")
            } finally { voice.complete(); working = false; if (t == turn) pendingText = null }
            voice.awaitSilence()
            if (t != turn) { if (stored && spoke) clip(chat, v); return@execute }
            if (!ready) { show(Phase.LOADING, ""); return@execute }
            listener.speaking = ""; voice.slow = false; hers(); if (audio != null) rhythm.fine()
            if (steps.isNotEmpty()) { main.post { next() }; return@execute }
            // La IA puso algo a sonar: escuchar ahora sería escuchar eso.
            if (touched && store.quiet && playing()) sounding = true
            if (audio != null && store.followUp && !last && !parted && !sounding) { mind.warm(); listener.listen(10.0); show(Phase.LISTENING, "Seguime contando…") } else rest()
        }
    }

    /** Pregunta por una foto que ella acaba de mostrar, no por lo que hay atrás. */
    private fun pointsAtMine(s: String) = "pantalla" !in Wake.words(s) && State.now.messages.lastOrNull { !it.mine }?.images?.isNotEmpty() == true && Wake.words(s).any { it.startsWith("imagen") || it.startsWith("foto") }

    /** Mira la pantalla una vez: la imagen guardada, si hay quien la entienda, y lo que se lee. La primera vez pide permiso. */
    private fun glimpse(): Pair<String?, String> {
        val t = turn
        if (MainActivity.visible) throw NoLook("Adelante está mi propia ventana. Abrí lo que quieras que mire y llamame desde ahí.")
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) throw NoLook("Con el celular bloqueado no veo la pantalla. Desbloquealo y pedímelo de nuevo.")
        if (Eyes.service == null) { openAssistant(); throw NoLook("Para ver la pantalla tengo que ser la asistente del teléfono. Te abrí los ajustes: elegime en «App de asistencia digital» y pedímelo de nuevo.") }
        if (!store.mayLook) {
            if (Orders.yes(ask("Para eso tengo que ver tu pantalla. ¿Me dejás mirarla cada vez que me lo pidas?").orEmpty()) != true) throw NoLook("Dale, no miro nada.")
            store.mayLook = true
        }
        if (t != turn) throw Cancelled()
        show(Phase.THINKING, "Mirando la pantalla…")
        val (seen, clear, pic) = snap()
        if (t != turn) throw Cancelled()
        if (pic == null && seen.text.isBlank()) {
            if (clear != null) throw NoLook("Para mirar la pantalla necesito una IA que entienda imágenes, como Gemini, que es gratis. Se carga en Conexiones.")
            if (seen.off) { openAssistant(); throw NoLook("Android no me deja ver la pantalla. En los ajustes que te abrí, prendé los permisos de la asistente para ver el texto y las imágenes de la pantalla.") }
            throw NoLook(if (seen.late) "No llegué a ver la pantalla. Probá de nuevo." else "Esta app no deja que se vea su pantalla. Pasa con las del banco y las de claves.")
        }
        return pic to seen.text
    }
    /** Se corre todo lo suyo, saca una foto y vuelve. */
    private fun snap(): Triple<Eyes.Seen, android.graphics.Bitmap?, String?> {
        halo.veil(true); bubble.veil(true); island.veil(true)
        val s = try { Thread.sleep(180); Eyes.look() } finally { halo.veil(false); bubble.veil(false); island.veil(false) }
        val clear = s.image?.takeIf { !Eyes.blank(it) }
        return Triple(s, clear, clear?.takeIf { mind.sees() }?.let { b -> val o = java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, o); mind.photos.add(o.toByteArray(), Photos.SCREEN, side = 1600) })
    }

    // ---- La pantalla compartida: la prende y la apaga la persona ----

    private class Look(val pic: String?, val text: String) { private val at = SystemClock.elapsedRealtime(); fun fresh() = SystemClock.elapsedRealtime() - at < 6000 }
    private val looker = Executors.newCachedThreadPool()
    @Volatile private var seen: java.util.concurrent.Future<Look>? = null
    @Volatile private var seenAt = 0L
    /** Mira una vez mientras la persona habla, para tenerlo listo. Nunca si no la está compartiendo. */
    @Synchronized private fun peep(now: Boolean = false): java.util.concurrent.Future<Look>? {
        if (!State.now.sharing || MainActivity.visible || locked() || Eyes.service == null) return null
        val old = seen; if (old != null && !now && SystemClock.elapsedRealtime() - seenAt < 3000) return old
        seenAt = SystemClock.elapsedRealtime(); return looker.submit(java.util.concurrent.Callable { val (s, _, pic) = snap(); Look(pic, s.text) }).also { seen = it }
    }
    /** Prende o apaga. Devuelve false si Android todavía no la deja. */
    fun share(on: Boolean): Boolean {
        if (!on) { seen = null; State.update { copy(sharing = false) }; return true }
        if (Eyes.service == null) { State.update { copy(sharing = false) }; openAssistant(); android.widget.Toast.makeText(this, "Para ver tu pantalla, elegime como «App de asistencia digital»", android.widget.Toast.LENGTH_LONG).show(); return false }
        State.update { copy(sharing = true, low = true) }; return true
    }

    // ---- El anillo ----

    fun low(on: Boolean) { if (State.now.low != on) State.update { copy(low = on) } }
    private var shown: Any? = null
    /** Si hay algo para mostrar, el anillo baja solo. Si la persona lo vuelve a subir, queda arriba hasta lo próximo. */
    private fun reveal(s: State) { if (callSince == 0L) { shown = null; return }
        val now: Any = s.draft ?: s.asking ?: s.reply?.takeIf { !it.cut && (it.images.isNotEmpty() || it.links.isNotEmpty() || it.options.isNotEmpty()) } ?: return
        if (now === shown || now == shown) return; shown = now; low(true) }
    private fun openAssistant() { if (android.provider.Settings.canDrawOverlays(this)) runCatching { startActivity(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    /** Las fotos llegan después: la respuesta no las espera. */
    private fun illustrate(asked: String, answer: String, chat: String) {
        val shown = State.now.messages.lastOrNull { !it.mine } ?: return; val id = mind.db.lastAnswer(chat) ?: return
        Thread({
            val pics = mind.examples(asked, answer); if (pics.isEmpty()) return@Thread
            mind.db.illustrate(id, pics)
            State.update { val i = messages.indexOfLast { it === shown || !it.mine && it.text == shown.text && it.links === shown.links }; if (i < 0) this else { val m = messages[i].with(images = pics); copy(messages = messages.toMutableList().also { it[i] = m }, reply = if (reply === messages[i]) m else reply) } }
        }, "ada-ejemplos").start()
    }

    private var lastFiller: String? = null
    private var sampledVoice = ""
    /** Una vez por voz, se queda con cómo suena ella misma para reconocerse. */
    private fun hers() { val v = store.voice + store.pace; if (v == sampledVoice) return; val a = voice.played.sample(Listener.RATE * 3) ?: return; sampledVoice = v; learner.execute { runCatching { who?.hers(a) } } }

    // ---- Grabar la llamada y dictado para otras apps ----

    @Volatile private var ears: ((FloatArray) -> String)? = null
    /** Cómo salió una repetición: el llamado y, si no sirvió, por qué. [ended]: dijo «listo». */
    class Lesson(val label: String?, val problem: String? = null, val ended: Boolean = false)
    /** [label]: el llamado que escribió y está diciendo. [insist]: ya van varias que sonaron raras, así que esta vale igual. */
    fun teach(label: String, insist: Boolean = false, done: (Lesson) -> Unit) {
        val hear = ears ?: return; if (!ready) return
        pause(false)
        listener.capture = { a ->
            val m = Listener.margin(a); val first = hear(m).trim(); val p = print
            // Se guarda lo que oye a distintos ritmos: así después reconoce el llamado aunque lo escriba mal.
            val heard = (listOf(first) + recognizer?.let { r -> Ear.PACES.map { r.raw(m, it).trim() } }.orEmpty()).filter { it.isNotBlank() }.distinct()
            val out = when {
                Wake.words(first).joinToString(" ") in setOf("listo", "ya esta", "listo ada") -> Lesson(label, ended = true)
                !insist && heard.none { Calls.same(label, it) } && p.differs(label, a) -> Lesson(label, "Esa me sonó muy distinta a las otras. Repetila.")
                !p.add(a, label, heard.joinToString("${Calls.OR}")) -> Lesson(label, "Salió muy corta o muy larga. Otra vez.")
                else -> { print = p; store.savePrint(p); Lesson(label) }
            }
            Handler(Looper.getMainLooper()).post { done(out) }
        }
    }
    /** Le pasa al oído lo que salió del test de transcripción. */
    fun tuneEar() { recognizer?.let { it.pace = store.earPace / 100f; it.fixes = store.earFixes } }
    /** Escucha una frase y devuelve qué se entiende a cada ritmo, sin corregir nada ni guardar el audio. */
    fun read(done: (List<String>) -> Unit): Boolean { val r = recognizer ?: return false; if (!ready) return false
        pause(false); listener.capture = { a -> val m = Listener.margin(a); val l = Ear.PACES.map { r.raw(m, it).trim() }; Handler(Looper.getMainLooper()).post { done(l) } }; return true }
    /** Los llamados que sabe, con cuántas grabaciones tiene cada uno. */
    fun calls(): Map<String, Int> = print.calls
    fun forgetCall(label: String) { val p = print.without(label); print = p; if (p.size == 0) store.clearPrint() else store.savePrint(p) }
    fun stopTeaching() { if (ready) listener.capture = null }
    fun forgetVoices() { who?.forget() ?: run { store.voices = "" } }

    fun dictate(done: (String) -> Unit): Boolean {
        val r = recognizer ?: return false
        if (!ready) return false
        pause(false)
        listener.capture = { a -> done(r.transcribe(a)) }
        return true
    }

    fun phoneVoices() = voice.phoneVoices()

    // ---- Pantalla ----

    private fun show(p: Phase, text: String) {
        if (store.testServer != null) Log.i(TAG, "$p $text")
        State.update { copy(phase = if (ready || p != Phase.WAITING) p else Phase.LOADING, line = text) }
        if (p == Phase.LISTENING) lower() else if (p == Phase.WAITING) hush()
        val on = State.now.aloud && (p == Phase.LISTENING || p == Phase.THINKING || p == Phase.SPEAKING)
        glow()
        if (on != (callSince > 0)) { callSince = if (on) System.currentTimeMillis() else 0; notice(); turned(on) }
    }

    /** Empezó o terminó una charla: el anillo arranca en el medio, y lo de esa charla se termina con ella. */
    private fun turned(on: Boolean) {
        if (on) { val s = State.now.sharing || store.shareCalls && Eyes.service != null; State.update { copy(low = s, sharing = s) } }
        else { seen = null; State.update { copy(low = false, sharing = false) }; if (passing) main.post { if (callSince == 0L) pause(false) } }
    }
    /** La luz de afuera. En la charla no hace falta: ahí la pone la propia pantalla. */
    private fun glow() { val s = State.now; val on = s.aloud && (s.phase == Phase.LISTENING || s.phase == Phase.THINKING || s.phase == Phase.SPEAKING) && !MainActivity.inChat
        halo.show(on, if (MainActivity.visible || store.bubble && !island.talks() || bubble.frame != null) Shine.LIGHT else Shine.CALL) }

    /** Desde cuándo están hablando; 0 si está en espera. */
    @Volatile private var callSince = 0L
    /** Cambió el color elegido. */
    internal fun recolor() { notice(); bubble.show(State.now); island.show(State.now) }
    /** Si la persona sacó el aviso, no se lo vuelve a poner. */
    private fun notice() { if (running) runCatching { getSystemService(NotificationManager::class.java).run { if (activeNotifications.any { it.id == 1 }) notify(1, notification()) } }.onFailure { Log.w(TAG, "aviso", it) } }

    /** El aro de ADA en dorado, sin fondo. */
    private fun logo(): android.graphics.drawable.Icon {
        val n = (72 * resources.displayMetrics.density).toInt(); val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        getDrawable(R.drawable.ic_ada)!!.mutate().run { setTint(GOLD); val m = n / 12; setBounds(m, m, n - m, n - m); draw(android.graphics.Canvas(b)) }
        return android.graphics.drawable.Icon.createWithBitmap(b)
    }

    /**
     * El aviso que Android le exige a toda app que escucha de fondo. Va mudo y lo más chico posible, y trae el botón
     * para sacarlo: eso lo puede hacer solo la persona. Lo que pasa se ve en la pestaña del costado.
     */
    private fun notification() = quietNote(this, if (State.now.muted) "Micrófono silenciado" else "Despierta")

    override fun onDestroy() {
        running = false; ready = false; instance = null; turn++; hangLive(); agent.stop()
        runCatching { unregisterReceiver(userPresent) }; hush(); voice.close(); halo.close(); State.floating = null; bubble.close(); island.close(); brain.shutdownNow(); looker.shutdownNow()
        wake?.let { if (it.isHeld) it.release() }
        State.update { copy(phase = Phase.OFF, line = "", muted = false, talking = false, hearing = Hearing(), low = false, sharing = false) }
        callSince = 0; main.removeCallbacksAndMessages(null); learner.shutdown(); super.onDestroy()
    }

    companion object {
        private const val TAG = "ADA"
        const val STOP = "stop"; const val LISTEN = "listen"; const val SAY = "say"; const val CONFIG = "config"; const val SAMPLE = "sample"; const val PAUSE = "pause"; const val HANG = "hang"
        private const val AWAKE = "oido"
        internal fun quietNote(c: Context, text: String): Notification { val m = c.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel(AWAKE, "ADA despierta", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_SECRET })
            runCatching { m.deleteNotificationChannel("llamada") }
            return Notification.Builder(c, AWAKE).setSmallIcon(R.drawable.ic_ada).setContentTitle("ADA").setContentText(text).setOnlyAlertOnce(true).setShowWhen(false).setColor(GOLD).setVisibility(Notification.VISIBILITY_SECRET)
                .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_hide), "Sacar este aviso", PendingIntent.getActivity(c, 6, unseen(c), PendingIntent.FLAG_IMMUTABLE)).build()).build() }
        /** La pantalla de Android donde se apaga el aviso de «despierta». Los demás avisos quedan. */
        fun unseen(c: Context): Intent = Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, AWAKE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        fun hidden(c: Context) = c.getSystemService(NotificationManager::class.java).run { !areNotificationsEnabled() || getNotificationChannel(AWAKE)?.importance == NotificationManager.IMPORTANCE_NONE }
        private val GOLD get() = Tint.now.main
        /** Volver a llamarla enseguida de cortarla sigue la misma charla. */
        private const val SAME_CALL = 3000L
        /** Cuánto aguanta callada antes de pedir un momento: buscando algo, y pensando. */
        private const val SEEKING = 1200L; private const val THOUGHT = 5000L
        private val EARS = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, 26 /* auriculares Bluetooth LE */)
        /** Marca la pregunta de Duet, que se contesta aunque pase un rato. */
        private const val EDITED = "\u0001"
        private val QUIET_MODES = setOf(Mode.NIGHT, Mode.WORK, Mode.STUDY, Mode.CAR)
        const val CHAMIGO_ASKS = "Duet pregunta: "
        private val ACTION = Regex("volumen|linterna|temporizador|timer|musica|cancion|tema")
        private val THINKING_WORDS = listOf("Dale, lo pienso bien. Dame un momento.", "Bueno, me tomo un ratito para pensarlo.", "Lo pienso a fondo y te digo.")
        @Volatile var instance: AdaService? = null; private set

        fun send(c: Context, action: String? = null, text: String? = null, images: List<String> = emptyList()) {
            if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
            try {
                c.startForegroundService(Intent(c, AdaService::class.java).setAction(action).putExtra("text", text).putStringArrayListExtra("images", ArrayList(images)))
            } catch (e: Exception) {
                Log.w(TAG, "no arrancó", e); if (!Sleeper.start(c)) offerTap(c)
            }
        }

        /** Si Android no la deja arrancar sola, queda un aviso para despertarla con un toque. */
        fun offerTap(c: Context) {
            val m = c.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel("aviso", "Mis avisos", NotificationManager.IMPORTANCE_HIGH))
            m.notify(2, Notification.Builder(c, "aviso").setSmallIcon(R.drawable.ic_ada).setContentTitle("Me quedé dormida").setContentText("Tocá para que vuelva a escucharte.")
                .setContentIntent(PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build())
        }
    }
}
