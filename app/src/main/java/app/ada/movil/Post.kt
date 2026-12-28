package app.ada.movil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import app.ada.movil.core.*
import app.ada.movil.core.llm.CloudError
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Executor

/** El correo con Duet: guarda lo último que dejó, para que se vea sin conexión, y le lleva lo que la persona confirmó. De los textos no queda nada en los registros. */
class Post(private val app: Context, private val store: Store, private val sync: Sync, private val pool: Executor) {
    private val file = AtomicFile(File(app.filesDir, "avisos.json")); private val main = Handler(Looper.getMainLooper()); private val bridge = Bridge({ sync.cloud() })
    @Volatile var all: List<Aviso> = runCatching { Aviso.list(JSONArray(file.readFully().decodeToString())) }.getOrDefault(emptyList()); private set
    @Volatile var watcher: (() -> Unit)? = null
    /** Lo último que salió mal, para mostrarlo. */
    @Volatile var trouble = ""; private set
    /** De qué se está hablando: una opción suelta contesta esto. */
    @Volatile private var talking: Pair<Long, Aviso>? = null
    @Volatile private var readAt = 0L; private val offered = HashSet<String>()

    val on get() = store.duet && sync.signedIn()
    private fun now() = System.currentTimeMillis()
    fun news() = if (on) Duet.news(all, now()) else emptyList()
    fun tasks() = if (on) Duet.tasks(all, now()) else emptyList()
    fun fresh() = if (on) Duet.fresh(all, now()) else emptyList()
    fun get(id: String) = all.firstOrNull { it.id == id }
    /** Lo que se puede ofrecer al llamarla: cada cosa se ofrece una sola vez. */
    fun offer(): List<Aviso> = news().filter { offered.add(it.id + it.stamp) }
    fun subject() = talking?.takeIf { now() - it.first < 5 * 60_000 }?.second
    fun about(a: Aviso?) { talking = a?.let { now() to it } }

    private fun keep(l: List<Aviso>) { all = l; runCatching { val o = file.startWrite(); o.write(JSONArray(l.map { it.json() }).toString().toByteArray()); file.finishWrite(o) }; main.post { watcher?.invoke() } }

    /** Trae lo nuevo, como mucho cada diez minutos salvo [now]. Tarda: va fuera del hilo de la pantalla. */
    @Synchronized fun refresh(now: Boolean = false): Boolean {
        if (!on || bridge.waiting() && !now || !now && now() - readAt < 9.5 * 60_000) return false
        readAt = now()
        try {
            if (store.duetOwner != store.cloudUrl) { if (!bridge.own()) throw CloudError("Esa base ya es de otra cuenta de ADA."); store.duetOwner = store.cloudUrl }
            val old = all.associateBy { it.id }; val got = bridge.read()
            // Lo que ya se contó acá y no se llegó a marcar allá, se marca ahora.
            val l = got.map { a -> val o = old[a.id]; if (o == null || o.stamp != a.stamp) a else a.copy(told = a.told || o.told, seen = a.seen || o.seen) }
            keep(l); got.zip(l).forEach { (far, here) -> if (here.told && !far.told) bridge.told(far); if (here.seen && !far.seen) bridge.seen(far) }
            trouble = ""; store.duetWarned = false; return true
        } catch (e: CloudError) {
            trouble = e.message.orEmpty(); Log.w("ADA", "duet: $trouble")
            if (sync.needsTables(trouble) && !store.duetWarned) { store.duetWarned = true; note("duet", "Falta un paso para hablar con Duet", "Hay que correr de nuevo el SQL de ADA en tu Supabase. Está en Ajustes, en Copia en la nube.", MainActivity.SETTINGS) }
        } catch (e: Exception) { trouble = "No pude leer lo que dejó Duet."; Log.w("ADA", "duet: ${e.javaClass.simpleName}") }
        return false
    }
    /** Trae lo nuevo y avisa lo importante: una vez cada cosa, aunque también haya llegado por un aviso de Duet. */
    fun check() { if (on) pool.execute { refresh(); news().filter { it.priority == 2 }.forEach { a -> told(listOf(a)); val s = AdaService.instance; if (s == null) notify(a) else if (s.once(a.title, a.text)) { notify(a); main.post { s.announce(a) } } } } }
    fun retry() { bridge.retry(); readAt = 0; store.duetWarned = false; pool.execute { refresh(true) } }

    fun told(l: List<Aviso>) { if (l.isEmpty()) return; val ids = l.map { it.id }.toSet(); if (l.size == 1) about(l[0]); keep(all.map { if (it.id in ids) it.copy(told = true) else it }); pool.execute { l.forEach { a -> runCatching { bridge.told(a) }; Log.i("ADA", "aviso ${a.id} ${a.kind}") } } }
    fun seen(a: Aviso) { keep(all.map { if (it.id == a.id) it.copy(told = true, seen = true) else it }); pool.execute { runCatching { bridge.seen(a) } } }

    /** Solo con el sí de la persona o el botón Mandar. */
    fun send(text: String, reply: String?) { bridge.send(text, reply); reply?.let { get(it) }?.let { if (it.kind != Aviso.Kind.TAREA) seen(it) }
        store.errands = (store.errands + Errand(now(), To.DUET.label, text, "Mandado")).takeLast(60); State.update { copy(errands = store.errands) }; Log.i("ADA", "pedido a Duet, ${text.length} letras") }
    fun sent() = bridge.sent()

    /** El aviso escrito de algo importante. */
    fun notify(a: Aviso) = note(a.key, a.title, a.text, MainActivity.TASKS, a.id)
    private fun note(tag: String, title: String, text: String, open: String, id: String = "") { val m = app.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("aviso", "Mis avisos", NotificationManager.IMPORTANCE_HIGH))
        Island.post(app, tag, 41, Notification.Builder(app, "aviso").setSmallIcon(R.drawable.ic_ada).setColor(Tint.now.main).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(Bell.open(app, open, id)), "aviso") }
}
