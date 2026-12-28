package app.ada.movil

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.ada.movil.core.Habit
import app.ada.movil.core.Habits
import app.ada.movil.core.Score
import app.ada.movil.core.Tint
import java.time.LocalDate
import java.time.LocalTime

/** Lo que ADA pone en la pantalla de inicio. */
object Widgets {
    const val FLIP = "app.ada.movil.MARCAR"; const val FEEL = "app.ada.movil.ANIMO"; const val TURN = "app.ada.movil.GIRAR"; const val SKIP = "app.ada.movil.SALTAR"; const val UNDO = "app.ada.movil.DESHACER"
    class Kind(val type: Class<out AppWidgetProvider>, val name: String, val about: String, val icon: Int, /** Ancho y alto de la muestra, en dp. */ val w: Int = 170, val h: Int = 170)
    val all = listOf(
        Kind(StackWidget::class.java, "Carrusel", "Tu semana, el clima, tu ánimo y el año. Pasan solos, y con las flechas los girás vos", R.drawable.ic_cards, 350, 170),
        Kind(WeekWidget::class.java, "Mi semana", "Cuánto hiciste, en números de puntitos y barras", R.drawable.ic_flame, 350, 170),
        Kind(SkyWidget::class.java, "El clima", "Ahora, las próximas horas y los días que siguen", R.drawable.hb_sol, 350, 170),
        Kind(DateWidget::class.java, "Reloj y calendario", "La hora, con el mes y el año en puntitos", R.drawable.ic_day, 350, 170),
        Kind(BarWidget::class.java, "Atajos", "Hablar, escribir, cámara, charla nueva y hábitos", R.drawable.ic_grid),
        Kind(HabitsWidget::class.java, "Hoy", "Lo que toca ahora, bien grande, y abajo lo que sigue", R.drawable.ic_habits),
        Kind(OneWidget::class.java, "De a uno", "Lo marcás y pasa solo al siguiente", R.drawable.ic_check),
        Kind(PixelWidget::class.java, "Pixel art", "Un dibujo mío, uno animado o tus hábitos en cuadraditos", R.drawable.ic_pixel),
        Kind(MoodWidget::class.java, "Mi ánimo", "Cinco caritas para anotar cómo estás", R.drawable.ic_mood),
        Kind(OrbWidget::class.java, "Hablar", "Un toque y te escucho", R.drawable.ic_ada),
        Kind(DuetWidget::class.java, "Voz de Duet", "Un toque y vas a hablar con Duet", R.drawable.ic_mic))
    /** Los chiquitos que van debajo del reloj, en los Samsung con Android 15 o más nuevo. */
    val lock = listOf(
        Kind(LockRing::class.java, "Hoy", "Un anillo con lo que hiciste", R.drawable.ic_habits, 68, 68),
        Kind(LockSky::class.java, "Clima", "La temperatura de ahora", R.drawable.hb_sol, 68, 68),
        Kind(LockTalk::class.java, "Hablar", "Un toque y te escucho", R.drawable.ic_mic, 68, 68),
        Kind(LockDuet::class.java, "Duet", "Un toque y vas a hablar con Duet", R.drawable.ic_mic, 68, 68),
        Kind(LockWeek::class.java, "Semana", "El porcentaje y las siete barras", R.drawable.ic_flame, 154, 68),
        Kind(LockNext::class.java, "Lo que sigue", "Lo próximo de hoy, con su botón", R.drawable.ic_check, 154, 68))

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    internal fun open(c: Context, action: String, id: String = "") = PendingIntent.getActivity(c, 100, Intent(c, MainActivity::class.java).setAction(action).setData(android.net.Uri.parse("ada:$id")).putExtra("id", id), FLAGS)
    /**
     * Las tarjetas de un carrusel. Desde Android 12 se pasan con el dedo, para arriba y para abajo: de costado no se puede,
     * porque ese gesto lo usa la pantalla de inicio para cambiar de página. En los anteriores pasan solas.
     * Adentro de un carrusel el toque lo arma Android, juntando el pedido común con lo de cada tarjeta.
     */
    internal fun RemoteViews.film(c: Context, cards: List<Card>) { removeAllViews(R.id.film); cards.forEach { k -> addView(R.id.film, k.view.apply { setOnClickPendingIntent(k.tap, open(c, k.action, k.id)) }) } }
    internal fun RemoteViews.deck(c: Context, cards: List<Card>) {
        if (Build.VERSION.SDK_INT < 31) { removeAllViews(R.id.film); cards.forEach { k -> addView(R.id.film, k.view.apply { setOnClickPendingIntent(k.tap, open(c, k.action, k.id)) }) }; return }
        setPendingIntentTemplate(R.id.film, PendingIntent.getActivity(c, 103, Intent(c, MainActivity::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        setRemoteAdapter(R.id.film, RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1).apply { cards.forEachIndexed { i, k -> addItem(i.toLong(), k.view.apply { setOnClickFillInIntent(k.tap, Intent(k.action).setData(android.net.Uri.parse("ada:${k.id}")).putExtra("id", k.id)) }) } }.build())
    }
    /** [tap]: la parte que se toca, y qué abre. */
    internal class Card(val view: RemoteViews, val tap: Int, val action: String, val id: String = "")
    internal fun send(c: Context, action: String, id: String, level: Int = 0) = PendingIntent.getBroadcast(c, 101, Intent(c, HabitReceiver::class.java).setAction(action).setData(android.net.Uri.parse("ada:$id/$level")).putExtra("id", id).putExtra("level", level), FLAGS)
    /** Habla sin abrir la app. Sin permiso de micrófono, la abre para pedirlo. */
    internal fun talk(c: Context) = if (c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) PendingIntent.getForegroundService(c, 102, Intent(c, AdaService::class.java).setAction(AdaService.LISTEN), FLAGS) else open(c, "app.ada.movil.HABLAR")

    internal fun paint(w: Int, h: Int, f: (Canvas) -> Unit) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { f(Canvas(it)) }
    internal fun RemoteViews.back(a: Int = Tint.now.deep, b: Int = Tint.now.main) = setImageViewBitmap(R.id.back, paint(320, 200) { k -> Mesh(0f, 0xFF17111F.toInt(), 0x46, { a }, { b }).apply { setBounds(0, 0, 320, 200) }.draw(k) })
    private fun RemoteViews.icon(id: Int, img: Int, color: Int) { setImageViewResource(id, img); setInt(id, "setColorFilter", color) }

    fun orb(c: Context) = RemoteViews(c.packageName, R.layout.w_orb).apply { setImageViewBitmap(R.id.orb, Look.orb(220)); setOnClickPendingIntent(R.id.orb, talk(c)) }

    /** El ícono de Duet con un micrófono al lado. */
    fun duet(c: Context) = RemoteViews(c.packageName, R.layout.w_orb).apply { setImageViewBitmap(R.id.orb, paint(240, 240) { k -> val f = DuetVoice.face(c, 200); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); k.drawBitmap(f, 12f, 12f, p); p.color = 0xFF15111B.toInt(); k.drawCircle(188f, 188f, 48f, p); p.color = -1; k.drawCircle(188f, 188f, 42f, p); Charts.icon(k, c, R.drawable.ic_mic, 162f, 162f, 52f, 0xFF15111B.toInt()) })
        setContentDescription(R.id.orb, "Hablar con Duet"); setOnClickPendingIntent(R.id.orb, DuetVoice.tap(c)) }

    /** Gira un carrusel a mano. Al tocar, la cuenta para pasar solo arranca de nuevo. */
    fun turn(c: Context, widget: Int, next: Boolean) { val m = AppWidgetManager.getInstance(c); val s = Boards.size(m, widget, 170, 170); val k = m.getAppWidgetInfo(widget)?.provider?.className
        val v = RemoteViews(c.packageName, if (k == DateWidget::class.java.name) Boards.dated(s) else R.layout.w_stack); if (next) v.showNext(R.id.film) else v.showPrevious(R.id.film); m.partiallyUpdateAppWidget(widget, v) }

    class Key(val id: String, val label: String, val about: String, val img: Int, val action: String)
    /** Los botones que pueden ir en el widget de atajos: entran cuatro. */
    val keys = listOf(Key("escribir", "Escribir", "Escribirle a ADA", R.drawable.ic_edit, "app.ada.movil.ESCRIBIR"), Key("camara", "Cámara", "Mostrarle una foto", R.drawable.ic_camera, "app.ada.movil.CAMARA"), Key("nueva", "Charla nueva", "Charla nueva", R.drawable.ic_new, "app.ada.movil.NUEVO"), Key("habitos", "Hábitos", "Mis hábitos", R.drawable.ic_habits, MainActivity.HABITS),
        Key("dia", "Mi día", "Mi día", R.drawable.ic_day, MainActivity.DAY), Key("tareas", "Tareas", "Mis tareas", R.drawable.ic_tasks, MainActivity.TASKS), Key("auto", "Modo auto", "Modo auto", R.drawable.ic_car, MainActivity.CAR), Key("respirar", "Respirar", "Respirar", R.drawable.ic_heart, MainActivity.BREATHE))
    fun chosen(c: Context): List<Key> { val l = Store(c).barKeys.mapNotNull { id -> keys.firstOrNull { it.id == id } }; return (l + keys.filter { it !in l }).take(4) }

    /** Frases de ejemplo: se ven en «Todo a mano» y van pasando en el widget de atajos. Tocarlas las manda. */
    val phrases = listOf("¿Cómo viene mi día?", "Poné música tranquila", "Recordame en una hora tomar agua", "¿Qué tiempo hace?", "Contame algo que no sepa", "¿Cómo voy con mis hábitos?", "Haceme un gatito en pixel art", "Respiremos un rato")
    fun bar(c: Context, high: Int = 0) = RemoteViews(c.packageName, R.layout.w_bar).apply {
        setViewVisibility(R.id.film, if (high >= 104) View.VISIBLE else View.GONE)
        if (high >= 104) deck(c, phrases.mapIndexed { i, x -> Card(RemoteViews(c.packageName, R.layout.w_say).apply { setTextViewText(R.id.name, "«$x»"); setContentDescription(R.id.name, "Decirle a ADA: $x") }, R.id.name, MainActivity.PHRASE, "$i") })
        back(); setImageViewBitmap(R.id.orb, Look.orb(180)); setOnClickPendingIntent(R.id.orb, talk(c))
        listOf(R.id.write, R.id.camera, R.id.fresh, R.id.habits).zip(chosen(c)).forEachIndexed { i, (id, b) -> icon(id, b.img, Tint.now.main); setContentDescription(id, b.about); setOnClickPendingIntent(id, open(c, b.action)) }
    }

    // ---- Lo que toca, de a uno ----

    /** Algo para hacer hoy: un hábito o un recordatorio. [key] dice cuál: «h:» o «r:» y su código. */
    class Step(val key: String, val name: String, val about: String, val icon: Int, val minute: Int, val button: String = "Listo")
    class Today(val left: List<Step>, val done: List<Step>) { val all get() = left.size + done.size }

    private fun step(b: Habits, h: Habit, day: Long): Step { val s = b.stats(h); val n = b.times(h.id, day)
        return Step("h:${h.id}", h.name, if (h.goal > 1) "$n de ${h.goal}" else h.cue.ifBlank { if (s.streak > 1) Habits.span(s) else "" }.replaceFirstChar { it.uppercase() }, Look.icon(h.icon), if (h.at >= 0) h.at else 1441, if (h.goal > 1) "Sumar 1" else "Listo") }
    /** Los hábitos y los recordatorios de hoy, por hora; lo que no tiene hora, al final. */
    fun today(c: Context, b: Habits, day: Long = LocalDate.now().toEpochDay()): Today {
        val start = LocalDate.ofEpochDay(day).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - 1; val ready = Store(c).ready(day)
        val plans = Shelf.get(c).desk.allPlans.filter { !it.routine }.mapNotNull { p -> val at = p.next(start)?.takeIf { it < start + 1 + 86_400_000L } ?: return@mapNotNull null; val t = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()); p to Step("r:${p.id}", p.name, "A las ${Agenda.hour(at)}", R.drawable.ic_day, t.hour * 60 + t.minute) }
        val (past, next) = plans.partition { it.first.id in ready }; val (done, left) = b.due(day).partition { b.done(it, day) }
        return Today((left.map { step(b, it, day) } + next.map { it.second }).sortedBy { it.minute }, done.map { step(b, it, day) } + past.map { it.second })
    }
    /** Marca o desmarca. Devuelve si quedó marcado algo. */
    fun flip(c: Context, key: String) {
        val day = LocalDate.now().toEpochDay(); val s = Store(c); val id = key.substringAfter(':')
        if (key.startsWith("r:")) { val was = id in s.ready(day); s.ready(day, if (was) s.ready(day) - id else s.ready(day) + id); if (was) s.marked(day, "") else { s.marked(day, key); Bell.dismiss(c, id); Shelf.get(c).run { desk.plan(id)?.let { did("Listo: ${it.name}") } } }; refresh(c); return }
        val b = Book.get(c); val h = b.habits.get(id) ?: return
        // Tocar uno ya hecho lo desmarca: es fácil tocar sin querer.
        if (b.habits.done(h, day)) { b.change { undo(id, day) }; s.marked(day, "") } else { s.marked(day, "h:$id"); b.check(h) }
        refresh(c)
    }
    /** Saca lo último que se marcó: si era de varias veces, una sola. */
    fun back(c: Context) { val day = LocalDate.now().toEpochDay(); val s = Store(c); val key = s.marked(day); val id = key.substringAfter(':'); s.marked(day, "")
        if (key.startsWith("r:")) s.ready(day, s.ready(day) - id) else if (key.startsWith("h:")) Book.get(c).change { val n = times(id, day); if (n > 0) { undo(id, day); if (n > 1) check(id, day, times = n - 1) } }
        refresh(c) }
    /** Deja para después lo que se está viendo en ese widget. */
    fun skip(c: Context, widget: Int) { val m = AppWidgetManager.getInstance(c); val s = Store(c); val p = s.step(widget).split(';'); if (p.size < 3) return
        s.step(widget, "${p[0]};${p[1]};" + (p[2].split(',').filter { it.isNotEmpty() } + p[1]).distinct().joinToString(","))
        m.getAppWidgetInfo(widget)?.provider?.className?.let { n -> all.firstOrNull { it.type.name == n } }?.let { draw(c, it.type, widget) } }

