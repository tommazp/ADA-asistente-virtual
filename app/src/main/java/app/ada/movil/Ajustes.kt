package app.ada.movil

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.ada.movil.core.*
import app.ada.movil.core.llm.Msg
import app.ada.movil.core.llm.Summary
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---- Secciones que se pliegan y buscador ----

/** Qué secciones de Ajustes están abiertas y hasta dónde se había bajado. */
internal object Folded { val open = HashSet<String>(); var y = 0; var find = "" }
internal const val FOLD = "seccion"

/** Abre Ajustes con una sección desplegada. */
internal fun MainActivity.settingsAt(section: String) { Folded.open += section; Folded.find = ""; open("ajustes"); root.post { root.findViewWithTag<View>("$FOLD:$section")?.let { v -> (v.parent.parent as? ScrollView)?.smoothScrollTo(0, v.top) } } }

/** Agrupa lo que hay entre título y título, y suma un buscador arriba. */
internal fun MainActivity.fold(body: LinearLayout, scroll: ScrollView) {
    class Group(val title: TextView, val items: ArrayList<View> = ArrayList())
    val groups = ArrayList<Group>()
    for (i in 0 until body.childCount) { val v = body.getChildAt(i); if (v.tag == FOLD && v is TextView) groups += Group(v) else groups.lastOrNull()?.items?.add(v) }
    fun words(v: View): String = if (v is TextView) "${v.text} ${v.hint ?: ""}" else if (v is android.view.ViewGroup) (0 until v.childCount).joinToString(" ") { words(v.getChildAt(it)) } else ""
    val text = groups.map { g -> Wake.plain(g.title.text.toString() + " " + g.items.joinToString(" ") { words(it) }) }
    val none = label("No encontré ningún ajuste con eso.", 16f, soft).apply { visibility = View.GONE }
    fun draw() { val q = Wake.plain(Folded.find).trim().split(' ').filter { it.isNotEmpty() }; var any = false
        groups.forEachIndexed { i, g -> val hit = q.isEmpty() || q.all { it in text[i] }; any = any || hit; val name = g.title.text.toString(); val on = name in Folded.open || q.isNotEmpty() && hit
            g.title.visibility = if (hit) View.VISIBLE else View.GONE; g.items.forEach { it.visibility = if (hit && on) View.VISIBLE else View.GONE }
            g.title.contentDescription = "$name. ${if (on) "Plegar" else "Desplegar"}"; g.title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (on) R.drawable.ic_less else R.drawable.ic_more, 0) }
        none.visibility = if (any) View.GONE else View.VISIBLE }
    groups.forEach { g -> val name = g.title.text.toString(); g.title.apply { tag = "$FOLD:$name"; gravity = Gravity.CENTER_VERTICAL; minHeight = dp(56); setPadding(dp(16), 0, dp(16), 0); background = ripple(round(panel, 18)); compoundDrawableTintList = ColorStateList.valueOf(soft); textSize = 18f; (layoutParams as LinearLayout.LayoutParams).apply { topMargin = dp(10); bottomMargin = dp(4) }
        setOnClickListener { if (!Folded.open.remove(name)) Folded.open += name; draw() } } }
    val find = field("Buscar un ajuste", Folded.find).apply { contentDescription = "Buscar un ajuste" }; body.addView(find, 0, params().apply { bottomMargin = dp(6) }); body.addView(none, 1, params(v = 10))
    typing(find) { Folded.find = it; draw() }; draw()
    scroll.setOnScrollChangeListener { _, _, y, _, _ -> if (scroll.isLaidOut) Folded.y = y }; val y = Folded.y; if (y > 0) scroll.post { scroll.scrollTo(0, y) }
}

internal fun MainActivity.choice(body: LinearLayout, title: String, base: Int, now: Int, options: List<String>, f: (Int) -> Unit) {
    if (title.isNotEmpty()) body.addView(label(title, 16f, cream), params(v = 10)); val g = android.widget.RadioGroup(this)
    options.forEachIndexed { i, t -> g.addView(android.widget.RadioButton(this).apply { id = base + i; text = t; textSize = 16f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(48); isChecked = i == now }) }
    g.setOnCheckedChangeListener { _, i -> f(i - base) }; body.addView(g)
}

