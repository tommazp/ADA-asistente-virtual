package app.ada.movil

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.*
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.*
import android.net.Uri
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.*
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.*
import app.ada.movil.core.*
import app.ada.movil.core.Dock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

/** El rato de concentración. Sigue aunque se cierre la app; al terminar avisa la alarma o la isla, lo que llegue primero. */
object Focus {
    var id = ""; private set
    var name = ""; private set
    /** Cuándo termina, o 0. */ var end = 0L; private set
    /** Lo que falta mientras está en pausa, o 0. */ var kept = 0L; private set
    var mins = 25
    val on get() = end > 0 || kept > 0
    val paused get() = kept > 0
    /** Corriendo de verdad: mientras tanto ADA no saca charla. */
    val going get() = end > System.currentTimeMillis()
    fun left(now: Long = System.currentTimeMillis()) = if (paused) kept else if (end > 0) max(0, end - now) else mins * 60_000L
    fun share(now: Long = System.currentTimeMillis()) = (1 - left(now) / (mins * 60_000f)).coerceIn(0f, 1f)
    fun over(now: Long = System.currentTimeMillis()) = end in 1..now
    /** Elige de qué es, si no hay otro corriendo. */
    fun pick(id: String, name: String, mins: Int) { if (on && (over() || this.id != id)) return; if (!on && (this.id != id || this.name.isEmpty())) this.mins = mins; if (!on) { this.id = id; this.name = name } }
    private fun alarm(c: Context, on: Boolean) { val a = c.getSystemService(AlarmManager::class.java); val p = Bell.pending(c, id, name); if (on) runCatching { a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, p) } else a.cancel(p) }
    fun start(c: Context) { end = System.currentTimeMillis() + mins * 60_000L; kept = 0; alarm(c, true); Island.refresh() }
    fun pause(c: Context) { if (end <= 0) return; kept = max(1000, end - System.currentTimeMillis()); end = 0; alarm(c, false); Island.refresh() }
    fun resume(c: Context) { if (!paused) return; end = System.currentTimeMillis() + kept; kept = 0; alarm(c, true); Island.refresh() }
    fun stop(c: Context) { if (on) alarm(c, false); clear() }
    /** Sonó la alarma. */
    fun clear() { end = 0; kept = 0; Island.refresh() }
}

/**
 * La pestaña: un negro pegado a un borde, a una esquina o suelto como una isla, que muestra la charla, los avisos, el foco y la música,
 * y que al tocarla se abre con acciones, atajos y un minimenú. Hasta la 3.2 salía de la cámara, y ahí
 * se chocaba con las pastillas que Android dibuja siempre por encima.
 *
 * Como la burbuja, no decide nada: dibuja [State] y pasa los toques por [Bubble.Acts].
 */
class Island(service: Context, private val store: Store, private val acts: Bubble.Acts, private val bubble: Bubble) {
    internal enum class Kind { NONE, ASK, NEWS, TALK, FOCUS, POWER, MUSIC, IDLE }
    internal class News(val key: String, val icon: android.graphics.drawable.Icon?, val color: Int, val title: String, val text: String, val acts: List<Pair<String, PendingIntent>>, val open: PendingIntent?, val clear: () -> Unit)

    private val app = service
    private val c = ContextThemeWrapper(service, android.R.style.Theme_Material_NoActionBar)
    private val wm = service.getSystemService(WindowManager::class.java)
    private val sound = service.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    internal var frame: Frame? = null; private set
    internal lateinit var params: WindowManager.LayoutParams; private set
    internal var kind = Kind.NONE; private set
    /** Abierta, o solo la pestaña. */
    internal var open = false; private set
    private var news: News? = null
    private var talked = false
    /** Terminó la charla y queda un rato la respuesta. */
    private var holding = false
    private var charge = -1
    /** Con la charla abierta, si también se ven los atajos. */ private var more = false
    /** Escondida: cerrada queda solo una barrita gris para volver a abrirla. */ private val slim get() = store.islandThin && !open && (kind == Kind.IDLE || kind == Kind.MUSIC)
    private var playing = false; /** Es un video. */ private var film = false
    /** Hasta cuándo sigue mostrando la música después de un silencio: entre dos temas no se va, y si se pausó desde acá, queda para seguir. */ private var hush = 0L
    private fun pausedHere() { hush = SystemClock.elapsedRealtime() + 300_000 }
    private var veiled = false
    private var made: Any? = null
    private var fill: (State) -> Unit = {}
    private var content: View? = null

    // ---- Cuándo está ----

    private fun busy(s: State) = s.aloud && (s.phase == Phase.LISTENING || s.phase == Phase.THINKING || s.phase == Phase.SPEAKING)
    /** Se puede dibujar ahora: con permiso, desbloqueado y prendido. Parado o acostado. */
    private fun allowed() = store.island && Settings.canDrawOverlays(c)
    internal fun able() = allowed() && !c.getSystemService(KeyguardManager::class.java).isKeyguardLocked && c.getSystemService(PowerManager::class.java).isInteractive
    /** La charla va acá y no en la burbuja. */
    fun talks() = store.islandTalk && able()

    private fun wanted(s: State): Kind {
        if (!allowed() || s.phase == Phase.OFF) return Kind.NONE
        val here = MainActivity.visible
        // Con la pantalla apagada o bloqueada la ventana queda puesta, tapada por el bloqueo: al volver ya está ahí.
        if (!able()) return if (store.islandStays && !here) Kind.IDLE else Kind.NONE
        return when {
            s.asking != null && store.islandTalk && s.aloud && !here && bubble.frame == null -> Kind.ASK
            news != null -> Kind.NEWS
            // Hablando se hunde en el borde: lo que se dice va en el globo, y los botones, abajo.
            store.islandTalk && busy(s) && !here -> Kind.NONE
            store.islandTalk && !MainActivity.inChat && (busy(s) || holding && !here) -> Kind.TALK
            Focus.on && !here -> Kind.FOCUS
            charge >= 0 && !open -> Kind.POWER
            (playing || kind == Kind.MUSIC && (open || SystemClock.elapsedRealtime() < hush)) && store.islandMusic && !here -> Kind.MUSIC
            (store.islandStays || kind == Kind.IDLE && open) && !here -> Kind.IDLE
            else -> Kind.NONE
        }
    }

    private val leave = Runnable { holding = false; show(State.now) }
    private val shrink = Runnable { if (open) { open = false; show(State.now) } }
    private val away = Runnable { news = null; show(State.now) }

    /** Llega con cada cambio. Siempre en el hilo de la pantalla. */
    fun show(s: State) {
        val on = busy(s)
        if (on && !talked) { holding = false; main.removeCallbacks(leave) }
        if (!on && talked) { holding = rich(s); main.removeCallbacks(leave); if (holding) main.postDelayed(leave, 60_000) }
        talked = on
        val k = wanted(s)
        if (k == Kind.NONE) { kind = k; open = false; if (frame != null) hide(); return }
        if (k != kind) { more = false; main.removeCallbacks(shrink); open = when (k) { Kind.ASK, Kind.NEWS -> true; Kind.TALK -> !store.islandSmall; Kind.MUSIC, Kind.IDLE, Kind.FOCUS -> open && (kind == Kind.MUSIC || kind == Kind.IDLE || kind == Kind.FOCUS); else -> false } }
        if (k == Kind.TALK && (MainActivity.visible && kind != k || bubble.frame != null)) open = false
        kind = k
        if (frame == null) try { add() } catch (e: Exception) { android.util.Log.w("ADA", "isla", e); frame = null; return }
        if (k != Kind.TALK && !open) more = false
        val key = listOf(k, open, more, slim, Tint.now.id, dock, when (k) { Kind.NEWS -> news; Kind.ASK -> s.asking; Kind.FOCUS -> Focus.paused; Kind.IDLE -> playing; Kind.POWER -> charge; else -> null }, MainActivity.visible)
        dye(); if (key != made) { made = key; build() }
        fill(s); fit(); tick()
    }
    private fun rich(s: State) = s.reply?.let { it.images.isNotEmpty() || it.links.isNotEmpty() || it.error } == true
    fun close() { watched?.unregisterCallback(changes); watched = null; main.removeCallbacksAndMessages(null); drop(); if (one === this) one = null; runCatching { app.unregisterReceiver(ears) }; app.unregisterComponentCallbacks(turns); screens.unregisterDisplayListener(flips); sound.unregisterAudioPlaybackCallback(tunes); sound.unregisterAudioDeviceCallback(plugs); runCatching { app.unregisterReceiver(charges) } }
    /** Se corre un instante para que ADA pueda tocar la app de atrás. */
    fun aside() { if (frame == null) return; main.post { frame?.visibility = View.INVISIBLE; sink(true) }; main.postDelayed({ if (!veiled) { frame?.visibility = View.VISIBLE; float() } }, 700) }
    fun veil(on: Boolean) { main.post { veiled = on; for (v in listOf(frame, raft)) v?.visibility = if (on) View.INVISIBLE else View.VISIBLE } }

    /** La cierra la persona: con la charla en curso queda la pastilla; un aviso se va, y sigue en las notificaciones. */
    internal fun fold() {
        when (kind) {
            Kind.NEWS -> { main.removeCallbacks(away); news = null }
            Kind.TALK -> if (talked) { store.islandSmall = true; open = false } else { main.removeCallbacks(leave); holding = false }
            Kind.ASK -> return
            else -> open = false
        }
        show(State.now)
    }
    internal fun unfold() { if (kind == Kind.NONE) return; if (kind == Kind.TALK) store.islandSmall = false; open = true; if (kind == Kind.MUSIC || kind == Kind.IDLE) look(); show(State.now); if (kind != Kind.TALK && kind != Kind.ASK) { main.removeCallbacks(shrink); main.postDelayed(shrink, STAY) } }
    /** Usándola no se guarda sola. La de música, una vez tocada, queda hasta que se toque afuera. */
    private fun linger() { if (open && kind == Kind.MUSIC) main.removeCallbacks(shrink) else if (open && kind != Kind.TALK && kind != Kind.ASK && kind != Kind.NEWS) { main.removeCallbacks(shrink); main.postDelayed(shrink, STAY) } }

