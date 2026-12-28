package app.ada.movil

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import app.ada.movil.core.Faults
import app.ada.movil.core.Habit
import app.ada.movil.core.HabitTalk
import app.ada.movil.core.Habits
import app.ada.movil.core.Tint
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Los hábitos guardados en el teléfono. Hay uno solo en toda la app, y todo cambio pasa por [change]. */
class Book private constructor(private val app: Context) {
    private val file = AtomicFile(File(app.filesDir, "habitos.json"))
    private val store = Store(app); private val main = Handler(Looper.getMainLooper())
    @Volatile var habits = load(); private set
    /** La pantalla que los está mostrando. */
    @Volatile var watcher: (() -> Unit)? = null

    private fun load(): Habits {
        val text = try { file.readFully().decodeToString() } catch (e: java.io.IOException) { "" }
        return try { Habits(text) } catch (e: Exception) {
            // No se pisa: queda aparte por si se puede recuperar.
            runCatching { File(app.filesDir, "habitos-dañado.json").writeText(text) }; Report.note(Faults.OTHER, "No pude leer los hábitos", e); Habits()
        }
    }

    @Synchronized fun <T> change(f: Habits.() -> T): T { val r = habits.f(); save(); store.habitsAt = System.currentTimeMillis(); told(); Mind.get(app).sync.soon(); return r }
    /** Llegaron de la copia en la nube. */
    @Synchronized fun restore(text: String, at: Long) { habits = Habits(text); save(); store.habitsAt = at; told() }

    private fun save() {
        val o = file.startWrite()
        try { o.write(habits.json().toByteArray()); file.finishWrite(o) } catch (e: Exception) { file.failWrite(o); Report.note(Faults.OTHER, "No pude guardar los hábitos", e) }
    }
    private fun told() { Widgets.refresh(app); Reminders.schedule(app); main.post { watcher?.invoke() } }

    /** Lo anota y devuelve qué decir. */
    fun check(h: Habit, day: Long = LocalDate.now().toEpochDay(), times: Int = 1): String {
        val today = LocalDate.now().toEpochDay(); val before = habits.done(h, day)
        if (before) return "${h.name} ya estaba anotado."
        val n = change { check(h.id, day, if (day == today) LocalTime.now().run { hour * 60 + minute } else -1, times) }
        if (day == today) Reminders.dismiss(app, h.id)
        return if (n < h.goal) "Anotado: ${h.name}, $n de ${h.goal}." else Habits.cheer(h, habits.stats(h)) + (habits.get(h.then)?.takeIf { day == today && it in habits.left() }?.let { " ¿Seguís con ${it.name.replaceFirstChar { c -> c.lowercase() }}?" } ?: "")
    }

    companion object {
        @Volatile private var one: Book? = null
        fun get(c: Context): Book = one ?: synchronized(this) { one ?: Book(c.applicationContext).also { one = it } }
        /** Solo para las pruebas. */
        internal fun reset() { one = null }
    }
}

/** Los avisos de los hábitos: a su hora, el repaso de la noche y el cambio de día de los widgets. */
object Reminders {
    const val TICK = "app.ada.movil.AVISO"; const val DONE = "app.ada.movil.HECHO"; const val LATER = "app.ada.movil.DESPUES"; const val AGAIN = "app.ada.movil.OTRAVEZ"
    private const val CHANNEL = "habitos"; private const val NIGHT = 7
    /** Lo que pasó hace más que esto, con el teléfono apagado, ya no se avisa. */
    private const val LATE = 2 * 3_600_000L

    private fun pi(c: Context, action: String, id: String = "", code: Int = 0) = PendingIntent.getBroadcast(c, code, Intent(c, HabitReceiver::class.java).setAction(action).setData(android.net.Uri.parse("ada:$id")).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun moment(day: Long, minute: Int) = LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Deja puesto solo el próximo aviso: al llegar se pone el siguiente. */
    fun schedule(c: Context) {
        val s = Store(c); val b = Book.get(c).habits; val t = LocalDateTime.now(); val today = t.toLocalDate().toEpochDay(); val minute = t.hour * 60 + t.minute
        val times = ArrayList<Long>()
        times += t.toLocalDate().plusDays(1).atTime(0, 0, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        HabitTalk.next(b, today, minute)?.let { times += moment(today + (minute + it.first) / 1440, (minute + it.first) % 1440) }
        if (s.nightAt >= 0 && b.all.isNotEmpty()) times += moment(if (s.nightAt > minute) today else today + 1, s.nightAt)
        if (s.tickAt == 0L) s.tickAt = System.currentTimeMillis()
        val bell = Bell.times(c); val first = (times + bell).min(); val m = c.getSystemService(AlarmManager::class.java)
        // Un recordatorio tiene que ser puntual; lo demás puede esperar a que el teléfono se despierte.
        runCatching { if (first in bell && (android.os.Build.VERSION.SDK_INT < 31 || m.canScheduleExactAlarms())) m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, first, pi(c, TICK)) else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, first, pi(c, TICK)) }.onFailure { Log.w("ADA", "aviso", it) }
    }

    fun tick(c: Context) {
        val s = Store(c); val b = Book.get(c).habits; val now = System.currentTimeMillis(); val from = maxOf(s.tickAt, now - LATE); s.tickAt = now
        Bell.tick(c); Health.pull(c)
        val today = LocalDate.now().toEpochDay()
        for (day in today - 1..today) {
            b.all.filter { it.at >= 0 && moment(day, it.at) in from + 1..now && day == today && it in b.left(today) && (!b.settled(it) || today % 3 == 0L) }.forEach { remind(c, it) }
            if (s.nightAt >= 0 && moment(day, s.nightAt) in from + 1..now && day == today) night(c)
        }
        Widgets.refresh(c); schedule(c)
    }