// ---- Lo nuevo de Ajustes ----

internal fun MainActivity.dayOptions(body: LinearLayout) {
    fun time(at: Int, f: (Int) -> Unit) = TimePickerDialog(this, { _, a, b -> f(a * 60 + b); Reminders.schedule(this); keep(); open("ajustes") }, at / 60, at % 60, true).show()
    body.section("Mi día y el silencio")
    body.toggle("Horas de silencio", "En esas horas no te hablo por mi cuenta: solo te dejo el aviso escrito. Si me llamás, te contesto igual.", store.silent) { store.silent = it; Reminders.schedule(this); keep(); open("ajustes") }
    if (store.silent) {
        body.addView(entry("Desde", Habits.clock(store.silentFrom)) { time(store.silentFrom) { store.silentFrom = it } }); body.addView(entry("Hasta", Habits.clock(store.silentTo)) { time(store.silentTo) { store.silentTo = it } })
        body.toggle("Resumen al terminar el silencio", "Lo que tenés con hora, lo que te necesita, una sola sugerencia y el clima.", store.morning) { store.morning = it; Reminders.schedule(this) }
    }
    body.toggle("Decir los recordatorios en voz alta", "Si estás cerca y el celular no está en silencio. Apagada, te llega solo el aviso.", store.reminderVoice) { store.reminderVoice = it }
    if (Agenda.allowed(this)) { body.toggle("Leer mi calendario", "Solo lo leo, para contarte el día y avisarte antes de cada cosa. No cambio nada.", true) { store.calendar = it; Reminders.schedule(this); keep(); open("ajustes") }
        val m = listOf(0, 10, 30, 60); choice(body, "Avisarme antes de un evento", 600, m.indexOf(store.calendarBefore), listOf("No avisarme", "10 minutos", "30 minutos", "Una hora")) { store.calendarBefore = m[it]; Reminders.schedule(this) }
    } else body.step("Leer mi calendario", "Solo lo leo, para contarte el día y avisarte antes de cada cosa.", false) { keep(); askCalendar() }
    body.addView(entry("Ciudad para el clima", store.city.substringBefore('|').substringBefore(',').ifEmpty { "Elegir" }) { askCity { keep(); open("ajustes") } })
    if (store.city.isNotEmpty()) body.addView(line("Dejar de ver el clima") { store.city = ""; keep(); open("ajustes") }.apply { setTextColor(sky) })
    body.addView(label("El clima sale de Open-Meteo, que es gratis y no pide clave. Solo le llega la ciudad.", 14f, soft), params(v = 4))
}

internal fun MainActivity.looks(body: LinearLayout) {
    val sizes = listOf(90, 100, 115, 130); choice(body, "Tamaño de la letra", 620, sizes.indexOf(store.letters).coerceAtLeast(1), listOf("Chica", "Normal", "Grande", "Muy grande")) { store.letters = sizes[it]; keep(); recreate() }
}
internal fun MainActivity.talk(body: LinearLayout) = choice(body, "Qué tan largas son mis respuestas", 640, store.length + 1, listOf("Cortas, al grano", "Normales", "Con más detalle")) { store.length = it - 1 }