    private val drawn = java.util.concurrent.ConcurrentHashMap<Int, Pair<String, Long>>()
    /**
     * Pone la tarjeta que toca. Hay dos lugares: si cambió, la nueva va en el otro y se corre de costado;
     * si es la misma, se actualiza sin moverse. Devuelve cuál se ve, o null si está todo hecho.
     */
    private fun RemoteViews.flow(c: Context, t: Today, widget: Int, layout: Int, only: Step? = null): Step? {
        val s = Store(c); val p = s.step(widget).split(';'); val slot = p.getOrNull(0)?.toIntOrNull() ?: 0; val was = p.getOrNull(1).orEmpty(); var skipped = p.getOrNull(2).orEmpty().split(',').filter { k -> t.left.any { it.key == k } }
        val now = only ?: t.left.firstOrNull { it.key == was && was !in skipped } ?: t.left.firstOrNull { it.key !in skipped } ?: t.left.firstOrNull().also { skipped = emptyList() }
        val key = now?.key ?: "fin"; val card = card(c, t, now, widget, layout, only != null); val slots = intArrayOf(R.id.slot_a, R.id.slot_b)
        if (widget > 0 && was.isNotEmpty() && was != key) { val to = 1 - slot; removeAllViews(slots[to]); addView(slots[to], card); setDisplayedChild(R.id.flip, to); s.step(widget, "$to;$key;${skipped.joinToString(",")}") }
        else { slots.forEach { removeAllViews(it); addView(it, card) }; if (widget > 0) s.step(widget, "$slot;$key;${skipped.joinToString(",")}") }
        return now
    }
    private fun card(c: Context, t: Today, x: Step?, widget: Int, layout: Int, only: Boolean) = RemoteViews(c.packageName, layout).apply {
        val empty = t.all == 0; val done = x != null && t.done.any { it.key == x.key }; val main = Tint.now.main
        icon(R.id.icon, x?.icon ?: if (empty) R.drawable.ic_habits else R.drawable.ic_check, 0xFF1D0A22.toInt()); setImageViewBitmap(R.id.dot, paint(120, 120) { k -> val p = android.graphics.Paint(1); p.color = main; k.drawCircle(60f, 60f, 60f, p) })
        setTextViewText(R.id.name, x?.name ?: if (empty) "Nada para hoy" else "Listo por hoy")
        val about = x?.about ?: if (empty) "Sumá un hábito o un recordatorio" else if (t.all == 1) "Hiciste lo único que tenías" else "Hiciste las ${t.all} cosas"; setTextViewText(R.id.about, about); setViewVisibility(R.id.about, if (about.isEmpty() || layout == R.layout.w_step && (x?.name?.length ?: 0) > 17) View.GONE else View.VISIBLE)
        setTextViewText(R.id.button, if (x == null) (if (empty) "Sumar" else "Ver") else if (done) "✓ Hecho" else x.button); setInt(R.id.button, "setBackgroundResource", if (done) R.drawable.w_done else R.drawable.w_pill); setTextColor(R.id.button, if (done) main else 0xFF1D0A22.toInt())
        setContentDescription(R.id.button, if (x == null) (if (empty) "Sumar un hábito" else "Ver mis hábitos") else if (done) "Desmarcar ${x.name}" else "${x.button}: ${x.name}")
        val see = if (x == null) open(c, MainActivity.HABITS) else if (x.key.startsWith("h:")) open(c, MainActivity.HABITS, x.key.drop(2)) else open(c, MainActivity.DAY); setOnClickPendingIntent(R.id.body, see); setOnClickPendingIntent(R.id.button, if (x == null) see else send(c, FLIP, x.key))
        val more = x != null && !only && t.left.size > 1; setViewVisibility(R.id.skip, if (more) View.VISIBLE else View.GONE); icon(R.id.skip, R.drawable.ic_next, 0xFFFAF4FC.toInt()); setOnClickPendingIntent(R.id.skip, send(c, SKIP, "$widget"))
        if (layout == R.layout.w_step) { setTextViewText(R.id.count, if (empty || only) "" else "${t.done.size} de ${t.all}"); undo(c) }
    }
    /** La flechita para deshacer, mientras haya algo marcado hoy. */
    private fun RemoteViews.undo(c: Context) { setViewVisibility(R.id.undo, if (Store(c).marked(LocalDate.now().toEpochDay()).isEmpty()) View.GONE else View.VISIBLE); icon(R.id.undo, R.drawable.ic_undo, 0xFFFAF4FC.toInt()); setOnClickPendingIntent(R.id.undo, send(c, UNDO, "")) }

