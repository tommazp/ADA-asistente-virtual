package app.ada.movil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews
import app.ada.movil.core.*
import app.ada.movil.core.llm.Weather
import java.time.LocalDate
import kotlin.math.*

/** Los widgets que son un gráfico, y los de la pantalla de bloqueo. */
object Boards {
    /** El tamaño del widget en dp, con el teléfono parado. */
    class Size(val w: Int, val h: Int)
    fun size(m: AppWidgetManager, id: Int, w: Int, h: Int): Size { val o = m.getAppWidgetOptions(id); return Size(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: w, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: h) }

    /** Dibuja a la medida, sin pasarse de memoria: Android rechaza un widget con imágenes muy grandes. */
    private fun plate(c: Context, s: Size, most: Int = 700_000, f: (Canvas, Float, Float, Float) -> Unit): android.graphics.Bitmap {
        val d = min(c.resources.displayMetrics.density, sqrt(most / (s.w.toFloat() * s.h))); val w = max(1, (s.w * d).toInt()); val h = max(1, (s.h * d).toInt())
        return Widgets.paint(w, h) { f(it, w.toFloat(), h.toFloat(), d * c.resources.configuration.fontScale.coerceIn(1f, 1.15f)) } }
    /** [tap]: null si va adentro de un carrusel, que maneja él los toques. */
    private fun board(c: Context, s: Size, said: String, tap: PendingIntent?, most: Int = 700_000, f: (Canvas, Float, Float, Float) -> Unit) = RemoteViews(c.packageName, R.layout.w_art).apply {
        with(Widgets) { back() }; setImageViewBitmap(R.id.art, plate(c, s, most, f)); setContentDescription(R.id.art, said); if (tap != null) setOnClickPendingIntent(android.R.id.background, tap) }

    private fun weekSaid(b: Habits) = Score.percent(b, LocalDate.now().toEpochDay()).let { if (it < 0) "Mi semana. Todavía sin hábitos" else "Mi semana. Hiciste el $it por ciento" }
    private fun skySaid(c: Context) = Charts.forecast(c)?.days?.firstOrNull()?.let { Weather.line(it, 0) } ?: "El clima. Todavía sin datos"
    fun week(c: Context, b: Habits, s: Size, most: Int = 700_000, tap: PendingIntent? = Widgets.open(c, MainActivity.HABITS)) = board(c, s, weekSaid(b), tap, most) { k, w, h, u -> Charts.week(k, w, h, u, b) }
    fun sky(c: Context, s: Size, most: Int = 700_000, tap: PendingIntent? = Widgets.open(c, MainActivity.DAY)) = board(c, s, skySaid(c), tap, most) { k, w, h, u -> Charts.weather(k, w, h, u, Charts.forecast(c), Store(c).city) }.apply {
        // La misma foto atrás, por si el tamaño real no coincide justo con el del dibujo.
        Charts.forecast(c)?.let { s -> s.hours.firstOrNull()?.code ?: s.days.firstOrNull()?.code }?.let { code -> setImageViewBitmap(R.id.back, Widgets.paint(320, 200) { k -> val f = android.graphics.RectF(0f, 0f, 320f, 200f); Photo.draw(k, f, Photo.sky(code, Charts.forecast(c)?.let(Charts::night) ?: false)); Photo.shade(k, f, 0x800C0A11.toInt(), 0xA60C0A11.toInt()) }) } }
    private fun mood(c: Context, b: Habits, s: Size, most: Int) = board(c, s, "Mi ánimo de los últimos 14 días", null, most) { k, w, h, u -> Charts.mood(k, w, h, u, b) }
    private fun calendar(c: Context, s: Size, year: Boolean, most: Int) = board(c, s, (if (year) Score.year(LocalDate.now().toEpochDay()) else Score.month(LocalDate.now().toEpochDay())).let { (a, b) -> (if (year) "Del año" else "Del mes") + " pasó el ${100 * a / b} por ciento" }, null, most) { k, w, h, u -> Charts.calendar(k, w, h, u, year) }