/** El puente con Duet y los avisos de otras apps. */
internal fun MainActivity.bridge(body: LinearLayout) {
    if (!mind.sync.signedIn()) body.addView(label("Para que Duet y yo nos dejemos mensajes hace falta tu Supabase: activá la copia en la nube, entrá con tu cuenta y corré el SQL. Mientras tanto te dejo el mensaje escrito en la app de Duet y tocás enviar vos.", 14f, soft), params(v = 4)).also { body.addView(button("Ver los pasos", false) { keep(); store.cloudOn = true; settingsAt("Copia en la nube") }, params(v = 6)) }
    else { body.toggle("Puente con Duet", "Leo cada diez minutos lo que te dejó y le dejo lo que me digas, siempre después de leértelo y de que me digas que sí. No toco nada en su app.", store.duet) { store.duet = it; keep(); open("ajustes") }
        if (store.duet) { body.addView(label(mind.post.trouble.ifEmpty { "Funcionando." }, 14f, if (mind.post.trouble.isEmpty()) soft else bad), params(v = 2)); if (mind.post.trouble.isNotEmpty()) body.addView(button("Probar de nuevo", false) { mind.post.retry(); toast("Probando…"); root.postDelayed({ if (screen == "ajustes") open("ajustes") }, 4000) }, params(v = 6)) } }
}
internal fun MainActivity.heard(body: LinearLayout) { if (!Notices.enabled(this)) return
    body.addView(entry("Qué me perdí", store.heardApps.size.let { if (it == 0) "Elegir apps" else if (it == 1) "1 app" else "$it apps" }) { keep(); Thread {
        val l = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.filter { it.first != packageName && it.first != To.DUET.pkg }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        runOnUiThread { panel("¿De qué apps te cuento?") { addView(label("Guardo sus avisos solo en la memoria, hasta que los sacás o apagás el teléfono. Te los leo cuando preguntás «¿qué me perdí?».", 14f, soft), params(h = 12, v = 4))
            l.forEach { (p, n) -> addView(CheckBox(this@heard).apply { text = n; textSize = 17f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(52); isChecked = p in store.heardApps; setOnCheckedChangeListener { _, on -> store.heardApps = if (on) store.heardApps + p else store.heardApps - p } }, params(h = 8)) } } } }.start() }) }

internal fun MainActivity.health(body: LinearLayout) { if (!Health.can()) return
    body.toggle("Marcar solos los que se miden", "Leo los pasos y las horas de sueño de Health Connect, solo el total del día, para marcar los hábitos que ates a eso. No los guardo ni los mando.", store.healthOn && Health.allowed(this)) { store.healthOn = it; if (it && !Health.allowed(this)) requestPermissions(Health.PERMISSIONS, 8) else if (it) Health.pull(this) } }

// ---- La copia en un archivo ----

internal fun MainActivity.backup(body: LinearLayout) {
    Fresh.section(this, body)
    body.section("Copia en un archivo")
    body.addView(label("Charlas, recuerdos, hábitos, recordatorios, listas y notas en un solo archivo, cifrado con una contraseña tuya. Las claves no van. Sin la contraseña no hay forma de abrirlo.", 14f, soft), params())
    body.addView(app.ada.movil.Flow(this, dp(8)).apply { addView(button("Hacer una copia", true) { secret("Contraseña para la copia", true) { p -> toast("Cifrando…"); Thread { val r = runCatching { mind.files.save("ADA copia ${LocalDate.now()}.ada", Vault.close(Copy.make(this@backup), p)) }; runOnUiThread { toast(r.fold({ "Guardada en Descargas, en la carpeta ADA: $it" }, { Report.note(Faults.OTHER, "No pude hacer la copia", it); "No pude hacer la copia" })) } }.start() } })
        addView(button("Recuperar una copia", false) { runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 25) }.onFailure { toast("No encontré con qué elegir archivos") } }) }, params(v = 10))
}
private fun MainActivity.secret(title: String, twice: Boolean, f: (String) -> Unit) { val box = column().apply { setPadding(dp(22), dp(10), dp(22), 0) }
    val a = box.input("Contraseña", "Al menos 8 caracteres", "", secret = true); val b = if (twice) box.input("Repetila", "", "", secret = true) else null
    val d = Popup(this).setTitle(title).setView(box).setPositiveButton("Seguir", null).setNegativeButton("Cancelar", null).create(); d.show()
    d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener { val p = a.text.toString(); if (p.length < 8) a.error = "Al menos 8 caracteres" else if (b != null && b.text.toString() != p) b.error = "No son iguales" else { d.dismiss(); f(p) } } }
internal fun MainActivity.restore(u: Uri) = secret("Contraseña de la copia", false) { p -> toast("Abriendo…"); Thread {
    val r = runCatching { JSONObject(Vault.open(contentResolver.openInputStream(u)!!.use { it.readBytes() }, p)) }
    runOnUiThread { r.onFailure { toast((it as? IllegalArgumentException)?.message ?: "No pude abrir ese archivo") }.onSuccess { o -> sure("Es del ${o.optString("day")}. Las charlas y los recuerdos se suman a los que hay. Los hábitos, recordatorios, listas y notas de ahora se cambian por los de la copia.", "Recuperar") { Thread {
        val ok = runCatching { Copy.put(this, o) }; runOnUiThread { toast(if (ok.isSuccess) "Listo, recuperé la copia" else "No pude recuperar todo"); ok.onFailure { Report.note(Faults.OTHER, "No pude recuperar la copia", it) }; open("ajustes") } }.start() } } } }.start() }