    fun one(c: Context, b: Habits, id: String, widget: Int = 0, t: Today = today(c, b)) = RemoteViews(c.packageName, R.layout.w_flow).apply {
        back(); val day = LocalDate.now().toEpochDay(); flow(c, t, widget, R.layout.w_step, id.takeIf { it.startsWith(FIXED) }?.let { b.get(it.removePrefix(FIXED)) }?.let { step(b, it, day) })
    }
    /** Un widget de un solo hábito, que no pasa a otro. */
    const val FIXED = "fijo:"

    fun habits(c: Context, b: Habits, rows: Int, widget: Int = 0, t: Today = today(c, b)) = RemoteViews(c.packageName, R.layout.w_habits).apply {
        back(); setImageViewBitmap(R.id.ring, Look.ring(120, if (t.all == 0) 0f else t.done.size / t.all.toFloat(), Tint.now.glow)); setOnClickPendingIntent(R.id.head, open(c, MainActivity.HABITS)); setOnClickPendingIntent(R.id.orb, talk(c)); setImageViewBitmap(R.id.orb, Look.orb(120))
        setTextViewText(R.id.title, if (t.all == 0) "Hoy" else "Hoy, ${t.done.size} de ${t.all}"); undo(c)
        val now = flow(c, t, widget, R.layout.w_wide); removeAllViews(R.id.rows)
        // Primero lo que falta, después lo hecho, por si hay que desmarcar.
        val list = t.left.filter { it.key != now?.key } + t.done; val shown = if (list.size > rows) list.take(rows) else list
        shown.forEach { x -> addView(R.id.rows, row(c, x, x in t.done)) }
        val more = list.size - shown.size; setTextViewText(R.id.more, if (more == 1) "Y 1 más" else "Y $more más"); setViewVisibility(R.id.more, if (more > 0 && rows > 0) View.VISIBLE else View.GONE); setOnClickPendingIntent(R.id.more, open(c, MainActivity.HABITS))
    }
    private fun row(c: Context, x: Step, done: Boolean) = RemoteViews(c.packageName, R.layout.w_row).apply {
        val main = Tint.now.main; icon(R.id.icon, x.icon, main); setTextViewText(R.id.name, x.name); setTextColor(R.id.name, if (done) 0xFFD8CCE2.toInt() else 0xFFFAF4FC.toInt())
        val about = if (x.key.startsWith("r:") || x.button != "Listo") x.about else ""; setTextViewText(R.id.about, about); setViewVisibility(R.id.about, if (about.isEmpty()) View.GONE else View.VISIBLE)
        icon(R.id.check, R.drawable.ic_check, if (done) 0xFF1D0A22.toInt() else 0); setImageViewBitmap(R.id.dot, paint(102, 102) { k -> val p = android.graphics.Paint(1); p.color = main; if (!done) { p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 6f }; k.drawCircle(51f, 51f, if (done) 51f else 46f, p) })
        setContentDescription(R.id.check, (if (done) "Desmarcar " else "Marcar ") + x.name); setOnClickPendingIntent(R.id.hit, send(c, FLIP, x.key)); setOnClickPendingIntent(R.id.name, if (x.key.startsWith("h:")) open(c, MainActivity.HABITS, x.key.drop(2)) else open(c, MainActivity.DAY))
    }