    /** Varios tableros uno al lado del otro. Pasan solos, y con las flechas se giran a mano: el gesto de costado es de la pantalla de inicio. */
    fun stack(c: Context, b: Habits, s0: Size, id: Int = 0) = RemoteViews(c.packageName, R.layout.w_stack).apply {
        val s = Size(s0.w, max(60, s0.h - 34)); val most = 420_000; val bg = android.R.id.background
        val cards = with(Widgets) { listOfNotNull(Widgets.Card(week(c, b, s, most, null), bg, MainActivity.HABITS), if (Store(c).city.isNotEmpty()) Widgets.Card(sky(c, s, most, null), bg, MainActivity.DAY) else null,
            Widgets.Card(mood(c, b, s, most), bg, "app.ada.movil.VERANIMO"), Widgets.Card(calendar(c, s, true, most), bg, MainActivity.DAY)) }
        with(Widgets) { film(c, cards) }; val d = 3f; val n = cards.size
        // Los puntitos viajan con cada tablero, así siempre marcan el que se ve.
        cards.forEachIndexed { i, k -> k.view.setViewPadding(R.id.art, 0, 0, 0, (34 * c.resources.displayMetrics.density).toInt()); k.view.setViewVisibility(R.id.dots, View.VISIBLE)
            k.view.setImageViewBitmap(R.id.dots, Widgets.paint((n * 14 * d).toInt(), (8 * d).toInt()) { g -> val p = Charts.paint(); for (x in 0 until n) { p.color = if (x == i) -1 else 0x59FFFFFF; val w = (if (x == i) 12 else 6) * d; val m = (x * 14 + 7) * d; g.drawRoundRect(m - w / 2, d, m + w / 2, 7 * d, 3 * d, 3 * d, p) } }) }
        for ((v, go) in listOf(R.id.prev to -1, R.id.next to 1)) setOnClickPendingIntent(v, Widgets.send(c, Widgets.TURN, "$id", go)) }

    /** La hora, que anda sola, con el mes y el año en puntitos. */
    internal fun dated(s: Size) = if (s.w > s.h * 1.5f) R.layout.w_date_wide else R.layout.w_date
    fun date(c: Context, s: Size, id: Int = 0) = RemoteViews(c.packageName, dated(s)).apply {
        with(Widgets) { back() }; val wide = s.w > s.h * 1.5f; val art = if (wide) Size(s.w / 2, s.h) else Size(s.w, max(50, s.h - 84)); setViewVisibility(R.id.film, if (!wide && s.h < 140) View.GONE else View.VISIBLE)
        // Tocar el calendario lo da vuelta; tocar la hora abre el día.
        removeAllViews(R.id.film); listOf(false, true).forEach { year -> addView(R.id.film, RemoteViews(c.packageName, R.layout.w_leaf).apply { setImageViewBitmap(R.id.still, plate(c, art, 300_000) { k, w, h, u -> Charts.calendar(k, w, h, u, year) }); setContentDescription(R.id.still, if (year) "El año. Tocá para ver el mes" else "El mes. Tocá para ver el año"); setOnClickPendingIntent(R.id.still, Widgets.send(c, Widgets.TURN, "$id", 1)) }) }
        setOnClickPendingIntent(android.R.id.background, Widgets.open(c, MainActivity.DAY)) }

    // ---- Pantalla de bloqueo ----
    // El teléfono pone el fondo y deja una sola tinta: todo va en blanco, y lo apagado, en blanco clarito.

    private const val FAINT = 0x59FFFFFF
    private fun small(c: Context, w: Int, h: Int, said: String, tap: PendingIntent, f: (Canvas, Float) -> Unit) = RemoteViews(c.packageName, R.layout.l_art).apply {
        val d = 3f; setImageViewBitmap(R.id.art, Widgets.paint((w * d).toInt(), (h * d).toInt()) { k -> f(k, d) }); setContentDescription(R.id.art, said); setOnClickPendingIntent(android.R.id.background, tap) }