internal object Copy {
    fun make(a: MainActivity): String { val db = a.mind.db; val s = a.store
        return JSONObject().put("v", 1).put("day", LocalDate.now().format(DateTimeFormatter.ofPattern("d/M/yyyy"))).put("name", s.name).put("bond", s.bond).put("memories", JSONArray(s.memories)).put("shortcuts", JSONArray(s.shortcuts.map { JSONArray(listOf(it.first, it.second)) }))
            .put("habits", Book.get(a).habits.json()).put("desk", Shelf.get(a).desk.json()).put("ear", JSONArray(s.earFixes.map { it.line() }))
            .put("chats", JSONArray(db.chats().map { c -> JSONObject().put("id", c.id).put("title", c.title).put("pinned", c.pinned).put("summary", db.summary(c.id)?.let { JSONObject().put("text", it.text).put("until", it.until) } ?: JSONObject.NULL)
                .put("messages", JSONArray(db.of(c.id).map { m -> JSONObject().put("id", m.id).put("at", m.at).put("role", m.role).put("text", m.text) })) })).toString() }
    fun put(a: MainActivity, o: JSONObject) { val db = a.mind.db; val s = a.store
        fun all(x: JSONArray) = List(x.length()) { x.getJSONObject(it) }
        // Primero se lee todo: si algo está mal, no se cambia nada.
        val chats = all(o.getJSONArray("chats")).map { c -> c to all(c.getJSONArray("messages")).map { m -> Msg(m.getString("role").also { require(it == "user" || it == "assistant") }, m.getString("text"), m.getLong("at"), id = m.getString("id"), chat = c.getString("id")) } }
        val habits = o.getString("habits"); Habits(habits); val desk = o.getString("desk"); Desk(desk); val mem = o.getJSONArray("memories").let { x -> List(x.length()) { x.getString(it) } }; val cuts = o.getJSONArray("shortcuts").let { x -> List(x.length()) { x.getJSONArray(it).run { getString(0) to getString(1) } } }
        val had = db.chats().map { it.id }.toSet()
        chats.forEach { (c, l) -> val id = c.getString("id"); if (l.isNotEmpty()) db.insert(l, false); if (id !in had) { db.rename(id, c.getString("title")); db.pin(id, c.optBoolean("pinned")); c.optJSONObject("summary")?.let { db.summarize(Summary(it.getString("text"), it.getLong("until"), id), false) } } }
        Book.get(a).restore(habits, System.currentTimeMillis()); Shelf.get(a).restore(desk); o.optJSONArray("ear")?.let { x -> s.earFixes = Ear.merge(List(x.length()) { x.getString(it) }.mapNotNull(Ear.Fix::read), s.earFixes); AdaService.instance?.tuneEar() }; s.memories = (s.memories + mem).distinct().takeLast(80); if (s.bond.isBlank()) s.bond = o.optString("bond"); s.shortcuts = (s.shortcuts + cuts).distinctBy { it.first }; if (s.name.isBlank()) s.name = o.optString("name"); a.mind.reload() }
}

// ---- El mes de los hábitos en una imagen ----