    private fun tell(n: News, loud: Uri?) = main.post { main.removeCallbacks(away); news = n; show(State.now); main.postDelayed(away, if (n.acts.isEmpty()) 7000 else 11_000)
        frame?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); if (loud != null) runCatching { RingtoneManager.getRingtone(app, loud)?.apply { audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(); play() } } }

    // ---- Lo que pasa en el teléfono ----

    private val ears = object : BroadcastReceiver() {
        override fun onReceive(x: Context?, i: Intent?) { when (i?.action) {
            Intent.ACTION_SCREEN_OFF -> { news = null; open = false; made = null; if (store.islandStays) show(State.now) else drop() }
            // Se vuelve a poner de cero: si Android la había sacado o tapado, así aparece seguro.
            Intent.ACTION_USER_PRESENT -> { if (!open) drop(); wakes() }
            Intent.ACTION_POWER_CONNECTED -> if (store.islandPower) { charge = app.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100); main.postDelayed({ charge = -1; show(State.now) }, 4500); show(State.now) }
            else -> wakes()
        } }
    }
    /** Android a veces sigue diciendo «bloqueado» un momento después de desbloquear: vuelve a mirar. */
    private fun wakes() { for (t in listOf(0L, 400L, 1500L, 4000L)) main.postDelayed({ check() }, t) }
    private fun check() { val f = frame; if (f != null && !f.isAttachedToWindow) drop(); val k = wanted(State.now); if (k != kind || k != Kind.NONE && frame == null) show(State.now) }
    /** Cada tanto se fija que esté donde tiene que estar, por si Android no avisó algún cambio. */
    private val pulse = object : Runnable { override fun run() { if (c.getSystemService(PowerManager::class.java).isInteractive) runCatching { check() }; main.removeCallbacks(this); main.postDelayed(this, 4000) } }
    private fun turned() { drop(); show(State.now) }
    private val turns = object : ComponentCallbacks { override fun onConfigurationChanged(n: Configuration) { main.post { turned() } }; @Deprecated("") override fun onLowMemory() {} }
    /** Darlo vuelta de un costado al otro no avisa como cambio de configuración, pero cambia de lado la cámara. */
    private val screens = app.getSystemService(android.hardware.display.DisplayManager::class.java); private var side = -1
    private val flips = object : android.hardware.display.DisplayManager.DisplayListener { override fun onDisplayAdded(id: Int) {}; override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { val r = screens.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.rotation ?: return; if (r != side) { side = r; if (frame != null) turned() } } }
    /** Música o videos: los juegos y los avisos se anuncian de otra forma. */
    private val tunes = object : AudioManager.AudioPlaybackCallback() { override fun onPlaybackConfigChanged(l: MutableList<AudioPlaybackConfiguration>) { val p = l.any { it.audioAttributes.run { usage == AudioAttributes.USAGE_MEDIA && (contentType == AudioAttributes.CONTENT_TYPE_MUSIC || contentType == AudioAttributes.CONTENT_TYPE_MOVIE) } } || l.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA } && Tunes.player(app)?.playbackState?.state == PlaybackState.STATE_PLAYING; film = p && l.none { it.audioAttributes.contentType == AudioAttributes.CONTENT_TYPE_MUSIC }; if (playing && !p) hush = max(hush, SystemClock.elapsedRealtime() + 4000); if (p != playing || p) { playing = p; look(); show(State.now) } } }
    /** Se conectaron o se sacaron los auriculares, o cambió su batería. */
    private val plugs = object : AudioDeviceCallback() { override fun onAudioDevicesAdded(l: Array<out AudioDeviceInfo>) = buds(); override fun onAudioDevicesRemoved(l: Array<out AudioDeviceInfo>) = buds() }
    private val charges = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = buds() }
    private fun buds() { if (kind == Kind.MUSIC || playing) { look(); show(State.now) } }
    init {
        one = this; IntentFilter("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED").let { if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(charges, it, Context.RECEIVER_EXPORTED) else @Suppress("UnspecifiedRegisterReceiverFlag") app.registerReceiver(charges, it) }
        val f = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_POWER_CONNECTED) }
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(ears, f, Context.RECEIVER_NOT_EXPORTED) else @Suppress("UnspecifiedRegisterReceiverFlag") app.registerReceiver(ears, f)
        app.registerComponentCallbacks(turns); screens.registerDisplayListener(flips, main); sound.registerAudioPlaybackCallback(tunes, main); sound.registerAudioDeviceCallback(plugs, main); main.postDelayed(pulse, 4000)
    }

    internal class Track(val title: String, val by: String, val art: Bitmap?, val playing: Boolean, val control: MediaController?, /** Los colores de la tapa. */ val tint: Tint? = null, /** De qué app sale. */ val from: String? = null, val buds: Auris? = null)
    internal var track: Track? = null; private set
    /** Desde cuándo falta la tapa. */ private var lost = 0L
    /** El reproductor que está mirando: avisa cuando cambia el tema o llega la tapa. */ private var watched: MediaController? = null
    private val changes = object : MediaController.Callback() { override fun onMetadataChanged(d: MediaMetadata?) = buds(); override fun onPlaybackStateChanged(s: PlaybackState?) = buds(); override fun onSessionDestroyed() { watched = null; buds() } }
    /** Qué suena. El nombre y la tapa solo se pueden saber con el acceso a notificaciones. */
    private fun look() {
        val m = Tunes.player(app); if (m?.sessionToken != watched?.sessionToken) { watched?.unregisterCallback(changes); watched = m; m?.registerCallback(changes, main) }
        val d = m?.metadata; val known = if (d == null) Songs.last?.takeIf { it.fresh() } else null
        val sees = m?.playbackState?.let { it.state == PlaybackState.STATE_PLAYING || it.state == PlaybackState.STATE_BUFFERING } ?: playing; var art = d?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: d?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: d?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) ?: known?.art; val old = track
        // La app manda la misma tapa muchas veces, y al cambiar de tema primero llega el nombre: se queda la anterior hasta que llegue la otra.
        old?.art?.let { o -> val n = art; if (n != null) { lost = 0; if (n !== o && n.width == o.width && n.height == o.height && runCatching { n.sameAs(o) }.getOrDefault(false)) art = o } else { val now = SystemClock.elapsedRealtime(); if (lost == 0L) { lost = now; main.postDelayed({ if (lost != 0L) buds() }, 1900) }; if (now - lost < 1800) art = o else lost = 0 } }
        track = Track(d?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: d?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: known?.song?.title ?: if (film) "Video" else "Música", d?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: d?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: known?.song?.artist ?: if (sees) "Sonando ahora" else "En pausa", art, sees, m, if (art == null) null else if (old?.art === art) old.tint else Songs.colors(art),
            // Mientras no se corte, sigue siendo la misma app.
            m?.packageName ?: if (!playing) old?.from else Songs.from?.takeIf { SystemClock.elapsedRealtime() - it.second < 60_000 }?.first ?: old?.takeIf { it.playing }?.from, Auris.now(app))
    }
    private fun key(k: Int) { if (k == KeyEvent.KEYCODE_MEDIA_NEXT || k == KeyEvent.KEYCODE_MEDIA_PREVIOUS) Songs.last = null; for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) sound.dispatchMediaKeyEvent(KeyEvent(a, k)); linger(); main.postDelayed({ look(); show(State.now) }, 500) }

    // ---- La ventana ----

    /** La pantalla: la barra de estado, el alto que no tapan los botones de Android, lo que ocupan a los costados y dónde cae la cámara de cada lado. */
    internal class Room(val bar: Int, val wide: Int, val tall: Int, val left: Int = 0, val eye: Rect = Rect(), val right: Int = 0, val eye2: Rect = Rect(), low: Int = 0, /** La cámara, si está arriba o abajo. */ val eye3: Rect = Rect(), val eye4: Rect = Rect(), /** El radio de cada esquina del vidrio, desde arriba a la izquierda. */ val round: FloatArray? = null) { /** Hasta abajo de todo. */ val whole = max(low, tall); /** Acostada. */ val flat get() = wide > whole }
    internal lateinit var room: Room; private set
    private fun measure(): Room {
        if (Build.VERSION.SDK_INT >= 30) { val m = wm.currentWindowMetrics; val i = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); val nav = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()); val cut = m.windowInsets.displayCutout
            return Room(m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top.coerceAtLeast(i.top).takeIf { it > 0 } ?: dp(28), m.bounds.width(), m.bounds.height() - i.bottom, nav.left, cut?.boundingRectLeft ?: Rect(), nav.right, cut?.boundingRectRight ?: Rect(), m.bounds.height(), cut?.boundingRectTop ?: Rect(), cut?.boundingRectBottom ?: Rect(), if (Build.VERSION.SDK_INT < 31) null else runCatching { FloatArray(4) { m.windowInsets.getRoundedCorner(it)?.radius?.toFloat() ?: 0f } }.getOrNull()?.takeIf { q -> q.any { it > 0 } }) }
        val p = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(p); val bar = app.resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it > 0) app.resources.getDimensionPixelSize(it) else dp(28) }
        return Room(bar, p.x, p.y - dp(48), low = p.y)
    }
    private val edge = dp(12)

    // ---- El camino de la barrita ----

    private var rails: Rail? = null; private var railed: Room? = null
    /** Pegado al borde del vidrio: dobla en las esquinas, rodea la cámara y pasa por arriba de la rayita de Android. */
    private val rail: Rail get() { rails?.let { if (railed === room) return it }; val m = room; val g = dp(3) + dp(THIN) / 2f; val l = m.left + g; val e = m.wide - m.right - g; val b = m.whole - g; val o = dp(3) + dp(THIN) / 2f; val h = ArrayList<Rail.Hole>()
        m.eye3.let { if (!it.isEmpty) h += Rail.Hole(Dock.TOP, it.left - o, it.right + o, it.bottom + o - g) }; m.eye4.let { if (!it.isEmpty) h += Rail.Hole(Dock.BOTTOM, it.left - o, it.right + o, b - it.top + o) }
        m.eye.let { if (!it.isEmpty) h += Rail.Hole(Dock.LEFT, it.top - o, it.bottom + o, it.right + o - l) }; m.eye2.let { if (!it.isEmpty) h += Rail.Hole(Dock.RIGHT, it.top - o, it.bottom + o, e - it.left + o) }
        // Con gestos, abajo al medio está la rayita de Android; con botones no hace falta: pasa por debajo.
        val low = m.whole - m.tall; if (low in 1..dp(34) && m.eye4.isEmpty) h += Rail.Hole(Dock.BOTTOM, m.wide / 2f - dp(74), m.wide / 2f + dp(74), low.toFloat())
        val q = m.round ?: FloatArray(4) { dp(28).toFloat() }; return Rail(l, g, e, b, FloatArray(4) { (q[it] - g).coerceAtLeast(dp(12).toFloat()) }, h, dp(10).toFloat()).also { rails = it; railed = m } }
    /** Dónde va la barrita en ese camino. */
    private fun rest(): Float { val x = if (store.railX >= 0) store.railX * room.wide else if (on(Dock.LEFT)) 0f else if (on(Dock.RIGHT)) room.wide.toFloat() else store.islandX * room.wide
        val y = if (store.railX >= 0) store.railY * room.whole else if (on(Dock.TOP)) 0f else if (on(Dock.BOTTOM)) room.whole.toFloat() else store.islandAt * room.tall
        // Lo guardado vale mientras siga del mismo lado que la pestaña.
        val s = rail.near(x, y); if (store.railX < 0 || rail.dock(s) == dock) return s; return rail.near(if (on(Dock.LEFT)) 0f else if (on(Dock.RIGHT)) room.wide.toFloat() else store.islandX * room.wide, if (on(Dock.TOP)) 0f else if (on(Dock.BOTTOM)) room.whole.toFloat() else store.islandAt * room.tall) }
    private val spots = FloatArray(2 * 49)
    /** El rectángulo que ocupa. */
    private fun around(at: Float, size: Float, bend: Float, x: Float, y: Float): RectF { rail.line(spots, at, size, bend, x, y); val o = RectF(spots[0], spots[1], spots[0], spots[1]); for (i in 1 until spots.size / 2) o.union(spots[2 * i], spots[2 * i + 1]); val h = dp(THIN) / 2f; o.inset(-h, -h); return o }
    /** De qué lados está pegada ahora. Mientras se arrastra, de los que tiene cerca. */
    internal var dock = store.islandDock; private set
    private fun on(side: Int) = Dock.has(dock, side)
    /** Cuánto se corre lo de adentro para no quedar tapado por la barra de estado, la cámara o los botones de Android. */
    private fun pads(): Rect { val o = Rect(); if (lifted) return o; val y = start(); fun by(e: Rect) = !e.isEmpty && (open || y < e.bottom + edge && y + dp(TAB) > e.top - edge)
        if (on(Dock.LEFT) && by(room.eye)) o.left = (room.eye.right - room.left).coerceAtLeast(0); if (on(Dock.RIGHT) && by(room.eye2)) o.right = (room.wide - room.right - room.eye2.left).coerceAtLeast(0)
        if (on(Dock.TOP)) o.top = room.bar; if (on(Dock.BOTTOM)) o.bottom = room.whole - room.tall; return o }
    /** La altura elegida. Abierta crece hacia abajo desde ahí; solo sube si no entra. */
    private fun start() = (room.tall * store.islandAt).roundToInt() - dp(TAB / 2)
    /** Dónde va, con este tamaño, según de qué lado está pegada. */
    private fun spot(w: Int, h: Int): RectF {
        val m = dp(12) + edge; val x = if (on(Dock.LEFT)) room.left else if (on(Dock.RIGHT)) room.wide - room.right - w else (room.wide * store.islandX - w / 2f).roundToInt().coerceAtMost(room.wide - room.right - m - w).coerceAtLeast(room.left + m)
        // La barrita sigue el borde del vidrio; suelta, es una raya acostada.
        if (slim && dock != Dock.FREE) return around(rest(), (dp(TAB) - dp(THIN)).toFloat(), 1f, 0f, 0f)
        val y = if (on(Dock.TOP)) 0 else if (on(Dock.BOTTOM)) room.whole - h else start().coerceAtMost(room.tall - h - m).coerceAtLeast(room.bar + dp(6) + edge)
        return RectF(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat())
    }
    private fun menus() = open && kind != Kind.ASK && kind != Kind.NEWS && (kind != Kind.TALK || more)
    /** Los colores de ahora: los de la tapa si suena algo, o los de la app. */
    private var hue: Tint? = null
    private val shade get() = hue ?: Tint.now
    /** Los íconos que toman el color de la tapa. */ private val dyed = ArrayList<ImageView>()
    private fun dye() { val t = if (kind == Kind.MUSIC || kind == Kind.IDLE && playing) track else null; frame?.cover(t?.art); if (hue === t?.tint) return; hue = t?.tint; dyed.forEach { it.imageTintList = ColorStateList.valueOf(gold) }; frame?.invalidate() }

    /**
     * El negro. Pegado a un borde se funde con él. Al arrastrarlo, los bordes lo atraen como un imán, y las esquinas se acomodan al lado que toca.
     * Lo de adentro se recorta con la misma forma.
     */
    @SuppressLint("ClickableViewAccessibility")
    internal inner class Frame : FrameLayout(c) {
        /** Dónde está el negro, en la pantalla. */ val r = RectF(); var round = 0f
        /** La esquina con color. */ var lx = 1f; var ly = 0f; /** Plegada es toda negra: el color entra al abrirla. */ var lit = 0f; /** Qué tanto es la barrita gris. */ var thin = 0f
        /** La barrita: por dónde va del camino, cuánto se dobla con él, dónde estaría suelta y cuánto se ve de su largo. */ var at = 0f; var bend = 1f; var fx = 0f; var fy = 0f; var len = 1f
        private val gray = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val thread = Path(); private val pts = FloatArray(2 * 49)
        /** El medio de la barrita. */ fun mid(): PointF { rail.line(pts, at, 2f, bend, fx, fy); return PointF(pts[48], pts[49]) }
        /** La pone donde va, sin animar. */ fun set() { bend = if (dock == Dock.FREE) 0f else 1f; at = if (dock == Dock.FREE) rail.near(goal.centerX(), goal.centerY()) else rest(); if (dock == Dock.FREE) { fx = goal.centerX(); fy = goal.centerY() } else { fx = rail.x(at); fy = rail.y(at) } }
        /** Lo que ocupa ahora. */ fun hug() { r.set(around(at, (dp(TAB) - dp(THIN)) * len, bend, fx, fy)) }
        private fun thread(k: Canvas) { val size = (dp(TAB) - dp(THIN)) * len * thin * thin; rail.line(pts, at, size, bend, fx, fy); thread.rewind(); val ox = params.x; val oy = params.y; for (i in 0 until pts.size / 2) if (i == 0) thread.moveTo(pts[0] - ox, pts[1] - oy) else thread.lineTo(pts[2 * i] - ox, pts[2 * i + 1] - oy)
            gray.strokeWidth = dp(THIN).toFloat(); gray.color = Tint.alpha(GREY, (0xA6 * thin * minOf(1f, len * 4)).toInt()); k.drawPath(thread, gray) }
        private val path = Path(); private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }; private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        private var downX = 0f; private var downY = 0f; private var gone = false; private var drags = false; private val far = dp(12); private val from = RectF(); private var began = 0L; private var stuck = 0; private var held = false
        init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }

        /** Cuánto se separó de cada borde. */
        private fun gap(side: Int) = when (side) { Dock.LEFT -> r.left - room.left; Dock.TOP -> r.top; Dock.RIGHT -> room.wide - room.right - r.right; else -> room.whole - r.bottom }
        /** Qué tan apoyada está contra un borde: 1, del todo; 0, suelta. */
        private fun hold(side: Int) = if (!on(side)) 0f else (1 - gap(side) / dp(20)).coerceIn(0f, 1f) * (1 - thin)

        /** El cuerpo, con las esquinas que van perdiendo la curva contra el borde. */
        fun outline(): Path { path.rewind(); val ox = -params.x.toFloat(); val oy = -params.y.toFloat(); val w = r.width(); val h = r.height(); if (w < 1 || h < 1) return path
            val hl = hold(Dock.LEFT); val ht = hold(Dock.TOP); val hr = hold(Dock.RIGHT); val hb = hold(Dock.BOTTOM); val most = round.coerceAtMost(minOf(w, h) / 2)
            fun curve(a: Float, b: Float) = most * (1 - maxOf(a, b))
            val tl = curve(hl, ht); val tr = curve(hr, ht); val br = curve(hr, hb); val bl = curve(hl, hb); val l = r.left + ox; val t = r.top + oy; val e = r.right + ox; val b = r.bottom + oy; val z = 0.45f
            path.moveTo(l + tl, t); path.lineTo(e - tr, t); path.cubicTo(e - tr * z, t, e, t + tr * z, e, t + tr); path.lineTo(e, b - br); path.cubicTo(e, b - br * z, e - br * z, b, e - br, b)
            path.lineTo(l + bl, b); path.cubicTo(l + bl * z, b, l, b - bl * z, l, b - bl); path.lineTo(l, t + tl); path.cubicTo(l, t + tl * z, l + tl * z, t, l + tl, t); path.close()
            neck.rewind(); if (thin > 0) return path; if (hl > 0) neck(hl, gap(Dock.LEFT), h, w) { u, v -> room.left + ox + u to t + h / 2 + v }; if (hr > 0) neck(hr, gap(Dock.RIGHT), h, w) { u, v -> room.wide - room.right + ox - u to t + h / 2 + v }
            if (ht > 0) neck(ht, gap(Dock.TOP), w, h) { u, v -> l + w / 2 + v to oy + u }; if (hb > 0) neck(hb, gap(Dock.BOTTOM), w, h) { u, v -> l + w / 2 + v to room.whole + oy - u }
            return path }
        private val neck = Path()
        /** Las dos curvas que lo funden con el borde. Aparecen recién cuando llega: [size] es el lado que mira al borde y [deep], el otro. */
        private inline fun neck(k: Float, s: Float, size: Float, deep: Float, at: (Float, Float) -> Pair<Float, Float>) {
            if (s > dp(3)) return; val half = size / 2; val foot = minOf(edge.toFloat(), deep / 2)
            for (g in intArrayOf(-1, 1)) { val (x0, y0) = at(0f, g * (half + foot)); val (x1, y1) = at(foot * 0.45f, g * half); val (x2, y2) = at(s + foot, g * half); val (x3, y3) = at(s + foot, 0f); val (x4, y4) = at(0f, 0f); val (cx, cy) = at(0f, g * (half + foot * 0.45f))
                neck.moveTo(x0, y0); neck.cubicTo(cx, cy, x1, y1, x2, y2); neck.lineTo(x3, y3); neck.lineTo(x4, y4); neck.close() }
        }
        override fun dispatchDraw(k: Canvas) { if (thin > 0) thread(k); if (thin == 1f) { place(); return }; val p = outline(); if (p.isEmpty) return; ink.color = Tint.alpha(Color.BLACK, (255 * (1 - thin * thin * thin)).toInt()); k.drawPath(neck, ink); k.drawPath(p, ink)
            place(); val n = k.save(); k.clipPath(p); if (lit > 0) { if (shown() < 1) light(k); picture(k) }; super.dispatchDraw(k); k.restoreToCount(n) }
        /** La luz sale de la esquina contraria al borde y se apaga antes de llegar a él, así la unión queda negra. */
        private fun light(k: Canvas) { val l = r.left - params.x; val t = r.top - params.y; val x = l + r.width() * lx; val y = t + r.height() * ly; val t0 = shade
            // Pegada a un solo costado, la distancia al borde es el ancho; arriba o abajo, el alto.
            val room = minOf(if (on(Dock.LEFT) || on(Dock.RIGHT)) r.width() else Float.MAX_VALUE, if (on(Dock.TOP) || on(Dock.BOTTOM)) r.height() else Float.MAX_VALUE, max(r.width(), r.height()), dp(230).toFloat()) * 0.88f; if (room < 2) return
            glow.alpha = (lit * (1 - shown()) * 255).toInt(); glow.shader = RadialGradient(x, y, room, intArrayOf(Tint.alpha(t0.main, 0x9E), Tint.alpha(Tint.mix(t0.main, t0.deep, 0.6f), 0x66), Tint.alpha(t0.deep, 0x26), Tint.alpha(t0.deep, 0)), floatArrayOf(0f, 0.32f, 0.68f, 1f), Shader.TileMode.CLAMP)
            k.drawRect(l, t, l + r.width(), t + r.height(), glow) }
        // ---- La tapa de fondo ----
        private inner class Shot(val b: Bitmap) { val s = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); /** Las tapas claras se oscurecen más, para que se lea. */ val veil = runCatching { val n = 12; val o = Bitmap.createScaledBitmap(if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b, n, n, true); val p = IntArray(n * n); o.getPixels(p, 0, n, 0, 0, n, n); p.map { Color.luminance(it) }.average().toFloat() }.getOrDefault(0.5f).let { 0.34f + 0.32f * it.coerceIn(0f, 0.8f) / 0.8f } }
        private var art: Shot? = null; private var past: Shot? = null; private var mix = 1f; private var fade: ValueAnimator? = null; private val shot = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val fit = Matrix(); private val dim = Paint()
        /** Cuánto tapa la tapa al color. */ private fun shown() = if (art != null) if (past != null) 1f else mix else if (past != null) 1 - mix else 0f
        /** Pasa de una tapa a la otra sin quedarse nunca sin fondo. */
        fun cover(b: Bitmap?) { if (b === art?.b) return; fade?.cancel(); past = if (art != null && mix < 0.5f && past != null) past else art; art = b?.let { Shot(it) }; mix = 0f
            if (!ValueAnimator.areAnimatorsEnabled() || lit == 0f) { mix = 1f; past = null; invalidate(); return }
            fade = ValueAnimator.ofFloat(0f, 1f).apply { duration = 420; addUpdateListener { mix = it.animatedValue as Float; if (mix == 1f) past = null; invalidate() }; start() } }
        /** De qué lado sale el negro. Al moverla de un borde a otro, pasa de a poco. */ private val black = FloatArray(4); private var last = 0L
        private fun picture(k: Canvas) { if (shown() <= 0) return; val l = r.left - params.x; val t = r.top - params.y; val e = l + r.width(); val b = t + r.height(); if (r.width() < 1 || r.height() < 1) return
            fun one(s: Shot, a: Float) { val z = max(r.width() / s.b.width, r.height() / s.b.height); fit.setScale(z, z); fit.postTranslate(l + (r.width() - s.b.width * z) / 2, t + (r.height() - s.b.height * z) / 2); s.s.setLocalMatrix(fit); shot.shader = s.s; shot.alpha = (255 * a * lit).toInt(); k.drawRect(l, t, e, b, shot) }
            val a = art; val o = past; if (o != null) one(o, if (a == null) 1 - mix else 1f); if (a != null) one(a, mix)
            dim.shader = null; dim.color = Color.BLACK; dim.alpha = (255 * ((o?.veil ?: a!!.veil) + ((a?.veil ?: o!!.veil) - (o?.veil ?: a!!.veil)) * mix)).toInt(); k.drawRect(l, t, e, b, dim)
            // Tres cuartos del panel van del negro del borde a la tapa.
            val main = if (on(Dock.LEFT)) 0 else if (on(Dock.RIGHT)) 2 else if (on(Dock.TOP)) 1 else if (on(Dock.BOTTOM)) 3 else 0; val n = SystemClock.uptimeMillis(); val s = if (last == 0L || !ValueAnimator.areAnimatorsEnabled() || black.all { it == 0f }) 1f else ((n - last).coerceAtMost(50) / 220f); last = n; var goes = false
            for (i in 0..3) { val w = if (i == main) 1f else 0f; val d = (w - black[i]).coerceIn(-s, s); black[i] += d; if (black[i] != w) goes = true; if (black[i] <= 0) continue
                val x0 = if (i == 2) e else l; val y0 = if (i == 3) b else t; val q = 0.75f; val x1 = when (i) { 0 -> l + r.width() * q; 2 -> e - r.width() * q; else -> x0 }; val y1 = when (i) { 1 -> t + r.height() * q; 3 -> b - r.height() * q; else -> y0 }
                dim.shader = LinearGradient(x0, y0, x1, y1, intArrayOf(Color.BLACK, 0xE6000000.toInt(), 0x80000000.toInt(), 0x2E000000, 0), floatArrayOf(0f, 0.18f, 0.5f, 0.78f, 1f), Shader.TileMode.CLAMP); dim.alpha = (255 * black[i]).toInt(); k.drawRect(l, t, e, b, dim) }
            if (goes) postInvalidateOnAnimation() }
        /** Lo de adentro sigue al negro, del lado donde está apoyado. */
        fun place() { for (i in 0 until childCount) getChildAt(i).run { val w = layoutParams.width; val h = layoutParams.height.takeIf { it > 0 } ?: height
            translationX = r.left - this@Frame.params().x + if (on(Dock.LEFT)) 0f else if (on(Dock.RIGHT)) r.width() - w else (r.width() - w) / 2; translationY = r.top - this@Frame.params().y + if (on(Dock.BOTTOM)) r.height() - h else 0f } }
        private fun params() = this@Island.params
        /** Que deslizar desde acá no sea «volver» de Android. */
        override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(ch, l, t, r, b); place(); if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, r - l, minOf(b - t, dp(200)))) }

        /** Un gesto corto la abre o la guarda; arrastrarla la despega y la lleva a donde se quiera, abierta o cerrada. */
        private fun swipe(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; began = e.eventTime; gone = false; drags = false; linger(); held = e.y < r.top - params.y + pads().top + dp(26) }
            MotionEvent.ACTION_OUTSIDE -> if (raft?.holds(e.rawX, e.rawY) != true && open && kind != Kind.TALK && kind != Kind.ASK && kind != Kind.NEWS) post { fold() }
            MotionEvent.ACTION_MOVE -> { val x = e.rawX - downX; val y = e.rawY - downY; val ax = kotlin.math.abs(x); val ay = kotlin.math.abs(y)
                if (!gone && max(ax, ay) > far) { val list = content as? ScrollView
                    // Si adentro hay para deslizar, para arriba y para abajo se desliza; se mueve de la manija.
                    if (open && !held && ay > ax && list != null && (list.canScrollVertically(1) || list.canScrollVertically(-1))) return false
                    gone = true; drags = true; lift() }
                if (drags) follow(x, y) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (drags) { drags = false; land(e.rawX - downX, e.rawY - downY, e.eventTime - began) } }; return gone }
        override fun onInterceptTouchEvent(e: MotionEvent) = swipe(e)
        override fun onTouchEvent(e: MotionEvent): Boolean { val s = swipe(e); if (!s && !open && e.actionMasked == MotionEvent.ACTION_UP) { unfold(); return true }; return super.onTouchEvent(e) || s || !open }

        private fun lift() { move?.cancel(); main.removeCallbacks(shrink); from.set(r); stuck = dock; loose = true; lifted = true; sink(); wantX = r.centerX(); wantY = r.centerY(); if (thin == 1f) { val c = mid(); at0 = at; bend0 = bend; wantX = c.x; wantY = c.y; fx = c.x; fy = c.y; from.set(c.x, c.y, c.x, c.y) }; size(Rect(0, 0, room.wide, room.whole)); postOnAnimation(chase) }
        /** Dónde la quiere el dedo. */ private var wantX = 0f; private var wantY = 0f
        private var at0 = 0f; private var bend0 = 0f
        /** La barrita corre por el borde y se va doblando con él; lejos de todos, queda suelta. */
        private fun slide() { val s = rail.near(wantX, wantY); val d = kotlin.math.hypot(rail.flatX(s) - wantX, rail.flatY(s) - wantY); val sticks = d < dp(if (dock == Dock.FREE) 44 else 76); val now = if (sticks) rail.dock(s) else Dock.FREE
            // Al volver a un borde entra por donde está el dedo, no por donde había salido.
            if (sticks && dock == Dock.FREE) at = s; if (now != dock) { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); dock = now }; if (!ValueAnimator.areAnimatorsEnabled()) creep(1f) }
        private fun creep(k: Float) { if (dock != Dock.FREE) at = rail.wrap(at + rail.way(at, rail.near(wantX, wantY)) * k); val g = (if (dock == Dock.FREE) 0f else 1f) - bend; bend = if (kotlin.math.abs(g) < 0.01f) bend + g else bend + g * minOf(1f, k * 0.7f); fx += (wantX - fx) * k; fy += (wantY - fy) * k; hug(); invalidate() }
        private fun follow(x: Float, y: Float) { wantX = from.centerX() + x; wantY = from.centerY() + y; if (thin == 1f) { slide(); return }; val w = from.width() / 2; val h = from.height() / 2
            // Los bordes tiran: atrapan de cerca, y para soltarla hay que alejarse un poco más.
            val now = Dock.magnet(dock, wantX - w - room.left, wantY - h, room.wide - room.right - wantX - w, room.whole - wantY - h, dp(34).toFloat(), dp(64).toFloat())
            if (now != dock) { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); val was = Dock.upright(dock); dock = now; if (!open && was != Dock.upright(now)) swap() }
            if (!ValueAnimator.areAnimatorsEnabled()) aim(1f) }
        /** La acerca a donde va: contra el borde que la atrapó, o debajo del dedo. */
        private fun aim(k: Float) { if (thin == 1f) { creep(k); return }; val w = r.width() / 2; val h = r.height() / 2; val a = room.left.toFloat(); val b = (room.wide - room.right).toFloat(); val c = room.whole.toFloat()
            val x = if (on(Dock.LEFT)) a + w else if (on(Dock.RIGHT)) b - w else wantX.coerceIn(a + w, max(a + w, b - w)); val y = if (on(Dock.TOP)) h else if (on(Dock.BOTTOM)) c - h else wantY.coerceIn(h, max(h, c - h))
            val nx = r.centerX() + (x - r.centerX()) * k; val ny = r.centerY() + (y - r.centerY()) * k; r.set(nx - w, ny - h, nx + w, ny + h); val (px, py) = Dock.light(dock); lx += (px - lx) * k; ly += (py - ly) * k; invalidate() }
        private val chase = object : Runnable { override fun run() { if (!lifted || !isAttachedToWindow) return; aim(0.42f); postOnAnimation(this) } }
        private fun land(x: Float, y: Float, ms: Long) { val f = Dock.flick(stuck, x, y, ms, dp(130).toFloat())
            // Un gesto corto deja la pestaña donde estaba: solo la abre o la guarda.
            if (f != 0 && (f > 0) != open) { dock = stuck; if (thin == 1f) { at = at0; bend = bend0 }; lifted = false; made = null; if (f > 0) unfold() else fold(); if (loose) settle(); return }
            follow(x, y); if (thin == 1f) { store.islandDock = dock; if (dock == Dock.FREE) { store.railX = -1f; store.islandX = wantX / room.wide; store.islandAt = (wantY / room.tall).coerceIn(0f, 1f) } else { val s = rail.near(wantX, wantY); store.railX = rail.flatX(s) / room.wide; store.railY = rail.flatY(s) / room.whole; store.islandX = store.railX; if (!on(Dock.TOP) && !on(Dock.BOTTOM)) store.islandAt = (rail.y(s) / room.tall).coerceIn(0f, 1f) }; settle(); return }
            store.railX = -1f; store.islandDock = dock; store.islandX = wantX / room.wide; if (!on(Dock.TOP) && !on(Dock.BOTTOM)) store.islandAt = ((wantY - from.height() / 2 + dp(TAB / 2)) / room.tall).coerceIn(0f, 1f); settle() }
        override fun onDetachedFromWindow() { super.onDetachedFromWindow(); drags = false }
    }

    private var move: ValueAnimator? = null
    /** Se está moviendo con el dedo, o todavía no se acomodó: la ventana ocupa toda la pantalla y lo que se mueve es el dibujo. */
    internal var loose = false; private set
    /** La tiene el dedo: todavía no está en ningún borde. */
    private var lifted = false
    private val goal = RectF(); private var turn: ValueAnimator? = null
    /** Al despegarse de un costado se acuesta, y al pegarse a otro se para. */
    private fun swap() { val f = frame ?: return; made = null; build(); val v = content ?: return; val (w, h) = ask(v); val a = f.r.width(); val b = f.r.height(); turn?.cancel()
        fun put(k: Float) { val x = f.r.centerX(); val y = f.r.centerY(); val nw = a + (w - a) * k; val nh = b + (h - b) * k; f.r.set(x - nw / 2, y - nh / 2, x + nw / 2, y + nh / 2); f.invalidate() }
        if (!ValueAnimator.areAnimatorsEnabled()) { put(1f); return }
        turn = ValueAnimator.ofFloat(0f, 1f).apply { duration = 200; interpolator = PathInterpolator(0.2f, 0.9f, 0.25f, 1f); addUpdateListener { if (loose) put(it.animatedValue as Float) }; start() } }
    /** La soltaron: va a su lugar y ahí la ventana vuelve a medir lo justo. */
    private fun settle() { lifted = false; turn?.cancel(); made = null; goal.setEmpty(); landing = true; show(State.now); landing = false; linger() }
    private var landing = false
    private fun add() {
        room = measure(); val f = Frame(); frame = f; made = null; loose = false; dock = store.islandDock; Dock.light(dock).let { f.lx = it.first; f.ly = it.second }
        params = WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, FLAGS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT; title = "ADA, pestaña"; if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
            if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS } else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val up = Dock.upright(dock); f.r.set(none(spot(dp(if (up) NARROW else TAB), dp(if (up) TAB else NARROW)))); f.round = dp(16).toFloat(); goal.setEmpty(); if (slim) { goal.set(spot(dp(TAB), dp(THIN))); f.thin = 1f; f.len = 0f; f.set(); f.hug(); goal.setEmpty() }; if (veiled) f.visibility = View.INVISIBLE
        window(f.r).let { params.x = it.left; params.y = it.top; params.width = it.width(); params.height = it.height() }; wm.addView(f, params)
    }
    /** Metida en el borde, o hecha un punto si está suelta. */
    private fun none(s: RectF) = RectF(s).apply { if (on(Dock.LEFT)) right = left else if (on(Dock.RIGHT)) left = right else if (on(Dock.TOP)) bottom = top else if (on(Dock.BOTTOM)) top = bottom else set(centerX(), centerY(), centerX(), centerY()) }
    /** Lo que ocupa la ventana: el negro, las curvas contra el borde y, cerrada, un lugar cómodo para tocarla sin apuntar. */
    private fun window(s: RectF): Rect { val o = Rect(); s.roundOut(o); if (on(Dock.LEFT) || on(Dock.RIGHT)) { o.top -= edge; o.bottom += edge }; if (on(Dock.TOP) || on(Dock.BOTTOM)) { o.left -= edge; o.right += edge }; o.intersect(0, 0, room.wide, room.whole)
        if (slim) { if (on(Dock.LEFT)) o.left = room.left; if (on(Dock.RIGHT)) o.right = room.wide - room.right
            // Arriba y abajo los toques son de Android: se la agarra de lo que asoma hacia adentro.
            if (o.top < room.bar && (on(Dock.TOP))) o.bottom = max(o.bottom, room.bar + dp(22)); if (o.bottom > room.tall && on(Dock.BOTTOM)) o.top = minOf(o.top, room.tall - dp(22)) }; val reach = dp(if (slim) 30 else 48); val x = max(0, reach - o.width()); val y = max(0, reach - o.height()); if (on(Dock.LEFT)) o.right += x else if (on(Dock.RIGHT)) o.left -= x else o.inset(-(x + 1) / 2, 0); if (on(Dock.BOTTOM)) o.top -= y else if (on(Dock.TOP)) o.bottom += y else o.inset(0, -(y + 1) / 2)
        o.intersect(0, 0, room.wide, room.whole); return o }
    private fun size(o: Rect) { val f = frame ?: return; if (params.x == o.left && params.y == o.top && params.width == o.width() && params.height == o.height()) return
        params.x = o.left; params.y = o.top; params.width = max(1, o.width()); params.height = max(1, o.height()); runCatching { wm.updateViewLayout(f, params) }; f.invalidate() }
    private fun drop() { sink(true); move?.cancel(); move = null; turn?.cancel(); main.removeCallbacks(beat); frame?.let { runCatching { wm.removeViewImmediate(it) } }; frame = null; made = null; content = null; player = null; was = null; dyed.clear(); fill = {}; kind = Kind.NONE; open = false; more = false; loose = false; lifted = false }
    /** Vuelve a meterse en el borde. */
    private fun hide() { val f = frame ?: return; sink(); main.removeCallbacks(beat); fill = {}; made = null; content?.animate()?.alpha(0f)?.setDuration(120)?.start(); lifted = false; if (loose) { loose = false; dock = store.islandDock }
        morph(none(f.r.let { val h = minOf(it.height(), dp(TAB).toFloat()); RectF(it.left, if (on(Dock.BOTTOM)) it.bottom - h else it.top, it.right, if (on(Dock.BOTTOM)) it.bottom else it.top + h) }), dp(16).toFloat()) { if (frame === f && kind == Kind.NONE) drop() } }

    private fun wide() = pads().let { p -> (if (slim) 0 else p.left + p.right) + if (slim) dp(if (Dock.upright(dock)) THIN else TAB) else if (!open) dp(if (Dock.upright(dock)) (if (kind == Kind.IDLE) 26 else NARROW) else (if (kind == Kind.IDLE) 72 else TAB + 8)) else minOf(room.wide - room.left - room.right - dp(56), p.left + p.right + dp(if (kind == Kind.TALK || kind == Kind.ASK || kind == Kind.NEWS) 276 else if (kind == Kind.MUSIC || kind == Kind.IDLE && playing) 296 else 264)) - p.left - p.right }
    /** Cuánto mide lo de adentro. */
    private fun ask(v: View): Pair<Int, Int> { val w = wide(); v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); val h = v.measuredHeight.coerceAtMost(room.tall - (if (on(Dock.TOP)) 0 else room.bar) - dp(20) - edge * 2); v.layoutParams = v.layoutParams.apply { width = w; height = h }; return w to h }
    /** Acomoda el tamaño y el lugar a lo que hay adentro. */
    private fun fit() {
        val v = content ?: return; if (loose && !landing) return; if (landing) { loose = false }
        val (w, h) = ask(v); val s = spot(w, h); if (s == goal) { float(); return }
        goal.set(s); morph(s, if (open) dp(28).toFloat() else if (dock == Dock.FREE) h / 2f else dp(if (slim) THIN else if (Dock.corner(dock)) 22 else 16).toFloat(), landing) {}; float()
    }
    /** La ventana toma de una el tamaño que abarca los dos, y lo que se anima es el dibujo: así no tironea. */
    private fun morph(to: RectF, q: Float, flies: Boolean = false, then: () -> Unit) {
        val f = frame ?: return; move?.cancel(); val a = RectF(f.r); val b = RectF(to); val q0 = f.round; val (x1, y1) = Dock.light(dock); val x0 = f.lx; val y0 = f.ly; val l0 = f.lit; val l1 = if (open) 1f else 0f; val n0 = f.thin; val n1 = if (slim || kind == Kind.NONE && n0 == 1f) 1f else 0f
        // La barrita se junta en un punto y de ahí sale el negro; al guardarse, al revés. Si solo cambia de lugar, corre por el borde.
        val line = n0 == 1f && n1 == 1f; val p0 = f.at; val b0 = f.bend; val u0 = f.fx; val v0 = f.fy; val g0 = if (n0 == 1f || n1 == 0f) f.len else 1f; val g1 = if (kind == Kind.NONE) 0f else 1f; if (n1 == 1f && kind != Kind.NONE) f.set(); val p1 = f.at; val b1 = f.bend; val u1 = f.fx; val v1 = f.fy; val way = rail.way(p0, p1)
        fun dot(o: RectF) { val c = f.mid(); val h = dp(THIN) / 2f; o.set(c.x - h, c.y - h, c.x + h, c.y + h) }; if (n0 == 1f && n1 == 0f) dot(a); val z = RectF(b); if (n0 < 1f && n1 == 1f) dot(z)
        val runs = line && flies; if (runs) { f.at = p0; f.bend = b0; f.fx = u0; f.fy = v0 }
        fun end() { loose = false; f.r.set(b); f.round = q; f.lx = x1; f.ly = y1; f.lit = l1; f.thin = n1; f.len = g1; if (runs) f.set(); if (kind != Kind.NONE) size(window(b)); f.invalidate(); then(); if (flies) fit(); float() }
        if (kind == Kind.NONE) goal.setEmpty()
        if (!ValueAnimator.areAnimatorsEnabled()) { end(); return }
        // Volando a su lugar, los bordes la siguen atrayendo hasta que llega.
        if (flies) { loose = true; size(Rect(0, 0, room.wide, room.whole)) } else size(window(a).apply { union(window(b)) })
        move = ValueAnimator.ofFloat(0f, 1f).apply { duration = if (flies) 240 else if (b.width() * b.height() > a.width() * a.height()) 380 else 280; interpolator = PathInterpolator(0.2f, 0.9f, 0.25f, 1f)
            addUpdateListener { val t = it.animatedValue as Float; fun m(p: Float, n: Float) = p + (n - p) * t
                f.len = m(g0, g1); if (runs) { f.at = rail.wrap(p0 + way * t); f.bend = m(b0, b1); f.fx = m(u0, u1); f.fy = m(v0, v1) }
                if (line) f.hug() else f.r.set(m(a.left, z.left), m(a.top, z.top), m(a.right, z.right), m(a.bottom, z.bottom)); f.round = q0 + (q - q0) * t; f.lx = x0 + (x1 - x0) * t; f.ly = y0 + (y1 - y0) * t; f.lit = l0 + (l1 - l0) * t; f.thin = n0 + (n1 - n0) * t; f.invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() { private var off = false; override fun onAnimationCancel(x: android.animation.Animator) { off = true }; override fun onAnimationEnd(x: android.animation.Animator) { if (!off) end() } }); start() }
    }

    /** Un segundo a la vez, y solo si hay algo que cuenta. */
    private val beat = object : Runnable { override fun run() { if (frame == null) return; if (Focus.over()) { val n = Focus.name; Focus.stop(app); Bell.over(app, n); return }; fill(State.now); tick() } }
    private fun tick() { main.removeCallbacks(beat); if (frame != null && Focus.on && !Focus.paused) main.postDelayed(beat, 1000 - (System.currentTimeMillis() % 1000)) }

    // ---- Lo que se ve ----

    /** Lo último que se armó: si es lo mismo con otro tamaño, se cambia de una, sin fundido. */ private var was: Any? = null
    private fun build() {
        val f = frame ?: return; val old = content; fill = {}; dyed.clear(); val p = pads(); val same = old != null && was == listOf(kind, open); was = listOf(kind, open)
        val v: View = if (slim) View(c).apply { minimumHeight = dp(if (Dock.upright(dock)) TAB else THIN); contentDescription = "Abrir el menú de ADA" } else if (!open) tab() else ScrollView(c).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; val now = col()
            when (kind) { Kind.ASK, Kind.TALK -> talk(now); Kind.NEWS -> news?.let { note(now, it) }; Kind.FOCUS -> focus(now); Kind.MUSIC -> music(now); else -> nook(now) }
            if (menus() && kind == Kind.IDLE) cards(now, Widgets.chosen(app).take(2)); if (menus() && kind != Kind.TALK) now.addView(wider(), LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = -dp(8) })
            addView(col().apply { addView(View(c).apply { background = round(0x59FFFFFF, 2) }, LinearLayout.LayoutParams(dp(34), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(8) }); addView(now); setPadding(dp(14) + p.left, dp(8) + p.top, dp(14) + p.right, dp(14) + p.bottom) }) }
        if (!open) { v.isClickable = true; v.setOnClickListener { unfold() } }
        content = v; f.addView(v, FrameLayout.LayoutParams(wide(), -2, Gravity.TOP or Gravity.LEFT))
        if ((kind == Kind.MUSIC || kind == Kind.IDLE && playing) && open) fill = { track?.let { player?.show(it) } }
        if (same) f.removeView(old) else if (ValueAnimator.areAnimatorsEnabled()) { v.alpha = 0f; v.animate().alpha(1f).setDuration(200).start(); old?.animate()?.alpha(0f)?.setDuration(140)?.withEndAction { f.removeView(old) }?.start() } else old?.let(f::removeView)
    }
    /** Saca lo que se usa menos a una isla aparte, y lo vuelve a guardar. */
    private fun wider() = icon(R.drawable.ic_less, if (more) "Menos opciones" else "Más opciones") { more = !more; linger(); show(State.now) }.apply { rotation = if (more) 0f else 180f; imageTintList = ColorStateList.valueOf(soft); background = ripple(round(0, 24)) }

    /** Cerrada: dos cosas, una arriba de la otra en los costados y una al lado de la otra en el resto. */
    private fun tab(): View { val up = Dock.upright(dock)
        val about = when (kind) { Kind.IDLE -> "ADA. Tocá para abrir"; Kind.TALK -> "Charla con ADA. Tocá para ver"; Kind.FOCUS -> "Concentración"; Kind.POWER -> "Cargando, $charge por ciento"; else -> "Sonando. Tocá para los controles" }
        val high: View; var low: View? = null; var size = 20 to 34
        when (kind) {
            Kind.TALK, Kind.ASK, Kind.NEWS -> { high = Drawn(c) { k, w, _ -> Brand.mark(k, c, 0f, 0f, w, gold) }; val wave = Wave(c) { sounding() }; low = wave; fill = { s -> wave.think = s.phase == Phase.THINKING; wave.go(busy(s)) } }
            Kind.FOCUS -> { val ring = Drawn(c) { k, w, h -> Charts.ring(k, w / 2, h / 2, w / 2, Focus.share(), 0.2f, 0xFFFFFFFF.toInt(), gold, 0x40FFFFFF) }; high = ring; val m = mini("", 17f); val x = mini("", 13f, soft)
                val both = col().apply { gravity = Gravity.CENTER; addView(m, LinearLayout.LayoutParams(-1, -2)); addView(x, LinearLayout.LayoutParams(-1, -2)) }; low = both; size = 20 to 38
                fill = { val t = clock(Focus.left()); m.set(t.substringBefore(':')); x.set(t.substringAfter(':')); both.contentDescription = t; both.alpha = if (Focus.paused) 0.55f else 1f; ring.invalidate() } }
            Kind.POWER -> { high = Drawn(c) { k, w, h -> val p = Charts.paint(0x55FFFFFF); val o = RectF(w * 0.2f, h * 0.1f, w * 0.8f, h); val r = w * 0.12f; k.drawRoundRect(w * 0.38f, 0f, w * 0.62f, h * 0.1f, r / 2, r / 2, p); k.drawRoundRect(o, r, r, p); p.color = GREEN; k.drawRoundRect(o.left, o.bottom - max(o.height() * charge / 100, r * 2), o.right, o.bottom, r, r, p) }; low = mini("$charge%", 13f, GREEN); size = 26 to 20 }
            Kind.MUSIC -> { high = image(R.drawable.hb_musica, gold).also { dyed += it }; val w = Wave(c, { shade }) { null }; low = w; size = 20 to 34; fill = { w.go(playing) } }
            else -> { high = Drawn(c) { k, w, _ -> Brand.mark(k, c, 0f, 0f, w) }; size = 16 to 0 }
        }
        val p = pads(); val gap = dp(if (kind == Kind.IDLE) 20 else 14); val thin = dp(if (kind == Kind.IDLE) 26 else NARROW)
        return FrameLayout(c).apply { contentDescription = about; setPadding(p.left, p.top, p.right, p.bottom)
            if (up) addView(col().apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, gap, 0, gap); addView(high, square(size.first)); low?.let { addView(it, LinearLayout.LayoutParams(if (it is Wave) dp(18) else -1, dp(size.second)).apply { topMargin = dp(8) }) } }, FrameLayout.LayoutParams(-1, -2))
            else addView(line().apply { gravity = Gravity.CENTER; addView(high, square(size.first)); low?.let { v -> (v as? LinearLayout)?.let { b -> b.orientation = LinearLayout.HORIZONTAL; for (i in 0 until b.childCount) b.getChildAt(i).layoutParams = LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = dp(4) } }; addView(v, LinearLayout.LayoutParams(dp(38), dp(if (v is Wave) 18 else 24)).apply { leftMargin = dp(8) }) } }, FrameLayout.LayoutParams(-1, thin)) }
    }

    private fun cards(box: LinearLayout, l: List<Widgets.Key>) = l.chunked(2).forEach { two -> box.addView(line().apply { two.forEachIndexed { i, b -> addView(col().apply { gravity = Gravity.CENTER; minimumHeight = dp(62); setPadding(dp(4), dp(8), dp(4), dp(8)); background = ripple(round(PANEL, 18)); contentDescription = b.about; isClickable = true
        addView(image(b.img, gold).also { dyed += it }, square(22)); addView(label(b.label, 13f, cream).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) }); setOnClickListener { fold(); send(Widgets.open(app, b.action)) } }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(8) }) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }) }
    /** Lo de la isla flotante: los atajos que se eligen para el widget y lo que se usa cada tanto. */
    private fun menu(box: LinearLayout) { val first = kind == Kind.IDLE; cards(box, Widgets.chosen(app).drop(if (first) 2 else 0))
        val row = line(); fun small(img: Int, word: String, name: String, go: () -> Unit) = row.addView(col().apply { gravity = Gravity.CENTER; minimumHeight = dp(58); background = ripple(round(0, 16)); contentDescription = name; isClickable = true; addView(image(img, cream), square(22)); addView(label(word, 12f, soft).apply { setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f); gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) }); setOnClickListener { go() } }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!first && kind != Kind.TALK) small(R.drawable.ic_mic, "Hablar", "Hablar") { open = false; acts.talk() } else if (!Focus.on) small(R.drawable.ic_clock, "Foco", "Concentrarme") { Focus.pick("", "Concentración", 25); Focus.start(app) }
        small(R.drawable.ic_ada, "Abrir", "Abrir ADA") { fold(); runCatching { app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        small(R.drawable.ic_pulse, "Celular", "Estado del celular") { fold(); runCatching { app.startActivity(Intent(app, MainActivity::class.java).setAction(MainActivity.PULSE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        if (first || kind == Kind.MUSIC) store.islandThin.let { t -> small(if (t) R.drawable.ic_show else R.drawable.ic_hide, if (t) "Mostrar" else "Ocultar", if (t) "Dejar la pestaña a la vista" else "Dejar solo la barrita") { store.islandThin = !t; open = false; show(State.now) } }
        small(R.drawable.ic_power, "Apagar", "Apagar ADA") { acts.off() }; if (box.childCount == 0) box.addView(row) else box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    // ---- La isla flotante: los botones de más, sueltos ----

    internal var raft: Raft? = null; private set
    /** El mismo negro con la misma luz que la pestaña, pero sin tapa ni bordes a los que pegarse. */
    @SuppressLint("ViewConstructor") internal inner class Raft(val key: Any) : FrameLayout(c) { lateinit var spot: WindowManager.LayoutParams
        private val path = Path(); private val glow = Paint(Paint.ANTI_ALIAS_FLAG); /** De qué lado de la pestaña quedó. */ var dx = 0f; var dy = 0f
        init { setWillNotDraw(false) }
        fun holds(x: Float, y: Float) = x >= spot.x && x < spot.x + spot.width && y >= spot.y && y < spot.y + spot.height
        override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { path.rewind(); val q = dp(28).toFloat(); path.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), q, q, Path.Direction.CW)
            val (lx, ly) = Dock.light(dock); val t = shade; glow.shader = RadialGradient(w * lx, h * ly, minOf(max(w, h) * 0.88f, dp(230).toFloat()), intArrayOf(Tint.alpha(t.main, 0x9E), Tint.alpha(Tint.mix(t.main, t.deep, 0.6f), 0x66), Tint.alpha(t.deep, 0x26), Tint.alpha(t.deep, 0)), floatArrayOf(0f, 0.32f, 0.68f, 1f), Shader.TileMode.CLAMP) }
        override fun dispatchDraw(k: Canvas) { k.save(); k.clipPath(path); k.drawColor(Color.BLACK); k.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow); super.dispatchDraw(k); k.restore() }
        override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) linger(); return super.dispatchTouchEvent(e) } }
    /** La pone, la mueve o la saca, según cómo esté la pestaña. */
    private fun float() { if (!(menus() && more) || loose || frame == null) { sink(); return }
        val key = listOf(kind, dock, Tint.now.id, hue?.main, RectF(goal), store.islandThin, Focus.on, Widgets.chosen(app).map { it.action.toString() }); if (raft?.key == key) return
        val old = raft; val b = Raft(key); val box = col().apply { setPadding(dp(12), dp(4), dp(12), dp(12)) }; menu(box)
        b.addView(ScrollView(c).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFillViewport = true; box.gravity = Gravity.CENTER_VERTICAL; addView(box) }, FrameLayout.LayoutParams(-1, -1))
        val m = dp(12); val w = minOf(goal.width().toInt(), room.wide - room.left - room.right - m * 2); box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val g = goal; val at = Dock.raft(floatArrayOf(g.left, g.top, g.right, g.bottom), w.toFloat(), box.measuredHeight.toFloat(), floatArrayOf((room.left + m).toFloat(), (room.bar + dp(6)).toFloat(), (room.wide - room.right - m).toFloat(), (room.tall - m).toFloat()), m.toFloat(), dock)
        b.dx = if (at[0] >= g.right) -1f else if (at[0] + w <= g.left) 1f else 0f; b.dy = if (b.dx != 0f) 0f else if (at[1] >= g.bottom) -1f else 1f
        val p = WindowManager.LayoutParams(w, at[2].toInt().coerceAtLeast(1), at[0].toInt(), at[1].toInt(), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, FLAGS and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv(), PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT; title = "ADA, más opciones"; if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
            if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS } else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        b.spot = p; if (veiled) b.visibility = View.INVISIBLE; try { wm.addView(b, p) } catch (e: Exception) { android.util.Log.w("ADA", "isla flotante", e); return }; raft = b
        old?.let { runCatching { wm.removeViewImmediate(it) } }
        // Sale del lado de la pestaña y se despega.
        if (old == null && ValueAnimator.areAnimatorsEnabled()) { b.alpha = 0f; b.scaleX = 0.94f; b.scaleY = 0.94f; b.pivotX = w / 2f * (1 + b.dx); b.pivotY = p.height / 2f * (1 + b.dy); b.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(PathInterpolator(0.2f, 0.9f, 0.25f, 1f)).start() } }
    private fun sink(now: Boolean = false) { val b = raft ?: return; raft = null; fun out() { runCatching { wm.removeViewImmediate(b) } }
        if (now || !ValueAnimator.areAnimatorsEnabled()) { out(); return }; b.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(150).start(); main.postDelayed({ out() }, 170) }
    private fun sounding(): Float { val s = State.now; return if (s.phase == Phase.SPEAKING) State.voiceLevel else if (s.phase == Phase.LISTENING && !s.muted) State.level else 0f }
    private fun talk(box: LinearLayout) {
        val orb = Orb(c); val tag = label("", 13f, gold, true); val t = label("", 17f, cream).apply { maxLines = 4; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(0f, 1.12f); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val wave = Wave(c) { sounding() }
        box.addView(line().apply { addView(orb, square(44)); addView(tag, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }); addView(wave, LinearLayout.LayoutParams(dp(36), dp(22))) }); t.maxLines = 7; box.addView(t, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val s = State.now
        if (kind == Kind.ASK) { val k = Card.of(emptyList(), emptyList(), s.asking, AdaService.CHAMIGO_ASKS, false, "", emptyList()).filterIsInstance<Card.Ask>().firstOrNull()
            orb.show(Stage.LISTENING); tag.text = if (k?.duet == true) "Duet pregunta" else "Espero tu respuesta"; t.text = k?.question ?: s.asking; t.maxLines = 8; wave.visibility = View.GONE;
            val row = col()
            fun add(b: View) = row.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(if (row.childCount > 0) 8 else 0) })
            fun done(f: () -> Unit) { for (i in 0 until row.childCount) row.getChildAt(i).run { isEnabled = false; alpha = 0.5f }; f() }
            k?.answers?.forEachIndexed { i, a -> add(button(a, i == 0) { done { acts.answer(a) } }) }
            if (k?.duet == true) { add(button("Escribirle", false) { bubble.summon("Duet, ") }); add(button("Ahora no", false) { done { acts.later() } }) }
            box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }); return }
        val mic = icon(R.drawable.ic_mic, "Hablar") { val n = State.now; if (n.muted) acts.pause(false) else if (busy(n)) acts.pause(true) else acts.talk() }; val stop = icon(R.drawable.ic_stop, "Terminar") { acts.stop() }; val see = button("Ver en grande", false) { bubble.summon() }
        box.addView(see, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        box.addView(line().apply { listOf(mic, stop, icon(R.drawable.ic_edit, "Escribir") { bubble.summon("") }, icon(R.drawable.ic_chat, "Ver la charla") { bubble.summon() }, icon(if (more) R.drawable.ic_less else R.drawable.ic_grid, if (more) "Menos" else "Atajos") { more = !more; show(State.now) }).forEach { addView(it, square(48)) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        fill = { n -> val hears = n.phase == Phase.LISTENING; val fresh = !n.hearing.empty
            val g = Stage.of(n.phase != Phase.LOADING, hears, n.phase == Phase.THINKING, n.phase == Phase.SPEAKING, n.talking || fresh && hears, n.muted, n.reply?.cut == true, n.reply?.error == true, n.reply != null)
            wave.think = n.phase == Phase.THINKING; wave.go(busy(n)); wave.visibility = if (busy(n)) View.VISIBLE else View.INVISIBLE; orb.show(g); tag.set(if (g == Stage.PROCESSING && n.line.endsWith("…")) n.line else g.label)
            // Hablando se ve la frase que suena, como un subtítulo.
            t.set(when { n.phase == Phase.SPEAKING -> n.saying.ifBlank { n.partial.ifBlank { n.reply?.text ?: n.line } }; hears -> if (fresh) n.hearing.text else if (n.reply != null && !n.talking) n.reply.text else "Te escucho"; n.phase == Phase.THINKING -> n.said.ifBlank { n.line }; else -> n.reply?.text ?: n.said }.trim().let(Signs::show))
            t.setTextColor(if (hears && !fresh && n.reply == null || n.phase == Phase.THINKING) soft else cream)
            mic.setImageResource(if (n.muted) R.drawable.ic_mic_off else R.drawable.ic_mic); mic.contentDescription = if (n.muted) Halo.UNSHUSH else if (busy(n)) Halo.SHUSH else "Hablar"
            stop.visibility = if (busy(n)) View.VISIBLE else View.GONE; stop.contentDescription = if (n.phase == Phase.SPEAKING) "Interrumpir" else "Terminar"; see.visibility = if (rich(n) && n.phase != Phase.THINKING) View.VISIBLE else View.GONE }
    }

    private fun note(box: LinearLayout, n: News) {
        box.addView(line().apply { minimumHeight = dp(56); contentDescription = "${n.title}. ${n.text}"; val img = ImageView(c).apply { setImageIcon(n.icon); imageTintList = ColorStateList.valueOf(n.color); background = round(Tint.alpha(n.color, 0x33), 15); setPadding(dp(11), dp(11), dp(11), dp(11)) }; addView(img, square(46))
            addView(col().apply { addView(label(n.title, 17f, cream, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }); if (n.text.isNotBlank()) addView(label(n.text, 15f, soft).apply { maxLines = 5; ellipsize = TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) })
            if (n.open != null) setOnClickListener { send(n.open); n.clear(); fold() } })
        n.acts.forEachIndexed { i, (t, p) -> box.addView(button(t, i == 0) { send(p); fold() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(if (i > 0) 8 else 12) }) }
    }
    private fun send(p: PendingIntent) { runCatching { if (Build.VERSION.SDK_INT >= 34) p.send(ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()) else p.send() }.onFailure { android.util.Log.w("ADA", "isla", it) } }

    private fun focus(box: LinearLayout) {
        val n = label("", 17f, cream, true).apply { gravity = Gravity.CENTER }; val ring = Drawn(c) { k, w, h -> Charts.ring(k, w / 2, h / 2, w / 2, Focus.share(), 0.13f, 0xFFFFFFFF.toInt(), gold, 0x33FFFFFF) }
        val bar = Drawn(c, 0, dp(5)) { k, w, h -> val p = Charts.paint(0x33FFFFFF); k.drawRoundRect(0f, 0f, w, h, h, h, p); p.color = -1; k.drawRoundRect(0f, 0f, max(h, w * Focus.share()), h, h, h, p) }; val left = label("", 13f, soft)
        box.addView(line().apply { addView(FrameLayout(c).apply { addView(ring, FrameLayout.LayoutParams(-1, -1)); addView(n, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)) }, square(58))
            addView(col().apply { addView(label(if (Focus.paused) "En pausa" else "Concentración", 13f, gold, true)); addView(label(Focus.name, 17f, cream, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }); }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(14) }) })
        box.addView(bar, LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(12); bottomMargin = dp(6) }); box.addView(left)
        box.addView(button("Ya terminé", true) { val h = Book.get(app).habits.get(Focus.id); Focus.stop(app); if (h != null) Book.get(app).check(h) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        box.addView(button(if (Focus.paused) "Seguir" else "Pausar", false) { linger(); if (Focus.paused) Focus.resume(app) else Focus.pause(app) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val next = label("", 13f, soft).apply { visibility = View.GONE; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }; box.addView(next, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }); ahead { if (it != null) { next.text = "Sigue: $it"; next.visibility = View.VISIBLE; fit() } }
        fill = { val ms = Focus.left(); n.set("${(ms + 59_999) / 60_000}"); left.set(if (Focus.paused) "Faltan ${clock(ms)}" else "${clock(ms)} · termina ${Agenda.hour(System.currentTimeMillis() + ms)}"); ring.invalidate(); bar.invalidate() }
    }

    private var player: Player? = null
    /** Lo que suena. El reproductor es siempre el mismo: solo cambia lo que hay que cambiar, y así no parpadea. */
    private fun music(box: LinearLayout) { if (track == null) look(); val p = player ?: Player().also { player = it }; (p.parent as? ViewGroup)?.removeView(p); p.show(track!!); box.addView(p, LinearLayout.LayoutParams(-1, -2)) }

    /** La tapa va de fondo, detrás de todo el panel: acá están el tema, por dónde va y los botones. */
    internal inner class Player : LinearLayout(c) {
        private val white = 0xE0FFFFFF.toInt(); private var now: Track? = null; private var gear: Any? = this; private var asked = 0L
        private val origin = FrameLayout(c); private val title = label("", 19f, cream, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; dark() }; private val by = label("", 14f, white).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; dark() }
        private val from = label("0:00", 12f, white).apply { fontFeatureSettings = "tnum"; dark() }; private val to = label("0:00", 12f, white).apply { fontFeatureSettings = "tnum"; dark() }
        private val seek = Seek(); private val line = col()
        private val heart = icon(R.drawable.ic_heart, "Me gusta") { like() }; private val down = icon(R.drawable.ic_save, "Descargar") { save() }
        private val go = icon(R.drawable.ic_play, "Reproducir") { val on = now?.playing == true; if (on) pausedHere(); key(if (on) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY) }.apply { background = Lit(dp(26).toFloat(), true) { shade }.touch(); imageTintList = ColorStateList.valueOf(DARK) }
        private val door = label("Ver canción y tapa", 14f, cream).apply { gravity = Gravity.CENTER; minHeight = dp(48); background = ripple(round(PANEL, 16)); isClickable = true; setOnClickListener { fold(); runCatching { app.startActivity(Intent(app, MainActivity::class.java).setAction(MainActivity.TUNES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
        private fun TextView.dark() = setShadowLayer(dp(3).toFloat(), 0f, 1f, 0x99000000.toInt())
        init { orientation = VERTICAL
            addView(origin, LayoutParams(-1, -2).apply { bottomMargin = dp(8) }); addView(title); addView(by, LayoutParams(-1, -2).apply { topMargin = dp(2) })
            line.addView(seek, LayoutParams(-1, dp(32))); line.addView(LinearLayout(c).apply { addView(from, LayoutParams(0, -2, 1f)); addView(to) }); addView(line, LayoutParams(-1, -2).apply { topMargin = dp(8) })
            addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; fun gap() = addView(Space(c), LayoutParams(0, 1, 1f))
                addView(heart, square(48)); gap(); addView(icon(R.drawable.ic_skip, "Anterior") { key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }.apply { rotation = 180f }, square(48)); gap(); addView(go, square(52)); gap(); addView(icon(R.drawable.ic_skip, "Siguiente") { key(KeyEvent.KEYCODE_MEDIA_NEXT) }, square(48)); gap(); addView(down, square(48)) }, LayoutParams(-1, -2).apply { topMargin = dp(8) })
            addView(door, LayoutParams(-1, -2).apply { topMargin = dp(10) }) }

        fun show(t: Track) { val old = now; now = t
            if (old?.title != t.title) { asked = 0; removeCallbacks(back); if (old != null && isShown && ValueAnimator.areAnimatorsEnabled()) for (v in listOf(title, by)) { v.translationX = dp(14).toFloat(); v.animate().translationX(0f).setDuration(260).setInterpolator(PathInterpolator(0.2f, 0.9f, 0.25f, 1f)).start() } }
            title.set(t.title); if (!said) by.set(t.by)
            val g = listOf(t.from, t.buds); if (g != gear) { gear = g; origin.removeAllViews(); origin.addView(source(t.from, t.buds)) }
            go.flip(if (t.playing) R.drawable.ic_pause else R.drawable.ic_play, if (t.playing) "Pausar" else "Reproducir")
            val on = liked(t); heart.flip(if (on) R.drawable.ic_heart_full else R.drawable.ic_heart, if (on) "Sacar el me gusta" else "Me gusta")
            val kept = kept(t); down.flip(if (kept) R.drawable.ic_check else R.drawable.ic_save, if (kept) "Descargada" else "Descargar")
            line.visibility = if (whole(t) > 0) VISIBLE else GONE; seek.fresh(); door.visibility = if (t.art == null && Tunes.included(app) && Tunes.door(app) == null) VISIBLE else GONE }
        private fun ImageButton.flip(img: Int, about: String) { if (tag != img) { tag = img; setImageResource(img) }; if (contentDescription != about) contentDescription = about }

        // ---- Lo que contesta, en el renglón del artista, sin cerrar nada ----
        private var said = false; private val back = Runnable { said = false; now?.let { by.set(it.by) } }
        private fun say(t: String) { said = true; by.set(t); by.announceForAccessibility(t); removeCallbacks(back); postDelayed(back, 3500) }

        // ---- Me gusta y descargar: los de la app que suena, si los ofrece ----
        private fun extras(t: Track) = t.control?.playbackState?.customActions.orEmpty().map { it to Deck.of(it.action, it.name?.toString().orEmpty()) }
        private fun rates(t: Track) = t.control?.let { k -> (k.playbackState?.actions ?: 0) and PlaybackState.ACTION_SET_RATING != 0L && (k.ratingType == Rating.RATING_HEART || k.ratingType == Rating.RATING_THUMB_UP_DOWN) } == true
        private fun song(t: Track) = if (t.title == "Música" || t.title == "Video") null else Song(t.title, t.by)
        private fun liked(t: Track): Boolean { if (rates(t)) t.control!!.metadata?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.let { if (it.isRated) return if (it.ratingStyle == Rating.RATING_HEART) it.hasHeart() else it.isThumbUp }
            val l = extras(t).map { it.second }; if (Deck.Does.LIKED in l) return true; if (rates(t) || Deck.Does.LIKE in l) return false; return song(t)?.let { Songs.saved(app, it) } == true }
        private fun like() { linger(); val t = now ?: return; val on = liked(t); val k = t.control; val x = extras(t).firstOrNull { it.second == (if (on) Deck.Does.LIKED else Deck.Does.LIKE) }?.first
            if (k != null && x != null) k.transportControls.sendCustomAction(x, null)
            else if (k != null && rates(t)) k.transportControls.setRating(if (k.ratingType == Rating.RATING_HEART) Rating.newHeartRating(!on) else if (on) Rating.newUnratedRating(k.ratingType) else Rating.newThumbRating(true))
            else { val s = song(t) ?: return say("No sé qué canción es"); Songs.save(app, s, !on); say(if (on) "La saqué de tu lista de ADA" else "La guardé en tu lista de ADA"); show(t) }
            if (!on && ValueAnimator.areAnimatorsEnabled()) { heart.scaleX = 0.7f; heart.scaleY = 0.7f; heart.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(3f)).start() } }
        private fun kept(t: Track) = t.control?.metadata?.getLong("android.media.metadata.DOWNLOAD_STATUS") == 2L || extras(t).any { it.second == Deck.Does.SAVED }
        private fun save() { linger(); val t = now ?: return; if (kept(t)) return say("Ya está descargada"); val x = extras(t).firstOrNull { it.second == Deck.Does.SAVE }?.first; if (x != null) { t.control!!.transportControls.sendCustomAction(x, null); return say("Descargando") }
            // Las apps de música no dejan descargar desde afuera: se ofrece abrirla.
            val name = Origin.of(app, t.from)?.name; val start = t.control?.sessionActivity; val home = t.from?.let { app.packageManager.getLaunchIntentForPackage(it) }
            if (name == null) return say("No sé en qué app suena"); if (start == null && home == null) return say("$name no me deja bajarla")
            if (SystemClock.elapsedRealtime() - asked > 6000 || asked == 0L) { asked = SystemClock.elapsedRealtime(); return say("Se baja en $name. Tocá otra vez") }
            asked = 0; if (start != null) send(start) else runCatching { app.startActivity(home!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

        // ---- Por dónde va ----
        private fun whole(t: Track) = t.control?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        internal inner class Seek : View(c) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var drag = -1f; /** A dónde la mandó el dedo, hasta que la app lo confirme. */ private var sent = -1L; private var sentAt = 0L; private var fat = 0f
            private val step = Runnable { fresh() }
            init { contentDescription = "Por dónde va"; isClickable = true }
            private fun can() = now?.control?.playbackState?.let { it.actions and PlaybackState.ACTION_SEEK_TO != 0L } == true
            private fun at(): Long { val t = now ?: return 0; val w = whole(t); if (drag >= 0) return (w * drag).toLong(); val s = t.control?.playbackState ?: return 0; val n = SystemClock.elapsedRealtime()
                if (sent >= 0) { if (s.lastPositionUpdateTime < sentAt && n - sentAt < 2500) return sent; sent = -1 }
                return Deck.at(s.position, s.lastPositionUpdateTime, n, s.playbackSpeed, s.state == PlaybackState.STATE_PLAYING, w) }
            fun fresh() { removeCallbacks(step); val t = now ?: return; val w = whole(t); if (w <= 0) return; val x = at(); from.set(Deck.clock(x)); to.set(Deck.clock(w)); invalidate(); if (isAttachedToWindow && open && t.playing && drag < 0) postDelayed(step, 500) }
            override fun onAttachedToWindow() { super.onAttachedToWindow(); fresh() }
            override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(step); drag = -1f }
            private fun put(x: Float) { val r = dp(8).toFloat(); drag = ((x - r) / (width - 2 * r)).coerceIn(0f, 1f); fresh() }
            override fun onTouchEvent(e: MotionEvent): Boolean { if (!can()) return false; when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); linger(); put(e.x) }; MotionEvent.ACTION_MOVE -> put(e.x)
                MotionEvent.ACTION_UP -> { put(e.x); seekTo((whole(now!!) * drag).toLong()); drag = -1f; fresh() }; MotionEvent.ACTION_CANCEL -> { drag = -1f; fresh() } }; return true }
            private fun seekTo(ms: Long) { sent = ms; sentAt = SystemClock.elapsedRealtime(); now?.control?.transportControls?.seekTo(ms) }
            override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.className = "android.widget.SeekBar"; val w = now?.let(::whole) ?: 0; if (w > 0) { i.text = "${Deck.clock(at())} de ${Deck.clock(w)}"; if (can()) { i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD); i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD) } } }
            override fun performAccessibilityAction(a: Int, b: Bundle?): Boolean { val d = when (a) { android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 10_000L; android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -10_000L; else -> return super.performAccessibilityAction(a, b) }; val t = now ?: return false; if (!can()) return false; seekTo((at() + d).coerceIn(0, whole(t))); fresh(); return true }
            override fun onDraw(k: Canvas) { val t = now ?: return; val w = whole(t); if (w <= 0) return; val r = dp(8).toFloat(); val y = height / 2f; val x = r + (width - 2 * r) * (at().toFloat() / w); fat += ((if (drag >= 0) 1f else 0f) - fat) * 0.4f; val h = dp(2) + dp(1) * fat
                p.color = 0x59FFFFFF; k.drawRoundRect(r - h, y - h, width - r + h, y + h, h, h, p); p.color = Tint.mix(-1, shade.main, 0.35f); k.drawRoundRect(r - h, y - h, x, y + h, h, h, p); if (can()) k.drawCircle(x, y, dp(6) + dp(2) * fat, p)
                if (fat > 0.02f && drag < 0 || drag >= 0 && fat < 0.98f) postInvalidateOnAnimation() }
        }
    }

    /** El logo de la app que suena, por dónde se escucha y, del otro lado, su batería: la de cada auricular si el teléfono la da. */
    private fun source(pkg: String?, b: Auris?): View { val o = Origin.of(app, pkg); val gray = 0xD9FFFFFF.toInt(); fun TextView.dark() = setShadowLayer(dp(3).toFloat(), 0f, 1f, 0x99000000.toInt())
        return line().apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(if (b?.asks == true) 48 else 28); contentDescription = listOfNotNull(o?.let { "En ${it.name}" }, b?.said ?: "Este dispositivo", if (b?.asks == true) "Tocá para ver la batería" else null).joinToString(". ")
            addView(if (o?.icon != null) ImageView(c).apply { setImageDrawable(o.icon); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO } else image(if (o == null) R.drawable.hb_musica else o.logo, gray), square(18))
            addView(label(b?.name ?: "Este dispositivo", 14f, gray).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; dark() }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8); rightMargin = dp(8) })
            val t = if (b?.asks == true) "Ver batería" else b?.charge.orEmpty(); if (t.isNotEmpty()) addView(label(t, 14f, if (b?.asks == true) gold else gray).apply { maxLines = 1; fontFeatureSettings = "tnum"; dark() })
            if (b?.asks == true) { background = ripple(round(0, 14)); isClickable = true; setOnClickListener { fold(); runCatching { app.startActivity(Intent(app, MainActivity::class.java).setAction(MainActivity.BUDS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } } } }
    /** El panel de cuando no pasa nada: la semana y lo que sigue. */
    private fun nook(box: LinearLayout) {
        val today = LocalDate.now(); val month = today.month.getDisplayName(java.time.format.TextStyle.SHORT, SPANISH).trimEnd('.').replaceFirstChar { it.uppercase() }
        box.addView(label("$month ${today.year}", 17f, cream, true), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }); box.addView(line().apply {
            for (i in -2..3) { val d = today.plusDays(i.toLong()); val now = i == 0; addView(col().apply { gravity = Gravity.CENTER; addView(label("LMMJVSD"[d.dayOfWeek.value - 1].toString(), 12f, if (now) gold else soft).apply { gravity = Gravity.CENTER }); addView(label("${d.dayOfMonth}", if (now) 20f else 15f, if (now) gold else if (i < 0) 0xFF8D8499.toInt() else cream, now).apply { gravity = Gravity.CENTER }) }, LinearLayout.LayoutParams(0, -2, 1f)) } })
        val next = label("Mirando tu día…", 15f, soft).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }; box.addView(next, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); bottomMargin = dp(10) }); ahead { next.text = if (it == null) "Nada más por hoy" else "Sigue: $it"; fit() }
        if (playing) { look(); music(box) }
        box.addView(button("Hablar", true) { open = false; acts.talk() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    }
    /** Lo próximo de hoy: un recordatorio, un hábito con hora o un evento del calendario. */
    private fun ahead(then: (String?) -> Unit) = work.execute { val t = runCatching { coming(app) }.getOrNull(); main.post { if (frame != null) then(t) } }

    // ---- Piezas ----

    private val cream = 0xFFFAF4FC.toInt(); private val soft = 0xFFB4AABF.toInt(); private val gold get() = shade.main
    private fun dp(v: Int) = (v * c.resources.displayMetrics.density).roundToInt()
    private fun col() = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    private fun line() = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun square(v: Int) = LinearLayout.LayoutParams(dp(v), dp(v))
    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun oval(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    private fun ripple(d: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), d, GradientDrawable().apply { shape = d.shape; cornerRadius = d.cornerRadius; setColor(-1) })
    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(c).apply { text = t; textSize = size; setTextColor(color); typeface = if (bold) Face.bold else Face.plain }
    /** Cerrada el lugar es fijo: no crece con la letra del teléfono. */
    private fun mini(t: String, size: Float, color: Int = -1) = label(t, size, color, true).apply { setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); gravity = Gravity.CENTER; includeFontPadding = false; maxLines = 1; fontFeatureSettings = "tnum" }
    private fun image(img: Int, color: Int) = ImageView(c).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(color) }
    private fun icon(img: Int, about: String, go: () -> Unit) = ImageButton(c).apply { setImageResource(img); contentDescription = about; imageTintList = ColorStateList.valueOf(cream); background = ripple(oval(0)); scaleType = ImageView.ScaleType.CENTER; setOnClickListener { go() } }
    private fun button(t: String, strong: Boolean, go: () -> Unit) = Button(c).apply { text = t; isAllCaps = false; textSize = 15f; typeface = Face.bold; setTextColor(if (strong) DARK else cream); stateListAnimator = null; background = if (strong) Lit(dp(24).toFloat()) { shade }.touch() else ripple(round(PANEL, 24)); minHeight = dp(48); minimumHeight = dp(48); minWidth = dp(64); minimumWidth = dp(64); setPadding(dp(16), 0, dp(16), 0); setOnClickListener { go() } }
    private fun TextView.set(t: String) { if (text.toString() != t) text = t }
    private fun clock(ms: Long) = ((ms + 999) / 1000).let { "%d:%02d".format(it / 60, it % 60) }

    companion object {
        /** Lo que miden, en dp, la pestaña cerrada de ancho y de alto; y cuánto queda abierta sin tocarla. */
        private const val NARROW = 38; /** El grueso de la barrita. */ private const val THIN = 5; private const val GREY = 0xFF9A9A9F.toInt(); private const val TAB = 90; private const val STAY = 12_000L
        private const val PANEL = 0xFF26212E.toInt(); private const val DARK = 0xFF1D0A22.toInt(); private const val GREEN = 0xFF6FE39A.toInt(); private val SPANISH = java.util.Locale("es", "AR")
        private const val FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        private val work: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ada-isla").apply { isDaemon = true } }
        @Volatile private var one: Island? = null
        /** Llegó la tapa de lo que suena. */
        fun tune() { one?.run { main.post { if (playing) { look(); show(State.now) } } } }
        fun refresh() { one?.run { main.post { show(State.now) } } }

        internal fun coming(c: Context, now: Long = System.currentTimeMillis()): String? { val z = ZoneId.systemDefault(); val today = java.time.Instant.ofEpochMilli(now).atZone(z).toLocalDate(); val end = today.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli(); val l = ArrayList<Pair<Long, String>>()
            Shelf.get(c).desk.allPlans.forEach { p -> p.next(now)?.let { if (it < end) l += it to p.name } }
            Book.get(c).habits.left(today.toEpochDay()).forEach { h -> if (h.at >= 0) today.atTime(h.at / 60, h.at % 60).atZone(z).toInstant().toEpochMilli().let { if (it > now) l += it to h.name } }
            Agenda.day(c, 0).forEach { if (!it.whole && it.from > now) l += it.from to it.title }
            return l.minByOrNull { it.first }?.let { "${it.second}, ${Agenda.hour(it.first)}" } }

        /** Publica un aviso de ADA. Si la isla lo puede mostrar, el del sistema queda guardado sin sonar ni taparla. */
        fun post(c: Context, tag: String?, id: Int, b: Notification.Builder, channel: String, spoken: Boolean = false) {
            val m = c.getSystemService(NotificationManager::class.java); val i = one; val ch = m.getNotificationChannel(channel)
            val shows = i != null && i.store.islandNews && State.now.phase != Phase.OFF && i.able() && m.areNotificationsEnabled() && ch != null && ch.importance >= NotificationManager.IMPORTANCE_DEFAULT && m.currentInterruptionFilter <= NotificationManager.INTERRUPTION_FILTER_ALL
            if (!shows) { m.notify(tag, id, b.build()); return }
            val n = b.setGroup("isla").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY).build(); m.notify(tag, id, n)
            i!!.tell(News("$tag/$id", n.smallIcon, if (n.color != 0) n.color else Tint.now.main, n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(), n.actions.orEmpty().take(2).mapNotNull { a -> a.actionIntent?.let { a.title.toString() to it } }, n.contentIntent) { m.cancel(tag, id) }, if (spoken) null else ch!!.sound)
        }
        /** La muestra con un aviso de prueba. Dice qué falta si no se puede. */
        fun demo(c: Context): String { val i = one ?: return "Despertame primero"; if (!Settings.canDrawOverlays(c)) return "Falta el permiso «Aparecer encima»"; if (!i.able()) return "Desbloqueá el teléfono"
            i.tell(News("prueba", android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_ada), Tint.now.main, "Hola, ahora vivo acá", "Así te voy a avisar y a mostrar lo que hablamos. Arrastrame a donde quieras.", emptyList(), null) {}, null); return "Ahí la tenés" }
    }
}