    /** Un dibujo, quieto o en movimiento. Android lo frena solo con la pantalla apagada. */
    fun pixel(c: Context, id: String) = RemoteViews(c.packageName, R.layout.w_pixel).apply {
        val g = Gallery(c); val a = g.get(id) ?: g.get("latido")!!; val moves = a.frames.size > 1
        setInt(R.id.back, "setBackgroundColor", a.back); setContentDescription(R.id.still, a.name); setViewVisibility(R.id.still, if (moves) View.GONE else View.VISIBLE); setViewVisibility(R.id.film, if (moves) View.VISIBLE else View.GONE); removeAllViews(R.id.film)
        if (moves) a.frames.indices.forEach { i -> addView(R.id.film, RemoteViews(c.packageName, R.layout.w_frame).apply { setImageViewBitmap(R.id.still, Pixels.draw(a, 300, i)) }) } else setImageViewBitmap(R.id.still, Pixels.draw(a, 560))
        setOnClickPendingIntent(android.R.id.background, open(c, MainActivity.ART))
    }

    private val FACES = intArrayOf(R.id.f1, R.id.f2, R.id.f3, R.id.f4, R.id.f5)
    fun mood(c: Context, b: Habits, w: Int = 0, high: Int = 0) = RemoteViews(c.packageName, R.layout.w_mood).apply {
        // Con lugar, abajo va la curva de dos semanas.
        val l = Score.moods(b, LocalDate.now().toEpochDay(), 14); val curve = high >= 120 && w > 0 && l.count { it != null } > 1; setViewVisibility(R.id.art, if (curve) View.VISIBLE else View.GONE)
        if (curve) { val tall = (high - 90).coerceIn(30, 160); setImageViewBitmap(R.id.art, paint(w * 2, tall * 2) { k -> Charts.curve(k, 12f, 14f, w * 2f - 74, tall * 2f - 20, l, 1f, 5f) }); setOnClickPendingIntent(R.id.art, open(c, "app.ada.movil.VERANIMO")) }
        val last = b.feelings.lastOrNull { it.day == LocalDate.now().toEpochDay() }; back(); setTextViewText(R.id.title, if (last == null) "¿Cómo estás?" else "Hoy: ${Habits.MOODS[last.level - 1].lowercase()}"); setOnClickPendingIntent(R.id.title, open(c, "app.ada.movil.VERANIMO"))
        FACES.forEachIndexed { i, id -> val n = i + 1; val on = last == null || last.level == n; setImageViewBitmap(id, paint(120, 120) { k -> Look.face(k, 60f, 60f, 54f, n, if (on) Look.MOODS[i] else Tint.alpha(Look.MOODS[i], 0x55)) }); setContentDescription(id, Habits.MOODS[i]); setOnClickPendingIntent(id, send(c, FEEL, "", n)) }
    }