    private fun channel(c: Context) = c.getSystemService(NotificationManager::class.java).also { it.createNotificationChannel(NotificationChannel(CHANNEL, "Hábitos", NotificationManager.IMPORTANCE_DEFAULT)) }
    private fun open(c: Context, id: String) = PendingIntent.getActivity(c, id.hashCode(), Intent(c, MainActivity::class.java).setAction(MainActivity.HABITS).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun quiet(c: Context) = c.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL || c.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
    /** Si quiere que se lo diga hablando y es buen momento. */
    private fun speak(c: Context, t: String): Boolean { val a = AdaService.instance ?: return false; if (!Store(c).habitVoice || quiet(c) || Bell.silent(c) || !a.there()) return false; a.speakFirst(t); return true }

    fun remind(c: Context, h: Habit) {
        val b = Book.get(c).habits; val st = b.stats(h)
        val line = if (h.cue.isNotBlank()) h.cue.replaceFirstChar { it.uppercase() } + "." else if (h.why.isNotBlank()) "Lo hacés por: ${h.why}." else if (st.streak > 1) "Venís de ${Habits.span(st)}." else "Con hacer un poquito alcanza."
        val said = speak(c, "Es la hora de ${h.name.replaceFirstChar { it.lowercase() }}. ¿Ya lo hiciste o lo hacés ahora?")
        fun act(img: Int, t: String, action: String) = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, img), t, pi(c, action, h.id)).build()
        channel(c); Island.post(c, h.id, NIGHT, Notification.Builder(c, CHANNEL).setSmallIcon(Look.icon(h.icon)).setColor(Tint.habit(h.color)).setContentTitle(h.name).setContentText(line).setAutoCancel(true).setOnlyAlertOnce(said)
            .setContentIntent(open(c, h.id)).addAction(act(R.drawable.ic_check, if (h.goal > 1) "Sumar una" else "Listo", DONE)).addAction(act(R.drawable.ic_next, "En 30 minutos", LATER)), CHANNEL, said)
    }

    /** Cómo estuvo el día, sin retos. Los domingos suma la semana. */
    fun review(c: Context): String {
        val b = Book.get(c).habits; val today = LocalDate.now().toEpochDay(); val due = b.all.filter { it.due(today) && (b.done(it) || it in b.due()) }; val left = due.filterNot { b.done(it) }
        val day = if (due.isEmpty()) "Hoy no tocaba ninguno." else if (left.isEmpty()) "Hoy hiciste todo. Qué bien." else if (left.size == due.size) "Hoy no hubo ninguno anotado. Si hiciste alguno, marcalo; si no, mañana es otro día."
            else "Hoy hiciste ${due.size - left.size} de ${due.size}. " + (if (left.size == 1) "Queda ${left[0].name}." else "Quedan ${left.take(3).joinToString(", ") { it.name }}.")
        return day + if (LocalDate.now().dayOfWeek.value == 7) b.week()?.let { " La semana: $it" }.orEmpty() else ""
    }
    private fun night(c: Context) {
        if (Book.get(c).habits.run { all.isEmpty() || away }) return
        val t = review(c); val said = speak(c, "$t ¿Cómo estuvo tu día?")
        channel(c); Island.post(c, null, NIGHT + 1, Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_ada).setColor(Tint.now.main).setContentTitle("¿Cómo estuvo tu día?").setContentText(t).setStyle(Notification.BigTextStyle().bigText(t)).setAutoCancel(true).setOnlyAlertOnce(said).setContentIntent(open(c, "")), CHANNEL, said)
    }

    fun later(c: Context, id: String) { dismiss(c, id); c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 30 * 60_000, pi(c, AGAIN, id)) }
    fun dismiss(c: Context, id: String) = c.getSystemService(NotificationManager::class.java).cancel(id, NIGHT)
}

/** Los botones de los avisos y de los widgets, y lo que pasa al prender el teléfono o cambiar la hora. */
class HabitReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Mind.get(c); val b = Book.get(c); val id = i.getStringExtra("id").orEmpty(); val h = b.habits.get(id)
        when (i.action) {
            Bell.DONE -> { Bell.dismiss(c, id); Shelf.get(c).did("Listo: ${i.getStringExtra("name").orEmpty().ifEmpty { "un recordatorio" }}") }
            Bell.LATER -> Bell.later(c, id, i.getStringExtra("name").orEmpty())
            Bell.TIMER -> { Focus.clear(); Bell.over(c, i.getStringExtra("name").orEmpty()) }
            Reminders.TICK -> Reminders.tick(c)
            Reminders.DONE -> if (h != null) b.check(h) else Reminders.dismiss(c, id)
            Widgets.FLIP -> Widgets.flip(c, id)
            Widgets.UNDO -> Widgets.back(c)
            LockCard.AWAY -> { Store(c).lockAway = java.time.LocalDate.now().toEpochDay(); LockCard.show(c) }
            Widgets.SKIP -> id.toIntOrNull()?.let { Widgets.skip(c, it) }
            Widgets.TURN -> id.toIntOrNull()?.let { Widgets.turn(c, it, i.getIntExtra("level", 1) > 0) }
            Widgets.FEEL -> Widgets.feel(c, i.getIntExtra("level", 0))
            Reminders.LATER -> Reminders.later(c, id)
            Reminders.AGAIN -> if (h != null && h in b.habits.left()) Reminders.remind(c, h)
            else -> { Reminders.schedule(c); Widgets.refresh(c) }
        }
    }
}