/** Una lámina con el mes, para guardar o compartir. */
internal fun MainActivity.monthImage() { val first = LocalDate.now().withDayOfMonth(1).let { if (LocalDate.now().dayOfMonth < 4) it.minusMonths(1) else it }; val b = Book.get(this).habits; val rows = b.month(first).take(12); if (rows.isEmpty()) { toast("Todavía no hay hábitos en ese mes"); return }
    val name = first.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es", "AR"))); val last = first.lengthOfMonth(); val w = 1080; val h = 330 + rows.size * 150; val img = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val k = Canvas(img); val p = Paint(Paint.ANTI_ALIAS_FLAG); val t = Tint.now
    k.drawColor(ink); p.shader = android.graphics.RadialGradient(w * 0.85f, 0f, w * 0.9f, Tint.alpha(t.deep, 0x90), Tint.alpha(t.deep, 0), android.graphics.Shader.TileMode.CLAMP); k.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
    k.drawBitmap(Look.ring(120, 1f, t.glow), 64f, 64f, null); fun text(s: String, x: Float, y: Float, size: Float, c: Int, bold: Boolean = false, right: Boolean = false) { p.color = c; p.textSize = size; p.typeface = Typeface.create("sans-serif-medium", if (bold) Typeface.BOLD else Typeface.NORMAL); p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT; k.drawText(s, x, y, p) }
    text(name.replaceFirstChar { it.uppercase() }, 214f, 118f, 60f, cream, true); text("Hiciste ${rows.sumOf { it.second }} de ${rows.sumOf { maxOf(it.third, it.second) }}", 214f, 172f, 36f, soft)
    rows.forEachIndexed { i, (x, done, want) -> val y = 270f + i * 150; val c = Tint.habit(x.color); text(x.name.let { if (it.length > 32) it.take(31) + "…" else it }, 64f, y, 38f, cream, true); text("$done de ${maxOf(want, done)}", w - 64f, y, 36f, c, true, true)
        val cell = (w - 128f) / 31; for (d in 1..last) { val day = first.withDayOfMonth(d).toEpochDay(); p.color = if (b.done(x, day)) c else if (day in x.born..LocalDate.now().toEpochDay() && x.due(day)) 0x30FFFFFF else 0x12FFFFFF; k.drawRoundRect(64 + (d - 1) * cell + 2, y + 24, 64 + d * cell - 2, y + 24 + cell * 1.4f, 7f, 7f, p) } }
    val out = java.io.ByteArrayOutputStream(); img.compress(Bitmap.CompressFormat.PNG, 100, out)
    Thread { val r = runCatching { mind.files.save("Hábitos de $name.png", out.toByteArray(), "image/png") }; runOnUiThread { toast(r.fold({ "Guardada en Descargas, en la carpeta ADA" }, { "No pude guardarla" })) } }.start()
}

// ---- Reacciones ----

internal val REACTIONS = listOf(Triple("+", R.drawable.ic_like, "Me sirvió"), Triple("-", R.drawable.ic_dislike, "No me sirvió"), Triple("h", R.drawable.ic_heart, "Me encantó"), Triple("★", R.drawable.ic_star, "Guardar"))
/** Anota la reacción. No manda nada: un pulgar arriba no es un «sí, mandalo». */
internal fun MainActivity.react(m: Message, r: String) { val on = r !in m.mark; val kept = m.mark.filter { it == '★' }; val rest = m.mark.filter { it != '★' }
    val mark = if (r == "★") rest + (if (on) "★" else "") else (if (on) r else "") + kept
    State.update { copy(messages = messages.map { if (it === m) Message(it.mine, it.text, it.links, it.error, it.from, it.images, it.cut, it.options, it.draft, mark) else it }) }; Thread { mind.db.mark(m.text, mark) }.start()
    if (on && r == "★") toast("Guardado. Está en el menú, en Favoritos")
    if (on && r == "-") jot("¿Qué cambio la próxima?", "Más corto, sin tantas vueltas…") { t -> store.memories = (store.memories + "Sobre cómo contestarle, pidió: ${t.trimEnd('.').take(160)}").distinct().takeLast(80); mind.sync.soon(); mind.reload(); toast("Anotado, lo tengo en cuenta") } }

/** El botón de los ajustes rápidos: un toque y escucha. */
class AdaTile : android.service.quicksettings.TileService() {
    override fun onStartListening() { qsTile?.run { state = if (AdaService.instance != null) android.service.quicksettings.Tile.STATE_ACTIVE else android.service.quicksettings.Tile.STATE_INACTIVE; updateTile() } }
    override fun onClick() { val f = { val i = Intent(this, MainActivity::class.java).setAction("app.ada.movil.HABLAR").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(android.app.PendingIntent.getActivity(this, 0, i, android.app.PendingIntent.FLAG_IMMUTABLE)) else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(i) }
        if (isLocked) unlockAndRun { f() } else f() }
}