    fun ids(c: Context, k: Class<*>): IntArray = AppWidgetManager.getInstance(c)?.getAppWidgetIds(ComponentName(c, k)) ?: IntArray(0)
    fun draw(c: Context, k: Class<*>, id: Int) {
        val m = AppWidgetManager.getInstance(c); val b = Book.get(c).habits
        // Un widget que falla deja un cartel de error feo: mejor anotarlo y dejar lo que había.
        try {
            val steps = k == OneWidget::class.java || k == HabitsWidget::class.java; val s = Store(c); val t = if (steps) today(c, b) else null; val size = Boards.size(m, id, 0, 0); val high = size.h; val big = Boards.size(m, id, 170, 170)
            // Un mismo toque avisa varias veces: repetir el dibujo cortaría el pase de una tarjeta a la otra.
            if (t != null) { val sign = listOf(t.left, t.done).joinToString("#") { l -> l.joinToString("|") { it.key + it.name + it.about } } + s.step(id).substringAfterLast(';') + s.widget(id) + high + Tint.now.id + s.marked(LocalDate.now().toEpochDay()); val at = android.os.SystemClock.elapsedRealtime(); val old = drawn[id]; if (old != null && old.first == sign && at - old.second < 1500) return; drawn[id] = sign to at }
            m.updateAppWidget(id, when (k) { OrbWidget::class.java -> orb(c); DuetWidget::class.java -> duet(c); LockDuet::class.java -> Boards.lockDuet(c); BarWidget::class.java -> bar(c, high); MoodWidget::class.java -> mood(c, b, size.w, high); PixelWidget::class.java -> pixel(c, s.widget(id).ifEmpty { s.artShown }); WeekWidget::class.java -> Boards.week(c, b, big); SkyWidget::class.java -> Boards.sky(c, big); StackWidget::class.java -> Boards.stack(c, b, big, id); DateWidget::class.java -> Boards.date(c, big, id)
                LockRing::class.java -> Boards.lockRing(c, today(c, b)); LockSky::class.java -> Boards.lockSky(c); LockTalk::class.java -> Boards.lockTalk(c); LockWeek::class.java -> Boards.lockWeek(c, b); LockNext::class.java -> Boards.lockNext(c, today(c, b)); OneWidget::class.java -> one(c, b, s.widget(id), id, t!!); else -> habits(c, b, rows(high), id, t!!) })
        } catch (e: Exception) { Log.w("ADA", "widget", e); Report.note(app.ada.movil.core.Faults.OTHER, "No pude dibujar un widget", e) }
    }
    /** Cuántas filas entran debajo de la tarjeta, en ese alto en dp. */
    fun rows(high: Int) = if (high <= 0) 1 else ((high - 162) / 48).coerceIn(0, 8)
    fun refresh(c: Context) { runCatching { (all + lock).forEach { k -> ids(c, k.type).forEach { draw(c, k.type, it) } } }; runCatching { LockCard.show(c) } }
    /** Llegó un pronóstico nuevo. */
    fun sky(c: Context) { runCatching { listOf(SkyWidget::class.java, StackWidget::class.java, LockSky::class.java).forEach { k -> ids(c, k).forEach { draw(c, k, it) } } } }
    /** Cómo se ve cada uno, con lo de la persona. */
    fun sample(c: Context, k: Kind, b: Habits): RemoteViews { val s = Boards.Size(k.w, k.h); return when (k.type) { OrbWidget::class.java -> orb(c); DuetWidget::class.java -> duet(c); LockDuet::class.java -> Boards.lockDuet(c); BarWidget::class.java -> bar(c, 0); MoodWidget::class.java -> mood(c, Habits()); PixelWidget::class.java -> pixel(c, "latido"); OneWidget::class.java -> one(c, b, ""); HabitsWidget::class.java -> habits(c, b, 2)
        WeekWidget::class.java -> Boards.week(c, b, s); SkyWidget::class.java -> Boards.sky(c, s); StackWidget::class.java -> Boards.stack(c, b, s); DateWidget::class.java -> Boards.date(c, s); LockRing::class.java -> Boards.lockRing(c, today(c, b)); LockSky::class.java -> Boards.lockSky(c); LockTalk::class.java -> Boards.lockTalk(c); LockWeek::class.java -> Boards.lockWeek(c, b); else -> Boards.lockNext(c, today(c, b)) } }

