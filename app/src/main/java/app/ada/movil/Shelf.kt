package app.ada.movil

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.AtomicFile
import app.ada.movil.core.*
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Recordatorios, rutinas, listas, notas y metas, guardados en el teléfono. Todo cambio pasa por [change]. */
class Shelf private constructor(private val app: Context) {
    private val file = AtomicFile(File(app.filesDir, "mesa.json")); private val main = Handler(Looper.getMainLooper())
    @Volatile var desk = load(); private set
    @Volatile var watcher: (() -> Unit)? = null
    /** Cómo deshacer lo último, mientras siga abierta la app. */
    @Volatile var undo: Pair<String, () -> Unit>? = null

    private fun load(): Desk {
        val text = try { file.readFully().decodeToString() } catch (e: java.io.IOException) { "" }
        return try { Desk(text) } catch (e: Exception) { runCatching { File(app.filesDir, "mesa-dañada.json").writeText(text) }; Report.note(Faults.OTHER, "No pude leer los recordatorios", e); Desk() }
    }
    @Synchronized fun <T> change(f: Desk.() -> T): T { val r = desk.f(); save(); Reminders.schedule(app); main.post { Widgets.refresh(app); watcher?.invoke() }; return r }
    @Synchronized fun restore(text: String) { desk = Desk(text); save(); Reminders.schedule(app); main.post { Widgets.refresh(app); watcher?.invoke() } }
    /** Sin mover las alarmas: el registro crece a cada rato. */
    @Synchronized fun did(what: String) { desk.did(what); save() }
    private fun save() { val o = file.startWrite(); try { o.write(desk.json().toByteArray()); file.finishWrite(o) } catch (e: Exception) { file.failWrite(o); Report.note(Faults.OTHER, "No pude guardar los recordatorios", e) } }

    companion object {
        @Volatile private var one: Shelf? = null
        fun get(c: Context): Shelf = one ?: synchronized(this) { one ?: Shelf(c.applicationContext).also { one = it } }
        internal fun reset() { one = null }
    }
}

/** Lo que hay en el calendario del teléfono. Solo lo lee, y solo si la persona lo activó. */
object Agenda {
    class Event(val id: Long, val title: String, val from: Long, val to: Long, val whole: Boolean, val where: String)
    fun allowed(c: Context) = Store(c).calendar && c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    fun between(c: Context, from: Long, to: Long): List<Event> {
        if (!allowed(c)) return emptyList()
        val f = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION)
        return runCatching { CalendarContract.Instances.query(c.contentResolver, f, from, to)?.use { k -> List(k.count) { k.moveToPosition(it); Event(k.getLong(0), k.getString(1).orEmpty().ifBlank { "Sin título" }, k.getLong(2), k.getLong(3), k.getInt(4) == 1, k.getString(5).orEmpty()) } } }.getOrNull().orEmpty().distinctBy { it.title to it.from }.sortedBy { it.from }
    }
    /** Los del día [day]: 0 es hoy. De los que ya pasaron hoy, ninguno. */
    fun day(c: Context, day: Int): List<Event> { val z = ZoneId.systemDefault(); val d = LocalDate.now().plusDays(day.toLong()); val a = d.atStartOfDay(z).toInstant().toEpochMilli(); val b = d.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli(); val now = System.currentTimeMillis()
        // Los de todo el día están guardados en hora de Greenwich: se corrigen para no mezclar el de mañana.
        return between(c, a, b - 1).filter { e -> if (e.whole) d.toEpochDay() in Math.floorDiv(e.from, 86_400_000L) until maxOf(Math.floorDiv(e.to, 86_400_000L), Math.floorDiv(e.from, 86_400_000L) + 1) else e.to > now && e.from < b } }
    fun hour(at: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault()).run { Habits.clock(hour * 60 + minute) }
    fun line(e: Event) = if (e.whole) "${e.title}, todo el día" else "${e.title} a ${if (hour(e.from).startsWith("1:")) "la" else "las"} ${hour(e.from)}"
}

/** Lo que suena a su hora: recordatorios, rutinas, eventos del calendario y el resumen de la mañana. Comparte la alarma con los hábitos. */
object Bell {
    const val DONE = "app.ada.movil.LISTO"; const val TIMER = "app.ada.movil.TIEMPO"; const val LATER = "app.ada.movil.RATO"; const val ROUTINE = "app.ada.movil.RUTINA"; const val MORNING = "app.ada.movil.BUENDIA"
    private const val CHANNEL = "recordatorios"; private const val TAG = 31; private const val DAWN = 32
    private fun zone() = ZoneId.systemDefault()
    private fun at(day: LocalDate, minute: Int) = day.atTime(minute / 60, minute % 60).atZone(zone()).toInstant().toEpochMilli()
    /** Ahora no habla por su cuenta. */
    fun silent(c: Context): Boolean { val s = Store(c); val t = LocalDateTime.now(); return s.mode == Mode.NIGHT || s.silent && Hours.inside(s.silentFrom, s.silentTo, t.hour * 60 + t.minute) }

    /** Los próximos momentos en que hay que despertarse. */
    fun times(c: Context): List<Long> { val s = Store(c); val now = System.currentTimeMillis(); val today = LocalDate.now(); val l = ArrayList<Long>()
        Shelf.get(c).desk.next(now)?.let { l += it }
        if (s.silent && s.morning) l += at(today, s.silentTo).let { if (it > now) it else at(today.plusDays(1), s.silentTo) }
        if (s.calendarBefore > 0) { val w = s.calendarBefore * 60_000L; Agenda.between(c, now + w, now + w + 26 * 3_600_000L).firstOrNull { !it.whole && it.from - w > now }?.let { l += it.from - w } }
        return l }

