package app.ada.movil.core

/** Corta el audio en tramos con voz. */
interface Segmenter {
    fun accept(chunk: FloatArray)
    fun speaking(): Boolean
    /** Próximo tramo terminado: posición de inicio (en muestras desde el arranque) y largo. */
    fun next(): Pair<Long, Int>?
}

/**
 * El oído de ADA. Recibe el micrófono de a pedacitos y decide cuándo la llaman,
 * qué le piden y cuándo la hacen callar. El tiempo se mide en muestras de audio.
 */
class Listener(
    private val segmenter: Segmenter,
    private val transcribe: (FloatArray) -> String,
    private val print: () -> VoicePrint,
    private val out: Out,
    private val near: Near? = null,
    /** ¿Es una orden completa, que se puede hacer sin esperar a ver si sigue? */
    private val quick: (String) -> Boolean = { false },
    /** ¿Es una orden conocida? Pegada al llamado se atiende aunque sea cortita; otra cosa de una o dos palabras suele ser el llamado mal oído. */
    private val order: (String) -> Boolean = quick,
    /** Segundos de más que se esperan antes de contestar, por si la persona solo estaba tomando aire. */
    private val extra: () -> Double = { CALM },
    /** ¿Se la puede interrumpir hablándole encima, sin nombrarla? */
    private val open: () -> Boolean = { true },
    /** ¿Hay alguien leyendo lo que se va entendiendo? Si no, no se gasta en transcribir de más. */
    private val watched: () -> Boolean = { false },
    /** ¿Esta voz es de otro lado? El segundo dato avisa que puede ser ella misma o algo que suena en el teléfono. */
    private val stranger: (FloatArray, Boolean) -> Boolean = { _, _ -> false },
    /** ¿Está sonando algo en el teléfono, como una canción o un video? */
    private val noisy: () -> Boolean = { false },
    /** ¿Esto es solo la propia voz de ADA que vuelve por el micrófono? */
    private val hers: (FloatArray) -> Boolean = { false },
) {
    enum class Mode { WAITING, COMMAND, BUSY }

    interface Out {
        /** La llamaron: hay que contestar ya, y el pedido viene después. */
        fun onCalled()
        /** La llamaron y dijeron el pedido sin parar. */
        fun onHearing()
        fun onCommand(text: String, audio: FloatArray)
        /** Nadie dijo nada. */
        fun onSilence()
        fun onStop()
        /** Le hablan encima. Devuelve true si se calló y ahora va a escuchar. */
        fun onBarge(): Boolean = false
        /** Quizás le están hablando encima: conviene bajar la voz un momento para oír mejor. */
        fun onDoubt() {}
        /** Se calló creyendo que le hablaban, y no era. */
        fun onFalseBarge() {}
        fun onIgnored(text: String) {}
        /** Lo que se entendió hasta ahora del pedido, entero cada vez; vacío si solo empezó o dejó de hablar. [talking]: todavía está hablando. */
        fun onHeard(text: String, talking: Boolean) {}
    }

    @Volatile var mode = Mode.WAITING; private set
    /** Lo que ADA está diciendo, para no escucharse a sí misma. */
    @Volatile var speaking = ""
        set(v) { if (v.isEmpty() && field.isNotEmpty()) lastSaid = field; field = v }
    /** Si no es null, el próximo tramo de voz va acá (grabar la llamada o dictar) y a ningún otro lado. */
    @Volatile var capture: ((FloatArray) -> Unit)? = null

    /**
     * Hasta dónde llegó el micrófono, en muestras. En un teléfono lento el oído va atrasado, y lo que queda en la cola
     * todavía tiene la voz de ella: al pedirle que escuche, vale desde acá y no desde donde iba.
     */
    @Volatile var captured = 0L
    /** Lo que llega ya viene sin su propia voz, así que si se oye a alguien es la persona. */
    private var clean = false
    /** Lo último que dijo, por si el final se cuela cuando ya está escuchando. */
    @Volatile private var lastSaid = ""

    private val ring = FloatArray(RATE * 40)
    private var now = 0L
    private var since = 0L
    private var deadline = 0L
    /** El saludo que está sonando (o recién sonó) mientras ya se escucha el pedido, y cuándo terminó. */
    private var greeting = ""
    private var greetEnd = 0L
    private var pieces = ArrayList<String>()
    private var sound = ArrayList<FloatArray>()
    // Para oír una orden corta apenas se calla, sin esperar a que el detector cierre el tramo.
    private var talkFrom = -1L
    private var loud = -120f
    private var lastLoud = 0L
    private var peeks = 0
    private var peeked = false
    /** Lo que ya se transcribió en una pausa: dónde empezó, hasta dónde y qué decía. */
    private var early: Triple<Long, Long, String>? = null
    // Mientras ella habla se vuelve a oír cada tanto lo último, para notar si alguien le habla encima.
    private var probed = 0L
    private var probeEvery = PROBE
    /** Cuántas veces seguidas se calló por nada: con cada una hace falta oír más para callarse de nuevo. */
    private var wary = 0
    private var barged = false
    private var doubted = false
    /** Cuánto de este tramo es de alguien que no es ella, en muestras. */
    private var alien = 0
    /** Lo dicho antes de este punto ya se atendió. */
    private var handled = -1L
    // Lo que se muestra mientras la persona habla. Usa el mismo oído, no otro.
    private var talking = false
    private var shownAt = 0L
    private var showEvery = LIVE
    // Lo que suena ahora no es de nadie conocido: una canción, un video.
    private var strange = false
    private var checkedAt = 0L
    /** Desde dónde viene hablando la persona encima de lo que suena; -1 si no. */
    private var mineFrom = -1L
    /** El pedido que sigue es de quien acaba de llamarla por su nombre, sin nada sonando: sirve para aprender su voz. */
    private var named = false
    @Volatile var sampled = false; private set
    /** En este instante hay alguien hablando encima de lo que ella hace: antes de abrir la boca, se fija acá. */
    @Volatile var overlap = false; private set
    private val requests = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()

    /** Escuchar un pedido sin que haga falta llamarla. */
    fun listen(seconds: Double) { val asked = captured; request {
        val at = maxOf(asked, now)
        // Si ya le estaban hablando cuando terminó, no se pierde el principio.
        val from = if (clean && segmenter.speaking() && talkFrom >= 0) maxOf(talkFrom - (PREROLL * RATE).toLong(), handled, 0L) else at
        barged = false; mode = Mode.COMMAND; clear(); greeting = lastSaid; lastSaid = ""; greetEnd = at; since = from; deadline = at + (seconds * RATE).toLong()
    } }
    /** Escuchar el pedido desde ya, aunque el saludo todavía esté sonando. */
    fun greet(text: String) = request { barged = false; mode = Mode.COMMAND; clear(); greeting = text; greetEnd = Long.MAX_VALUE; since = now; deadline = now + 15L * RATE }
    /** Terminó el saludo: desde acá corre el tiempo para hablar. */
    fun greeted(seconds: Double) { val asked = captured; request { if (greeting.isNotEmpty()) { val at = maxOf(asked, now); greetEnd = at; peeks = 0; peeked = false; if (mode == Mode.COMMAND && pieces.isEmpty()) deadline = at + (seconds * RATE).toLong() } } }
    fun busy() { mode = Mode.BUSY; request { mode = Mode.BUSY; clear(); greeting = "" } }
    fun rest() { val asked = captured; request { barged = false; mode = Mode.WAITING; clear(); greeting = ""; lastSaid = ""; since = maxOf(asked, now); near?.done(); named = false } }

    private fun drain() { while (true) (requests.poll() ?: break)() }
    private fun request(f: () -> Unit) { requests += f }

    /** [person]: false si en este pedacito solo se oye a ella misma. [sure]: ya se le sacó el eco y lo que se oye es de fiar. */
    fun feed(chunk: FloatArray, person: Boolean = true, sure: Boolean = false) {
        drain(); clean = sure
        for (v in chunk) { ring[(now % ring.size).toInt()] = v; now++ }
        segmenter.accept(if (!person) FloatArray(chunk.size) else near?.gate(chunk) ?: chunk)
        if (person) alien += chunk.size
        peek(chunk); check(); live()
        overlap = clean && mode == Mode.BUSY && !strange && talkFrom >= 0 && now - lastLoud < 0.35 * RATE && now - talkFrom > 0.2 * RATE && alien >= 0.2 * RATE && loud > QUIET
        while (true) { val (s, n) = segmenter.next() ?: break; segment(s, n) }
        tick()
    }

    /** Con algo sonando tiene que ser una voz conocida. Sin eso, alcanza con que no sea ella: quien le habla encima sale mezclado con su voz y no se parece del todo a nadie. */
    private fun foreign(audio: FloatArray, risky: Boolean) = if (noisy()) stranger(audio, true) else mode != Mode.BUSY && stranger(audio, false) || risky && hers(audio)
    /** Si lo que suena sin parar es una canción, no se la espera como si fuera alguien hablando. */
    private fun check() {
        if (!segmenter.speaking() || talkFrom < 0) { strange = false; checkedAt = 0; mineFrom = -1; return }
        if (mode != Mode.COMMAND || capture != null || captured - now > 0.5 * RATE || now - maxOf(checkedAt, talkFrom) < (if (checkedAt == 0L) 1.2 else 1.5) * RATE) return
        checkedAt = now; val risky = noisy() || echoing(talkFrom); val from = maxOf(talkFrom, since, now - (2.5 * RATE).toLong(), now - ring.size)
        if (now - from < RATE) return
        val before = strange; strange = foreign(raw(from, now), risky)
        // Empezó a hablar la persona encima de lo que sonaba: lo de antes no cuenta.
        if (before && !strange) { since = maxOf(since, from); early = null }
        if (!strange) { if (risky && mineFrom < 0) mineFrom = from; return }
        // La persona terminó y la música sigue: el detector no va a cerrar nunca el tramo, así que se toma lo que dijo.
        val start = maxOf(mineFrom, since, now - ring.size); mineFrom = -1
        if (before || start < 0 || !noisy()) return
        val audio = cutOut(start, now); if (audio.size < 0.6 * RATE || foreign(audio.copyOf(minOf(audio.size, 3 * RATE)), true)) return
        val t = transcribe(audio).trim(); val said = Wake.detect(t)?.command ?: unecho(t, start, now)
        since = now; early = null
        if (said.any { it.isLetterOrDigit() }) { tell(said, false); pieces += said; sound += audio; deadline = now + (patience(pieces.joinToString(" "), extra()) * RATE).toLong() }
    }

    /** Mientras habla, cada tanto se transcribe lo que va, para que se vea. Nunca atrasa la respuesta: solo en medio de la voz, y menos seguido si el teléfono es lento. */
    private fun live() {
        val on = !strange && mode == Mode.COMMAND && capture == null && talkFrom >= 0 && segmenter.speaking() && now - talkFrom > 0.25 * RATE && (!echoing(talkFrom) || clean && alien >= 0.35 * RATE) && (!clean || alien >= 0.2 * RATE)
        if (on != talking) { talking = on; if (mode == Mode.COMMAND) out.onHeard("", on) }
        if (!on || !watched() || lastLoud != now || captured - now > 0.3 * RATE || now - maxOf(shownAt, talkFrom) < showEvery * RATE || now - talkFrom > 14.5 * RATE) return
        shownAt = now
        val from = maxOf(talkFrom - ((PREROLL + 0.2) * RATE).toLong(), since, 0L, now - ring.size)
        val audio = cutOut(from, now); if (audio.size < 0.6 * RATE || near?.accepts(audio, true) == false) return
        if (noisy() && stranger(audio, true)) { strange = true; return }
        val began = System.nanoTime(); val t = transcribe(audio).trim()
        showEvery = ((System.nanoTime() - began) / 1e9 * 4).coerceIn(LIVE, 3.0)
        tell(Wake.detect(t)?.command ?: unecho(t, from, now), true)
    }
    private fun tell(said: String, more: Boolean) { if (said.any { it.isLetterOrDigit() }) out.onHeard((pieces + said).joinToString(" ").trim(), more) }

    private fun peek(chunk: FloatArray) {
        if (!segmenter.speaking()) { talkFrom = -1; return }
        if (now < since) return
        if (talkFrom < 0) { doubted = false; alien = chunk.size; talkFrom = now - chunk.size; loud = -120f; peeks = 0; peeked = false; early = null }
        val l = Near.db(chunk, 0, chunk.size)
        // Había algo sonando bajo desde antes (la tele) y ahora habla alguien cerca: lo de antes no cuenta.
        if (near?.on() == true && mode != Mode.BUSY && l > loud + 8 && now - talkFrom > 0.6 * RATE) { talkFrom = now - chunk.size; since = maxOf(since, talkFrom - (0.5 * RATE).toLong()); loud = l; peeks = 0; early = null }
        loud = maxOf(loud, l)
        if (mode == Mode.BUSY && capture == null) probe()
        if (l > loud - (near?.drop() ?: 20f)) { lastLoud = now; peeked = false; return }
        if (peeked || now - lastLoud < PAUSE * RATE || capture != null || talkFrom < handled) return
        if (mode == Mode.BUSY || lastLoud - talkFrom < 0.35 * RATE || now - talkFrom > 7 * RATE || peeks >= if (mode == Mode.COMMAND) 3 else 2) return
        peeked = true; peeks++
        val from = maxOf(talkFrom - ((PREROLL + 0.2) * RATE).toLong(), since, 0L, now - ring.size)
        val audio = cutOut(from, now)
        if (near?.accepts(audio, mode == Mode.COMMAND) == false) return
        val waiting = mode == Mode.WAITING
        if (!waiting && (strange || foreign(audio, noisy() || echoing(from)))) return
        // El reconocedor necesita silencio alrededor para no comerse un llamado cortito.
        val short = waiting && audio.size < SHORT * RATE
        val t = transcribe(if (short) margin(audio, MARGINS[0]) else audio).trim()
        // «Che, ADA» y una pausita: contesta ahí mismo, sin esperar a que el detector cierre el tramo.
        if (waiting && (Wake.summons(t) || short && byVoice(audio, t) == "")) { near?.called(audio); awake(); talkFrom = now; peeks = 0; early = null; return }
        val said = (if (waiting) Wake.called(t) else Wake.detect(t))?.command?.let { if (waiting) tidy(audio, it) else it } ?: if (waiting) return else unecho(t, from, now)
        if (waiting) near?.called(audio) else early = Triple(from, lastLoud, t)
        val whole = (pieces + said).joinToString(" ").trim(); if (!waiting) tell(said, true)
        if (!said.any { it.isLetterOrDigit() } || !quick(whole)) return
        val sum = join(sound + audio); if (waiting) out.onHearing()
        handled = now; clear(); barged = false; early = null; mode = Mode.BUSY; deliver(whole, sum)
    }

    /** Le están hablando encima, y todavía no terminaron. */
    private fun probe() {
        val wait = if (clean) SOON else PROBE
        if (loud < QUIET || !open() || clean && alien < (if (doubted) 0.35 else 0.2) * RATE) return
        if (clean && !doubted && now - talkFrom > 0.2 * RATE) { doubted = true; out.onDoubt() }
        if (now - talkFrom < wait * RATE || now - probed < maxOf(wait, probeEvery) * RATE) return
        probed = now
        val from = maxOf(talkFrom - (PREROLL * RATE).toLong(), handled, now - (2.6 * RATE).toLong(), 0L)
        val audio = cutOut(from, now); if (audio.size < 0.6 * RATE || near?.accepts(audio, true) == false) return
        val began = System.nanoTime()
        // Si es su propia voz o una canción, ni hace falta entender qué dice.
        if (foreign(audio, true)) { alien = 0; return }
        val t = transcribe(audio).trim()
        // En un teléfono lento se prueba menos seguido, para no atrasar el oído ni la voz.
        probeEvery = ((System.nanoTime() - began) / 1e9 * 3).coerceIn(wait, 2.5)
        if ((Wake.isStop(t) || clean && Wake.hushes(t)) && !Wake.isEcho(t, speaking)) { handled = now; hushed(); out.onStop(); drain(); return }
        if (Wake.summons(t) && !Wake.isEcho(t, speaking)) { out.onStop(); drain(); near?.called(audio); awake(); return }
        if (over(t, false)) interrupted(from, t) else if (!clean && speaking.isNotEmpty() && Wake.fresh(t, speaking).count { it.length > 3 } >= 2) out.onDoubt()
    }
    /** ¿Lo que se oyó es alguien hablándole, y no su propia voz? [whole]: ya terminó de decirlo. */
    private fun over(t: String, whole: Boolean): Boolean {
        if (Wake.nods(t)) { if (whole) Gauge.count(Gauge.NODS); return false }
        val all = Wake.words(t); val need = 2 + wary
        if (clean) {
            // Tiene que haber algo que ella no estaba diciendo, y que no sea solo un «de» o un «que».
            val share = if (speaking.isEmpty()) 0.0 else Wake.echoShare(t, speaking)
            if (share > 0.55 || share > 0 && all.sumOf(Wake::weight) * (1 - share) < 1) { if (whole) Gauge.count(Gauge.OWN); return false }
            return all.size >= need && all.count { it.length > 2 } >= minOf(need, 3) - 1 || whole && wary == 0 && (Wake.breaks(t) || order(t))
        }
        val w = Wake.fresh(t, speaking); if (w.isEmpty()) return false
        if (w.size < all.size * 0.4) return false
        return w.count { it.length > 2 } >= need || w.size > need || wary == 0 && w.size == all.size && order(t)
    }
    /** Cuánto pasó desde que la persona dejó de hablar hasta que se dio por terminado el pedido, en milisegundos. */
    @Volatile var waited = 0L; private set
    private fun ms(samples: Long) = samples * 1000 / RATE
    private fun deliver(text: String, audio: FloatArray) { waited = ms(now - lastLoud).coerceAtLeast(0); Gauge.time(Gauge.WAIT, waited); Gauge.time(Gauge.LAG, ms(captured - now)); Gauge.count(Gauge.TURNS); sampled = named && !noisy(); named = false; out.onCommand(text, audio) }
    private fun hushed() { Gauge.time(Gauge.HUSH, ms(maxOf(captured, now) - (if (talkFrom >= 0) talkFrom else handled))) }

    /** Se calla y sigue escuchando desde [from]. Devuelve false si ahora no se la puede cortar. */
    private fun interrupted(from: Long, t: String): Boolean {
        val mine = speaking
        if (!out.onBarge()) return false
        Gauge.count(Gauge.BARGES); hushed()
        // «Esperá» es pedirle un momento: ahí se la aguanta más.
        drain(); command(if (clean && !Wake.breaks(t)) 3.0 else 8.0); since = from; greeting = mine; greetEnd = maxOf(captured, now); barged = true; early = null; peeks = 0; peeked = false
        out.onHearing(); if (clean) tell(t, true); return true
    }

    private fun raw(from: Long, to: Long) = FloatArray((to - from).toInt()) { ring[((from + it) % ring.size).toInt()] }
    private fun cutOut(from: Long, to: Long) = raw(from, to).let { if (capture != null || mode != Mode.COMMAND || echoing(from)) it else near?.clean(it) ?: it }

    private fun tick() {
        val talking = segmenter.speaking() && !strange
        if (mode == Mode.COMMAND && !talking && now > deadline) {
            val text = pieces.joinToString(" ").trim()
            val audio = join(sound)
            clear(); mode = Mode.BUSY
            if (barged) { barged = false; if (text.isEmpty()) { wary = minOf(wary + 1, 3); Gauge.count(Gauge.FALSE); out.onFalseBarge() } else wary = maxOf(0, wary - 1) }
            if (text.isEmpty()) { mode = Mode.WAITING; out.onSilence() } else deliver(text, audio)
        }
    }

    /** El llamado es un botón de encendido: lo que se diga desde acá es el pedido. */
    private fun awake() { mode = Mode.BUSY; clear(); since = now; named = true; out.onCalled() }

    /** ¿En este audio puede estar el saludo de la propia ADA? */
    private fun echoing(from: Long) = greeting.isNotEmpty() && (greetEnd == Long.MAX_VALUE || from < greetEnd + RATE * 3 / 10)
    /** Saca el saludo si se coló por el micrófono. */
    private fun unecho(t: String, from: Long, to: Long): String {
        if (!echoing(from)) return t
        if (clean) return if (Wake.echoShare(t, greeting) > 0.6 || Wake.words(t).let { it.size == 1 && it[0].length == 1 }) "" else t
        val rest = Wake.afterEcho(t, greeting)
        // Un pedacito suelto mientras sonaba el saludo casi seguro es el saludo mal oído.
        return if ((to <= greetEnd || greetEnd - from > to - greetEnd) && !barged && Wake.words(rest).size <= 2 && !order(rest)) "" else rest
    }

    /** Cuenta desde que se calló, y no desde que el detector lo notó: ese rato ya lo esperó. */
    private fun until(text: String) = maxOf(now + (0.1 * RATE).toLong(), minOf(now, lastLoud + (SEEN * RATE).toLong()) + (patience(text, extra()) * RATE).toLong())

    private fun command(seconds: Double) { mode = Mode.COMMAND; clear(); deadline = now + (seconds * RATE).toLong() }

    private fun clear() { pieces.clear(); sound.clear() }

    private fun join(a: List<FloatArray>): FloatArray {
        val r = FloatArray(a.sumOf { it.size }); var i = 0
        for (x in a) { x.copyInto(r, i); i += x.size }
        return r
    }

    private fun segment(start: Long, length: Int) {
        if (start < handled || clean && mode == Mode.BUSY && alien < 0.2 * RATE) return
        val end = start + length
        var from = start - (PREROLL * RATE).toLong()
        if (mode != Mode.BUSY) from = maxOf(from, since)
        from = maxOf(from, 0L, now - ring.size)
        if (end - from < MIN_SPEECH * RATE) return
        val audio = cutOut(from, end)
        capture?.let { capture = null; it(audio); return }
        if (near?.accepts(audio, mode == Mode.COMMAND) == false) { out.onIgnored("(lejos)"); return }
        if (mode != Mode.WAITING && (strange || foreign(audio, mode == Mode.BUSY || noisy() || echoing(from)))) { Gauge.count(Gauge.OTHERS); early = null; out.onIgnored("(otra voz)"); return }
        when (mode) {
            Mode.WAITING -> call(audio, transcribe(audio))
            Mode.COMMAND -> {
                // Si después de la última pausa no dijo nada más, ya está transcripto.
                val t = early?.takeIf { it.second >= lastLoud && it.first <= maxOf(start, since) }?.third ?: transcribe(audio).trim(); early = null
                val said = Wake.detect(t)?.command ?: unecho(t, from, end)
                mineFrom = -1
                if (said.any { it.isLetterOrDigit() }) { tell(said, false); pieces += said; sound += audio; deadline = if (quick(pieces.joinToString(" "))) now - 1 else until(pieces.joinToString(" ")) }
            }
            Mode.BUSY -> {
                val t = transcribe(audio)
                when {
                    Wake.isStop(t) || clean && Wake.hushes(t) || Wake.leaving(t) == "" && !Wake.isEcho(t, speaking) -> out.onStop()
                    Wake.detect(t) == null && open() && over(t, true) && interrupted(from, t) -> {
                        val said = unecho(t, from, end)
                        if (said.any { it.isLetterOrDigit() }) { pieces += said; sound += audio; deadline = now + if (quick(said)) -1L else ((if (Wake.breaks(said)) 5.0 else patience(said, extra())) * RATE).toLong() }
                    }
                    Wake.detect(t) != null || !Wake.isEcho(t, speaking) && !Wake.nods(t) -> call(audio, t)
                    else -> out.onIgnored(t)
                }
            }
        }
    }

    private fun call(audio: FloatArray, text: String) {
        val command = Wake.called(text)?.command?.let { tidy(audio, it) } ?: byVoice(audio, text)?.takeUnless { !Wake.almost(text) && noisy() && stranger(audio, true) } ?: again(audio) ?: alone(audio)
        if (command == null) { if (mode == Mode.WAITING) near?.done(); out.onIgnored(text); return }
        // Al frenarla se pide volver a esperar; eso va antes de anotar esta llamada, no después.
        if (mode == Mode.BUSY) { out.onStop(); drain() }
        near?.called(audio)
        if (Wake.words(command).size > 2 || command.any { it.isLetterOrDigit() } && order(command)) {
            command(if (quick(command)) 0.0 else patience(command, extra())); pieces += command; sound += audio; named = true; out.onHearing(); out.onHeard(command, false)
        } else awake()
    }

    /** Lo que dijo la voz de cerca, callando lo que se oye mucho más bajo. Recortar empeora el oído con ruido parejo: por eso nunca es la primera opción. */
    private fun alone(audio: FloatArray): String? { val c = near?.clean(audio) ?: return null; return if (c === audio) null else Wake.called(transcribe(c))?.command }
    /** Ya se sabe que la llamaron: si la tele agregó palabras al pedido, se sacan. */
    private fun tidy(audio: FloatArray, command: String): String = if (command.none { it.isLetterOrDigit() }) command else alone(audio)?.takeIf { it.any { c -> c.isLetterOrDigit() } && it.length < command.length } ?: command

    /**
     * Una frase corta que no se entendió se vuelve a oír con silencio alrededor:
     * al reconocedor le alcanza ese margen para no comerse el principio.
     */
    private fun again(audio: FloatArray): String? {
        if (audio.size > SHORT * RATE) return null
        for (m in MARGINS) Wake.called(transcribe(margin(audio, m)))?.let { return it.command }
        return null
    }

    /** null si no la llamaron; si la llamaron, lo que se dijo después. */
    private fun byVoice(audio: FloatArray, text: String): String? {
        val m = print().match(audio) ?: return null
        val limit = print().limit + if (Wake.almost(text) || Wake.resembles(text)) VoicePrint.WITH_TEXT else 0.0
        val alone = m.speechEnd - m.end < RATE * 0.4
        if (m.distance > limit && !(alone && m.votes >= 2 && m.distance <= VoicePrint.AGREED && Wake.words(text).size <= 6 && !stranger(audio, true))) return null
        // Si la frase sigue bastante después de la llamada, lo que queda es el pedido.
        if (m.speechEnd - m.end < RATE * 0.5) return ""
        return transcribe(audio.copyOfRange(m.end, audio.size))
    }

    companion object {
        const val RATE = 16000
        /** El margen de siempre antes de contestar. */
        const val CALM = 0.6
        /** Cada cuánto se refresca lo que se va entendiendo. */
        private const val LIVE = 0.7
        private const val PREROLL = 0.3
        private const val PROBE = 0.7
        /** Sin eco de por medio, se puede decidir antes. */
        private const val SOON = 0.45
        /** Por debajo de esto no hay nadie hablando. */
        private const val QUIET = -52f
        /** Cuánto silencio alcanza para probar si ya es una orden completa. */
        private const val PAUSE = 0.2
        private const val SEEN = 0.15
        private const val MIN_SPEECH = 0.25
        private const val SHORT = 2.5
        private val MARGINS = listOf(0.2 to 0.8, 0.5 to 0.5)
        internal fun margin(audio: FloatArray, m: Pair<Double, Double> = MARGINS[0]) = FloatArray(audio.size + ((m.first + m.second) * RATE).toInt()).also { audio.copyInto(it, (m.first * RATE).toInt()) }
        /** Palabras con las que nadie termina un pedido. */
        private val OPEN = ("a al ante bajo con contra de del desde donde durante e el ella en entre hacia hasta la las lo los me mi mis ni o para pero por porque que qué quien se si sin sobre su sus te tu tus u un una unas unos y cuando como cómo " +
            "esta este esa ese eh em este mmm recordame agregá anotá poné buscá decile mandale agendá llamá abrí escribí contame decime " +
            "aunque mientras entonces además excepto según quiero quisiera necesito debería muy tan cada algún alguna tipo osea eeh ehh digamos ponele encima ehm mm hmm aparte tampoco incluso salvo hacé fijate mostrame ayudame explicame preguntale avisale decirle pedile sería serían estoy está están soy son es era fui fue").split(" ").toSet()

        /** «Y después», «pero igual», «o sea»: viene algo más. */
        private val TAIL = Regex("(?:\\b(?:y|pero|bueno|ah) (?:despues|entonces|igual|aparte|encima|ahi|bueno|nada)|\\bo sea|\\bpor ejemplo|\\basi que|\\bes que|\\ben realidad|\\bla verdad|\\bno se|\\bcomo que)$")
        /** «Si mañana llueve», «cuando llegue a casa»: falta la otra mitad. */
        private val HALF = Regex("^(?:(?:che|ada|bueno|y|pero|ah|eh) )*(?:si|cuando|aunque|mientras|apenas|como|despues de|antes de|ya que|en cuanto)\\b")
        /** ¿Lo que dijo suena a que todavía le falta? */
        internal fun hangs(text: String): Boolean { val w = Wake.words(text); val t = w.joinToString(" "); if (text.trim().endsWith("?")) return false; return TAIL.containsMatchIn(t) || w.size in 2..8 && HALF.containsMatchIn(t) && ',' !in text }

        /** Cuánto más esperar (en segundos) antes de dar el pedido por terminado. */
        internal fun patience(text: String, extra: Double = CALM): Double {
            val t = text.trim(); val words = t.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            return when {
                words.isEmpty() || words.last() in OPEN && !t.endsWith("?") || t.endsWith(",") || t.endsWith("…") || t.endsWith("...") -> 1.1 + extra
                hangs(t) -> 0.8 + extra
                t.endsWith("?") -> 0.15 + extra * 0.75
                Fast.parse(t) != null -> 0.12 + extra * 0.4
                words.size <= 2 -> 0.45 + extra
                // Quien viene contando algo largo suele parar a pensar.
                words.size > 25 -> 0.5 + extra
                // Si sigue hablando después, lo nuevo se suma al pedido: no hace falta esperar de más.
                else -> 0.2 + extra * 0.85
            }
        }
    }
}