    /** Las muestras del selector, con lo suyo. Android deja cambiarlas muy pocas veces por hora. */
    fun samples(c: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val m = AppWidgetManager.getInstance(c); val b = Book.get(c).habits.takeIf { it.all.isNotEmpty() } ?: sample()
        for ((l, where) in listOf(all to AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, lock to AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD)) l.forEach { k -> runCatching { m.setWidgetPreview(ComponentName(c, k.type), where, sample(c, k, b)) }.onFailure { Log.w("ADA", "muestra", it) } }
    }
    internal fun sample() = Habits().apply { val t = LocalDate.now().toEpochDay(); Habits.STARTERS.take(3).forEachIndexed { i, h -> val x = h.copy(id = "m$i", born = t - 80); put(x); for (d in 0..80) if ((d * 7 + i * 3) % 5 != 0 && !(d == 0 && i > 0)) check(x.id, t - d, 540, x.goal) } }

    /** Le pide a la pantalla de inicio que lo agregue. */
    fun pin(c: Context, k: Kind): Boolean = AppWidgetManager.getInstance(c).run { isRequestPinAppWidgetSupported && requestPinAppWidget(ComponentName(c, k.type), null, null) }
    fun feel(c: Context, level: Int) { if (level in 1..5) { val t = LocalTime.now(); Book.get(c).change { feel(level, minute = t.hour * 60 + t.minute) } } }
}