    /** Un anillo con lo hecho hoy. Solo números: lo ve cualquiera que mire el teléfono. */
    fun lockRing(c: Context, t: Widgets.Today) = small(c, 68, 68, if (t.all == 0) "Hoy, nada anotado" else "Hoy, ${t.done.size} de ${t.all}", Widgets.open(c, MainActivity.HABITS)) { k, u ->
        Charts.ring(k, 34 * u, 34 * u, 31 * u, if (t.all == 0) 0f else t.done.size / t.all.toFloat(), 0.17f, -1, -1, FAINT)
        if (t.all > 0 && t.left.isEmpty()) Charts.icon(k, c, R.drawable.ic_check, 22 * u, 22 * u, 24 * u, -1)
        else { Charts.text(k, "${t.done.size}", 34 * u, 36 * u, 20 * u, -1, bold = true, align = android.graphics.Paint.Align.CENTER); Charts.text(k, "de ${t.all}", 34 * u, 49 * u, 11 * u, -1, bold = true, align = android.graphics.Paint.Align.CENTER) } }
    fun lockSky(c: Context) = Charts.forecast(c).let { s -> small(c, 68, 68, skySaid(c), Widgets.open(c, MainActivity.DAY)) { k, u ->
        val d = s?.days?.firstOrNull(); val code = s?.hours?.firstOrNull()?.code ?: d?.code ?: 1; Charts.sky(k, 34 * u, 23 * u, 15 * u, code, s != null && Charts.night(s), 0)
        Charts.text(k, d?.let { "${it.now ?: it.max}°" } ?: "—", 35 * u, 57 * u, 19 * u, -1, bold = true, align = android.graphics.Paint.Align.CENTER) } }
    fun lockTalk(c: Context) = small(c, 68, 68, "Hablar con ADA", Widgets.talk(c)) { k, u -> Charts.ring(k, 34 * u, 34 * u, 30 * u, 0f, 0.09f, off = -1); Charts.icon(k, c, R.drawable.ic_mic, 20 * u, 20 * u, 28 * u, -1) }
    fun lockDuet(c: Context) = small(c, 68, 68, "Hablar con Duet", DuetVoice.tap(c)) { k, u -> Charts.ring(k, 34 * u, 34 * u, 30 * u, 0f, 0.09f, off = -1); Charts.icon(k, c, R.drawable.ic_mic, 22 * u, 14 * u, 24 * u, -1); Charts.text(k, "Duet", 34 * u, 51 * u, 12 * u, -1, bold = true, align = android.graphics.Paint.Align.CENTER) }
    fun lockWeek(c: Context, b: Habits) = small(c, 154, 68, weekSaid(b), Widgets.open(c, MainActivity.HABITS)) { k, u ->
        val day = LocalDate.now().toEpochDay(); val p = Score.percent(b, day); Charts.text(k, "Semana", 16 * u, 25 * u, 12 * u, -1); Charts.text(k, if (p < 0) "—" else "$p%", 16 * u, 48 * u, 21 * u, -1, bold = true)
        val l = Score.week(b, day); val x = 72 * u; val step = 66 * u / 7; val q = Charts.paint(); l.forEachIndexed { i, v -> q.color = FAINT; val a = x + step * i; val wide = step * 0.6f; k.drawRoundRect(a, 16 * u, a + wide, 52 * u, wide, wide, q); if (v > 0) { q.color = -1; k.drawRoundRect(a, 52 * u - max(wide, 36 * u * v), a + wide, 52 * u, wide, wide, q) } } }
    /** Lo que sigue, con el botón para marcarlo. El nombre se ve solo si lo permitió. */
    fun lockNext(c: Context, t: Widgets.Today) = RemoteViews(c.packageName, R.layout.l_next).apply {
        val x = t.left.firstOrNull(); val names = Store(c).lockNames
        setTextViewText(R.id.about, if (t.all == 0) "Hoy" else "Hoy, ${t.done.size} de ${t.all}")
        setTextViewText(R.id.name, if (x == null) (if (t.all == 0) "Nada anotado" else "Listo por hoy") else if (names) x.name else if (t.left.size == 1) "Queda 1 cosa" else "Quedan ${t.left.size}")
        // Marcar algo sin ver qué es confundiría: el botón aparece junto con el nombre.
        val can = x != null && names; setViewVisibility(R.id.check, if (can) View.VISIBLE else View.GONE); if (x != null && can) { setContentDescription(R.id.check, "Marcar ${x.name}"); setOnClickPendingIntent(R.id.check, Widgets.send(c, Widgets.FLIP, x.key)) }
        setOnClickPendingIntent(android.R.id.background, Widgets.open(c, MainActivity.HABITS)) }