    fun tick(c: Context) {
        val s = Store(c); val now = System.currentTimeMillis(); val from = if (s.bellAt == 0L) now - 60_000 else maxOf(s.bellAt, now - 24 * 3_600_000L); s.bellAt = now; if (from >= now) return
        val due = Shelf.get(c).desk.run { if (next(from)?.let { it <= now } == true) Shelf.get(c).change { due(from, now) } else emptyList() }
        val ready = s.ready(LocalDate.now().toEpochDay()); due.forEach { if (it.routine) begin(c, it) /* Lo que ya marcó desde el widget no suena. */ else if (it.id !in ready) ring(c, it, now - (it.next(from) ?: now) > 10 * 60_000) }
        val w = s.calendarBefore * 60_000L; if (w > 0) Agenda.between(c, maxOf(from, now - 15 * 60_000) + w, now + w).filter { !it.whole && it.from - w in from + 1..now }.forEach { event(c, it) }
        if (s.silent && s.morning && at(LocalDate.now(), s.silentTo) in maxOf(from, now - 3 * 3_600_000L) + 1..now) Thread { runCatching { dawn(c) }.onFailure { Report.note(Faults.OTHER, "No pude armar el resumen de la mañana", it) } }.start()
    }

    private fun quiet(c: Context) = c.getSystemService(android.media.AudioManager::class.java).ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL || c.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
    internal fun mayTalk(c: Context) = !silent(c) && !quiet(c) && AdaService.instance?.there() == true
    private fun speak(c: Context, t: String): Boolean { if (!Store(c).reminderVoice || !mayTalk(c)) return false; AdaService.instance?.speakFirst(t); return true }
    private fun back(c: Context, action: String, id: String, name: String = "") = PendingIntent.getBroadcast(c, id.hashCode(), Intent(c, HabitReceiver::class.java).setAction(action).setData(android.net.Uri.parse("ada:$id")).putExtra("id", id).putExtra("name", name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun open(c: Context, action: String, id: String = "") = PendingIntent.getActivity(c, (action + id).hashCode(), Intent(c, MainActivity::class.java).setAction(action).setData(android.net.Uri.parse("ada:$id")).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun note(c: Context, title: String, text: String, spoken: Boolean) = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_ada).setColor(Tint.now.main).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setOnlyAlertOnce(spoken).setCategory(Notification.CATEGORY_REMINDER)
    private fun post(c: Context, tag: String, n: Notification.Builder, id: Int = TAG, spoken: Boolean = false) = c.getSystemService(NotificationManager::class.java).run { createNotificationChannel(NotificationChannel(CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_HIGH)); Island.post(c, tag, id, n, CHANNEL, spoken) }
    private fun act(c: Context, img: Int, t: String, p: PendingIntent) = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, img), t, p).build()

    fun ring(c: Context, p: Plan, late: Boolean = false) {
        val said = speak(c, "Te recuerdo: ${p.name.replaceFirstChar { it.lowercase() }}.")
        post(c, p.id, note(c, p.name, if (late) "Era para antes, con el teléfono apagado no pude avisarte." else p.rhythm().let { if (p.days.isEmpty()) "Me pediste que te lo recuerde ahora." else it }, said).setContentIntent(open(c, MainActivity.DAY))
            .addAction(act(c, R.drawable.ic_check, "Listo", back(c, DONE, p.id))).addAction(act(c, R.drawable.ic_next, "En un rato", back(c, LATER, p.id, p.name))), spoken = said)
    }
    /** El fin de un rato de concentración, aunque la app esté cerrada. */
    fun pending(c: Context, id: String, name: String) = back(c, TIMER, "foco$id", name)
    fun over(c: Context, name: String) { val said = speak(c, "Se cumplió el tiempo de ${name.replaceFirstChar { it.lowercase() }}."); post(c, "foco", note(c, "Se cumplió el tiempo", name, said).setContentIntent(open(c, MainActivity.DAY)), spoken = said) }
    fun dismiss(c: Context, id: String) = c.getSystemService(NotificationManager::class.java).cancel(id, TAG)
    /** Diez minutos más. Uno de una sola vez ya se había ido de la lista: vuelve por esta. */
    fun later(c: Context, id: String, name: String) { dismiss(c, id); val t = System.currentTimeMillis() + 10 * 60_000; Shelf.get(c).change { put((plan(id) ?: Plan(id, name, -1)).copy(later = t)) } }

    private fun begin(c: Context, p: Plan) {
        if (mayTalk(c)) { AdaService.instance?.routine(p); return }
        post(c, p.id, note(c, p.name, "Tocá para empezar la rutina.", false).setContentIntent(open(c, ROUTINE, p.id)))
    }
    private fun event(c: Context, e: Agenda.Event) { val m = Store(c).calendarBefore; val line = "En $m minutos, a las ${Agenda.hour(e.from)}" + if (e.where.isNotBlank()) ", en ${e.where}" else ""
        val said = speak(c, "En $m minutos tenés ${e.title}.")
        post(c, "e${e.id}", note(c, e.title, line, said).setContentIntent(PendingIntent.getActivity(c, e.id.toInt(), Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)), PendingIntent.FLAG_IMMUTABLE)), spoken = said) }

    /** Buen día: lo arma con lo que haya y lo deja escrito; lo dice solo si es buen momento. */
    private fun dawn(c: Context) { val mind = Mind.get(c); runCatching { mind.post.refresh() }; val t = mind.butler.morning(); val said = java.util.concurrent.atomic.AtomicBoolean()
        val m = Handler(Looper.getMainLooper()); m.post { if (mayTalk(c)) { said.set(true); AdaService.instance?.speakFirst(t) }; post(c, "dia", note(c, "Buen día", t, said.get()).setContentIntent(open(c, MORNING)), DAWN, said.get()) } }
}