/** Barritas que se mueven con el sonido real; sin fuente de sonido, con un vaivén suave. */
internal class Wave(c: Context, private val tint: () -> Tint = { Tint.now }, private val source: () -> Float?) : View(c) {
    var think = false; private var on = false; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val loud = Loudness(); private var v = 0f; private val born = SystemClock.uptimeMillis()
    fun go(x: Boolean) { if (on != x) { on = x; invalidate() } }
    override fun onDraw(k: Canvas) { val stand = height > width; val z = k.save(); val height = if (stand) this.width else this.height; val width = if (stand) this.height else this.width; if (stand) { k.translate(height.toFloat(), 0f); k.rotate(90f) }
        val n = 5; val w = width / (n * 2f - 1); val t = if (ValueAnimator.areAnimatorsEnabled()) (SystemClock.uptimeMillis() - born) / 1000f else 0.3f
        val s = source(); v += ((if (s == null) 0.55f else loud.of(s)) - v) * 0.35f
        for (i in 0 until n) { val a = (kotlin.math.sin(t * (if (think) 5f else 7f) + i * (if (think) 0.9f else 1.9f)) + 1) / 2; val h = height * (if (!on) 0.18f else if (think) 0.2f + 0.35f * a else 0.18f + 0.82f * v * (0.35f + 0.65f * a)); p.color = Tint.mix(tint().main, tint().deep, i / (n - 1f)); k.drawRoundRect(i * 2 * w, (height - h) / 2, i * 2 * w + w, (height + h) / 2, w / 2, w / 2, p) }
        k.restoreToCount(z)
        if (on && isShown && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(if (s == null) 80 else 33) }
}