    /** Busca el clima en segundo plano; al llegar, los widgets se dibujan solos. */
    fun fetch(c: Context, wait: BroadcastReceiver.PendingResult? = null) { val m = Mind.get(c); if (!m.weather.ready()) { wait?.finish(); return }
        Thread { try { m.weather.days() } catch (e: Exception) { android.util.Log.w("ADA", "clima: ${e.javaClass.simpleName}") } finally { wait?.finish() } }.start() }
}

/** La tarjeta fija en la pantalla de bloqueo: un aviso silencioso con lo que sigue. Se prende a mano. */
object LockCard {
    private const val CHANNEL = "bloqueo"; private const val ID = 31; const val AWAY = "app.ada.movil.CORRERTARJETA"
    fun show(c: Context) {
        val n = c.getSystemService(NotificationManager::class.java) ?: return; val s = Store(c); val day = LocalDate.now().toEpochDay()
        if (!s.lockCard || s.lockAway == day) { n.cancel(ID); return }
        val t = Widgets.today(c, Book.get(c).habits, day); val x = t.left.firstOrNull(); if (x == null) { n.cancel(ID); return }
        n.createNotificationChannel(NotificationChannel(CHANNEL, "Tarjeta en la pantalla de bloqueo", NotificationManager.IMPORTANCE_LOW).apply { lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setShowBadge(false) })
        val count = "Hoy, ${t.done.size} de ${t.all}"; val b = Notification.Builder(c, CHANNEL).setSmallIcon(if (s.lockNames) x.icon else R.drawable.ic_ada).setColor(Tint.now.main).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setShowWhen(false).setOngoing(true).setCategory(Notification.CATEGORY_REMINDER)
            .setContentTitle(if (s.lockNames) x.name else count).setContentText(if (s.lockNames) listOf(x.about, count).filter { it.isNotEmpty() }.joinToString(" · ") else if (t.left.size == 1) "Queda 1 cosa" else "Quedan ${t.left.size} cosas").setProgress(t.all, t.done.size, false)
            .setContentIntent(Widgets.open(c, if (x.key.startsWith("h:")) MainActivity.HABITS else MainActivity.DAY)).setDeleteIntent(Widgets.send(c, AWAY, ""))
        fun act(img: Int, name: String, p: PendingIntent) = b.addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, img), name, p).build())
        if (s.lockNames) act(R.drawable.ic_check, x.button, Widgets.send(c, Widgets.FLIP, x.key)); act(R.drawable.ic_close, "Hoy no", Widgets.send(c, AWAY, ""))
        runCatching { n.notify(ID, b.build()) }
    }
}

class WeekWidget : AdaWidget()
class DateWidget : AdaWidget()
/** Los que muestran el clima lo buscan cada vez que Android los despierta. */
abstract class SkyFed : AdaWidget() { override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { super.onUpdate(c, m, ids); Boards.fetch(c, goAsync()) } }
class SkyWidget : SkyFed()
class StackWidget : SkyFed()
class LockSky : SkyFed()
class LockRing : AdaWidget()
class LockTalk : AdaWidget()
class DuetWidget : AdaWidget()
class LockDuet : AdaWidget()
class LockWeek : AdaWidget()
class LockNext : AdaWidget()