abstract class AdaWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Mind.get(c); ids.forEach { Widgets.draw(c, javaClass, it) }; Reminders.schedule(c) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) { Mind.get(c); Widgets.draw(c, javaClass, id) }
    override fun onDeleted(c: Context, ids: IntArray) { val s = Store(c); ids.forEach { s.widget(it, null); s.step(it, null) } }
}
class OrbWidget : AdaWidget()
class BarWidget : AdaWidget()
class HabitsWidget : AdaWidget()
class OneWidget : AdaWidget()
class PixelWidget : AdaWidget()
class MoodWidget : AdaWidget()

/** Elegir qué muestra el widget. */
class PickActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0); setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == 0) { finish(); return }
        Mind.get(this); val art = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className == PixelWidget::class.java.name; val kind: Class<*> = if (art) PixelWidget::class.java else OneWidget::class.java
        fun done(h: String) { Store(this).widget(id, h); Widgets.draw(this, kind, id); setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)); finish() }
        val list = if (art) Gallery(this).run { all().take(40).mapNotNull { a -> get(a)?.let { it.name to a } } } else listOf("Lo que toca, y cambia solo" to "") + Book.get(this).habits.all.map { "Siempre: ${it.name}" to Widgets.FIXED + it.id }
        if (list.size < 2) { done(""); return }
        Popup(this).setTitle(if (art) "¿Qué dibujo pongo?" else "¿Qué muestro?").setItems(list.map { it.first }.toTypedArray()) { _, i -> done(list[i].second) }.setOnCancelListener { finish() }.show()
    }
}
