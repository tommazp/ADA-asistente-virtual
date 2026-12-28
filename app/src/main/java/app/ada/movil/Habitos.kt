package app.ada.movil

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.res.ColorStateList
import android.graphics.*
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.*
import app.ada.movil.core.Habit
import app.ada.movil.core.HabitTalk
import app.ada.movil.core.Habits
import app.ada.movil.core.Tint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/** El día que se está mirando y desde dónde se ve el mapa. */
private object Seen { var day = 0L; var back = 0; var opened = 0L }
/** Que Hábitos se abra en ese día. */
internal fun seeDay(d: Long) { Seen.opened = LocalDate.now().toEpochDay(); Seen.day = d }
private val ES = Locale("es", "AR")
private val now get() = LocalDate.now().toEpochDay()
private fun date(d: Long, f: String) = LocalDate.ofEpochDay(d).format(DateTimeFormatter.ofPattern(f, ES))
/** «jueves 25 de diciembre» → «Jueves 25 de diciembre». */
private fun nice(d: Long) = date(d, "EEEE d 'de' MMMM").replaceFirstChar { it.uppercase() }

/** Marca una vez, con su festejo. */
private fun MainActivity.mark(h: Habit, day: Long, from: View) {
    val b = Book.get(this); val was = b.habits.done(h, day)
    if (was) { b.change { undo(h.id, day) }; toast("Saqué lo anotado de ${h.name}"); return }
    from.performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    val at = IntArray(2); from.getLocationInWindow(at); val said = b.check(h, day); val s = b.habits.stats(h); val whole = b.habits.done(h, day)
    val all = whole && day == now && b.habits.left().isEmpty()
    if (whole) Burst.from(from, root, intArrayOf(Tint.habit(h.color), Tint.now.main, Tint.now.glow, Tint.now.deep), all || Habits.big(s))
    if (all) toast("Listo por hoy, hiciste todo") else if (whole && Habits.big(s)) toast(said)
}

internal fun MainActivity.habits(): View = page("Hábitos", "") {
    both(this, "habitos"); addView(label("De a uno, y chiquitos. Lo demás lo hacemos hablando.", 16f, soft), params().apply { bottomMargin = dp(12) })
    val book = Book.get(this@habits); val box = column(); addView(box, params())
    if (Seen.opened != now) { Seen.opened = now; Seen.day = now }
    fun draw() {
        box.removeAllViews(); val b = book.habits; val day = Seen.day; val all = b.all
        if (all.isEmpty()) { start(box); return }
        val due = all.filter { it.due(day) && (b.done(it, day) || it.week == 0 || b.inWeek(it, day) < it.week) }; val done = due.count { b.done(it, day) }
        box.addView(column().apply {
            background = Mesh(dp(28).toFloat(), live = true); setPadding(dp(18), dp(18), dp(18), dp(14))
            addView(row().apply {
                addView(column().apply { addView(label(if (day == now) "Hoy" else if (day == now - 1) "Ayer" else date(day, "EEEE").replaceFirstChar { it.uppercase() }, 26f, cream, bold = true)); addView(label(nice(day), 15f, 0xFFE6DDEE.toInt()))
                    addView(label(if (due.isEmpty()) "No toca ninguno" else if (done == due.size) "Está todo hecho" else "$done de ${due.size}", 17f, cream, bold = true), params().apply { topMargin = dp(8) }) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(FrameLayout(this@habits).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    addView(Drawn(this@habits, dp(76), dp(76)) { k, w, _ -> Look.dial(k, w, if (due.isEmpty()) 0f else done / due.size.toFloat(), Tint.now.glow, Tint.now.main) }, FrameLayout.LayoutParams(dp(76), dp(76)))
                    addView(label(if (due.isEmpty()) "–" else "${100 * done / due.size}%", 16f, cream, bold = true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)) }, square(76))
            })
            // La semana: tocar un día lo muestra, para anotar algo que quedó pendiente.
            addView(row().apply { val monday = now - Math.floorMod(now + 3, 7L)
                for (d in monday..monday + 6) { val on = d == day; val wanted = all.filter { it.due(d) && it.week == 0 }; val full = d <= now && wanted.isNotEmpty() && wanted.all { b.done(it, d) }
                    addView(column().apply { gravity = Gravity.CENTER; minimumHeight = dp(58); isEnabled = d <= now; isSelected = on; background = ripple(round(if (on) 0xFFFAF4FC.toInt() else 0, 18)); val ink2 = if (on) 0xFF1D0A22.toInt() else if (d <= now) cream else 0x80FAF4FC.toInt()
                        contentDescription = nice(d) + (if (full) ". Completo" else "") + if (on) ". Elegido" else ""
                        addView(label(LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(TextStyle.SHORT, ES).take(1).uppercase(), 13f, ink2).apply { gravity = Gravity.CENTER }); addView(label("${LocalDate.ofEpochDay(d).dayOfMonth}", 17f, ink2, bold = true).apply { gravity = Gravity.CENTER })
                        addView(View(this@habits).apply { background = oval(if (full) (if (on) Tint.now.deep else Tint.now.glow) else 0) }, square(5))
                        if (d <= now) setOnClickListener { Seen.day = d; draw() } }, LinearLayout.LayoutParams(0, -2, 1f)) } }, params().apply { topMargin = dp(14) })
        }, params())
        if (day == now) mood(box, false)
        if (b.off(day)) box.addView(label("En pausa. Estos días no cuentan ni a favor ni en contra.", 15f, soft), params().apply { topMargin = dp(12) })
        all.sortedBy { h -> if (h !in due) 2 else if (b.done(h, day)) 1 else 0 }.chunked(2).forEach { two -> box.addView(row().apply { gravity = Gravity.TOP
            two.forEachIndexed { i, h -> addView(habitCard(h, day, h in due), LinearLayout.LayoutParams(0, -1, 1f).apply { if (i == 0) rightMargin = dp(12) }) }
            if (two.size == 1) addView(View(this@habits), LinearLayout.LayoutParams(0, 1, 1f)) }, params().apply { topMargin = dp(12) }) }
        box.addView(Flow(this@habits, dp(8)).apply {
            addView(button("Nuevo hábito", true) { open("editar:") }); addView(button("Cómo vengo", false) { open("chat"); say("¿Cómo vengo con mis hábitos? Decime qué ves y una sola cosa para mejorar.") })
            addView(button("Guardar en una planilla", false) { export("Hábitos de ADA.xlsx") { sheet(book.habits) } })
            addView(button("El mes en una imagen", false) { monthImage() }); addView(button(if (b.away) "Volver de la pausa" else "Pausar por vacaciones", false) { book.change { away(!b.away) }; toast(if (book.habits.away) "En pausa. Las rachas no se tocan" else "Retomamos desde hoy") })
        }, params().apply { topMargin = dp(18) })
        b.insight()?.let { box.addView(card().apply { addView(label("Algo que noté", 14f, soft, bold = true)); addView(label(it, 16f, cream)) }, params().apply { topMargin = dp(14) }) }
    }
    draw(); book.watcher = { draw() }; refresh = {}
}

private fun sheet(b: Habits) = "Fecha,Hábito,Veces,Meta\n" + b.all.flatMap { h -> b.marks(h.id).map { m -> m.day to "${date(m.day, "yyyy-MM-dd")},\"${h.name.replace("\"", "'")}\",${m.times},${h.goal}" } }.sortedBy { it.first }.joinToString("\n") { it.second }

/** Sin hábitos todavía: con cuál arrancar. */
private fun MainActivity.start(box: LinearLayout) {
    box.addView(column().apply { background = Mesh(dp(28).toFloat(), live = true); setPadding(dp(20), dp(22), dp(20), dp(20))
        addView(label("Empecemos por uno", 24f, cream, bold = true)); addView(label("Elegí algo que te lleve dos minutos y pegalo a algo que ya hacés todos los días. Así cuesta mucho menos sostenerlo.", 16f, 0xFFE6DDEE.toInt()), params().apply { topMargin = dp(8) })
        addView(Flow(this@start, dp(8)).apply { addView(button("Crear uno", true) { open("editar:") }); addView(button("Pensarlo con vos", false) { open("chat"); say("Quiero empezar un hábito nuevo. Ayudame a elegir uno chico y a definir cuándo lo hago.") }) }, params().apply { topMargin = dp(16) }) }, params())
    box.section("Ideas"); Habits.STARTERS.chunked(2).forEach { two -> box.addView(row().apply { gravity = Gravity.TOP
        two.forEachIndexed { i, h -> addView(card().apply { foreground = ripple(round(0, 26)); minimumHeight = dp(118); contentDescription = "${h.name}, ${h.cue}"
            addView(badge(h.icon, Look.accent), square(40)); addView(label(h.name, 17f, cream, bold = true), params().apply { topMargin = dp(10) }); addView(label(h.cue.replaceFirstChar { it.uppercase() }, 14f, soft))
            setOnClickListener { Draft.from = h; open("editar:") } }, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i == 0) rightMargin = dp(12) }) } }, params().apply { topMargin = dp(12) }) }
}
private object Draft { var from: Habit? = null }

private fun MainActivity.badge(icon: String, c: Int) = ImageView(this).apply { setImageResource(Look.icon(icon)); imageTintList = ColorStateList.valueOf(c); background = round(Tint.alpha(c, 0x2E), 14); setPadding(dp(8), dp(8), dp(8), dp(8)) }

private fun MainActivity.habitCard(h: Habit, day: Long, due: Boolean) = column().apply {
    val b = Book.get(this@habitCard).habits; val c = Tint.habit(h.color); val n = b.times(h.id, day); val done = n >= h.goal; val s = b.stats(h)
    background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(Tint.mix(panel, Look.accent, 0.14f), panel, panel)).apply { cornerRadius = dp(26).toFloat() }
    setPadding(dp(14), dp(14), dp(14), dp(14)); foreground = ripple(round(0, 26)); setOnClickListener { Seen.back = 0; open("habito:${h.id}") }; contentDescription = "${h.name}. ${h.rhythm}. Racha de ${Habits.span(s)}. Ver"
    addView(row().apply { addView(badge(h.icon, Look.accent), square(36)); addView(label(h.name, 16f, cream, bold = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) }) }, params().apply { height = dp(44) })
    val today = now; addView(Drawn(this@habitCard, 0, dp(92)) { k, w, x -> val cell = x / 7; Look.heat(k, w, x, (w / cell).toInt(), today, c, minOf(h.born, today), today) { b.shade(h, it) } }.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(-1, dp(92)).apply { topMargin = dp(12) })
    addView(row().apply { minimumHeight = dp(24); if (s.streak > 1) { addView(ImageView(this@habitCard).apply { setImageResource(R.drawable.ic_flame); imageTintList = ColorStateList.valueOf(c) }, square(18)); addView(label(" " + Habits.span(s), 14f, soft)) } else addView(label(if (due) h.cue.ifBlank { h.rhythm }.replaceFirstChar { it.uppercase() } else "Hoy no toca".takeIf { day == today } ?: "No tocaba", 14f, soft).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }, params().apply { topMargin = dp(8) })
    addView(Button(this@habitCard).apply {
        isAllCaps = false; stateListAnimator = null; textSize = 15f; typeface = Face.bold; minHeight = dp(48); minimumHeight = dp(48); setPadding(0, 0, 0, 0)
        text = if (done) (if (h.goal > 1) "✓  $n de ${h.goal}" else "✓  Hecho") else if (h.goal > 1) "$n de ${h.goal}  +" else "Marcar"
        setTextColor(if (done) Look.accent else 0xFF1D0A22.toInt()); background = ripple(if (done) round(Tint.alpha(Look.accent, 0x2E), 24) else if (due) round(cream, 24) else round(0xFFBAAFC6.toInt(), 24))
        contentDescription = if (done) "Desmarcar ${h.name}" else "Marcar ${h.name}" + if (h.goal > 1) ", van $n de ${h.goal}" else ""; setOnClickListener { mark(h, day, it) }
    }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
}

// ---- Un hábito ----

internal fun MainActivity.habit(id: String): View = page("", "") {
    removeAllViews(); val book = Book.get(this@habit); val box = column(); addView(box, params())
    fun draw() {
        val b = book.habits; val h = b.get(id); if (h == null) { root.post { if (screen == "habito:$id") open("habitos") }; return }
        box.removeAllViews(); val c = Tint.habit(h.color); val s = b.stats(h); val today = now
        box.addView(row().apply {
            addView(icon(R.drawable.ic_edit, "Cambiar") { open("editar:$id") }.apply { background = ripple(oval(panel, edge)) }, square(48))
            addView(row().apply { gravity = Gravity.CENTER; addView(ImageView(this@habit).apply { setImageResource(Look.icon(h.icon)); imageTintList = ColorStateList.valueOf(c) }, square(24)); addView(label(h.name, 19f, cream, bold = true).apply { maxLines = 2 }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8); rightMargin = dp(8) })
            addView(icon(R.drawable.ic_close, "Cerrar") { open("habitos") }.apply { background = ripple(oval(panel, edge)) }, square(48))
        }, params())
        val weeks = 17; val monday = today - Math.floorMod(today + 3, 7L); val last = minOf(today, monday + 6 - Seen.back * 7L * weeks); val from = last - Math.floorMod(last + 3, 7L) - 7L * (weeks - 1)
        box.addView(column().apply {
            background = Mesh(dp(28).toFloat(), Tint.mix(0xFF16121D.toInt(), c, 0.10f), 0x70, { c }, { Tint.mix(c, 0xFF1C1428.toInt(), 0.4f) }, { c }, live = true); setPadding(dp(16), dp(10), dp(16), dp(16))
            addView(row().apply { val more = b.marks(id).lastOrNull()?.day?.let { minOf(it, h.born) } ?: h.born
                addView(icon(R.drawable.ic_back, "Más atrás") { Seen.back++; draw() }.apply { isEnabled = more < from; alpha = if (isEnabled) 1f else 0.3f }, square(48))
                addView(label("${date(from, "d MMM yyyy")} – ${date(last, "d MMM yyyy")}", 14f, cream).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(icon(R.drawable.ic_next, "Más acá") { Seen.back--; draw() }.apply { isEnabled = Seen.back > 0; alpha = if (isEnabled) 1f else 0.3f }, square(48)) })
            addView(row().apply { gravity = Gravity.TOP
                addView(column().apply { "LMMJVSD".forEach { addView(label("$it", 11f, 0xFFD8CCE2.toInt()).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1f); includeFontPadding = false }, LinearLayout.LayoutParams(dp(16), 0, 1f)) }; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }, LinearLayout.LayoutParams(dp(18), dp(126)))
                addView(Drawn(this@habit, 0, dp(126)) { k, w, x -> Look.heat(k, w, x, weeks, last, c, minOf(h.born, today), today) { b.shade(h, it) } }.apply { contentDescription = "Mapa de días. ${b.marks(id).count { it.day in from..last && it.times >= h.goal }} días hechos en este tramo" }, LinearLayout.LayoutParams(0, dp(126), 1f)) }, params().apply { topMargin = dp(6) })
        }, params().apply { topMargin = dp(16) })
        fun stat(t: String, side: String, big: String, bar: Int = -1) = column().apply { background = round(panel, 24); setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(row().apply { addView(label(t, 14f, soft), LinearLayout.LayoutParams(0, -2, 1f)); addView(label(side, 13f, soft)) })
            addView(label(big, 30f, c, bold = true).apply { typeface = Face.black; maxLines = 1; setAutoSizeTextTypeUniformWithConfiguration(16, 30, 1, android.util.TypedValue.COMPLEX_UNIT_SP) }, params().apply { topMargin = dp(8); height = dp(42) })
            if (bar >= 0) addView(Drawn(this@habit, 0, dp(6)) { k, w, x -> val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0x22FFFFFF; k.drawRoundRect(0f, 0f, w, x, x, x, p); if (bar > 0) { p.color = c; k.drawRoundRect(0f, 0f, maxOf(x, w * bar / 100), x, x, x, p) } }, LinearLayout.LayoutParams(-1, dp(6))) }
        fun two(a: View, z: View) = box.addView(row().apply { gravity = Gravity.TOP; addView(a, LinearLayout.LayoutParams(0, -1, 1f).apply { rightMargin = dp(12) }); addView(z, LinearLayout.LayoutParams(0, -1, 1f)) }, params().apply { topMargin = dp(12) })
        two(stat("Racha", "Mejor ${s.longest}", Habits.span(s)), stat("Veces", "Desde ${date(h.born, "d MMM")}", "${s.total}"))
        two(stat("Hora", if (h.at >= 0) "Aviso ${Habits.clock(h.at)}" else "", if (s.late < 0) "–" else Habits.clock(s.late)), stat("Últimos 30 días", "", "${s.progress}%", s.progress))
        if (h.cue.isNotBlank() || h.why.isNotBlank()) box.addView(card().apply { if (h.cue.isNotBlank()) { addView(label("Cuándo", 14f, soft)); addView(label(h.cue.replaceFirstChar { it.uppercase() }, 17f, cream)) }; if (h.why.isNotBlank()) { addView(label("Para qué", 14f, soft), params().apply { if (h.cue.isNotBlank()) topMargin = dp(10) }); addView(label(h.why, 17f, cream)) } }, params().apply { topMargin = dp(12) })
        val done = b.done(h, today); box.addView(button(if (done) "Hecho por hoy" else if (h.quit) "Hoy no pasó" else if (h.goal > 1) "Sumar una, van ${b.times(id)} de ${h.goal}" else "Marcar hoy", !done) {}.apply { setOnClickListener { mark(h, today, it) } }, params().apply { topMargin = dp(14) })
        if (h.mins > 0 && !done) box.addView(button("Empezar ${h.mins} minutos", false) { open("foco:$id") }, params().apply { topMargin = dp(10) })
        b.word(id).let { w -> box.addView(entry("Nota de hoy", w.ifEmpty { "Agregar" }.let { if (it.length > 24) it.take(23) + "…" else it }) { jot("Nota de hoy", "Hoy costó porque…", w, lines = true) { t -> book.change { word(id, today, t) } } }.apply { background = ripple(round(panel, 18, edge)) }, params().apply { topMargin = dp(10) }) }
        box.addView(label("Si un día no sale, la racha no se corta. Se corta recién con dos en la misma semana.".takeIf { h.week == 0 } ?: "Cuenta por semana: la racha sigue mientras llegues a ${h.week}.", 14f, soft), params(h = 4, v = 10))
        val l = b.marks(id); if (l.isNotEmpty()) box.section("Lo anotado")
        l.groupBy { date(it.day, "MMMM yyyy") }.entries.take(12).forEach { (m, days) -> box.addView(row().apply { addView(label(m.replaceFirstChar { it.uppercase() }, 16f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(label("${days.size}", 14f, c, bold = true).apply { gravity = Gravity.CENTER; minWidth = dp(30); background = round(Tint.alpha(c, 0x2E), 12); setPadding(dp(8), dp(3), dp(8), dp(3)) }) }, params(v = 8))
            days.take(31).forEach { r -> box.addView(row().apply { minimumHeight = dp(44); addView(label(date(r.day, "EEE d").replaceFirstChar { it.uppercase() }, 15f, soft), LinearLayout.LayoutParams(0, -2, 1f)); addView(label((if (h.goal > 1) "${r.times} de ${h.goal}" else "") + (r.at.lastOrNull()?.let { (if (h.goal > 1) ", " else "") + Habits.clock(it) } ?: ""), 15f, cream)) }, params(h = 4)); b.word(id, r.day).let { w -> if (w.isNotEmpty()) box.addView(label(w, 14f, soft), params(h = 4)) } } }
    }
    draw(); book.watcher = { draw() }; refresh = {}
}

// ---- Crear y cambiar ----

internal fun MainActivity.edit(id: String): View = page(if (id.isEmpty()) "Hábito nuevo" else "Cambiar hábito", "Cuanto más chico y concreto, más fácil.") {
    val book = Book.get(this@edit); val idea = Draft.from; Draft.from = null
    val h = book.habits.get(id) ?: (idea ?: Habit("", "", "estrella", book.habits.all.size, born = now)).copy(id = UUID.randomUUID().toString(), born = now)
    var img = h.icon; var color = Math.floorMod(h.color, Tint.HABITS.size); var goal = h.goal; var week = h.week; var days = h.days; var at = h.at; var chose = h.icon != "estrella"; var quit = h.quit; var mins = h.mins; var then = h.then; var auto = h.auto
    val name = input("Qué vas a hacer", "Leer 10 minutos", h.name); val cue = input("Después de qué, o cuándo", "Después del desayuno", h.cue); val why = input("Para qué, con tus palabras (opcional)", "Dormir mejor", h.why)
    listOf(name, cue, why).forEach { it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
    val icons = Flow(this@edit, dp(6)); val colors = Flow(this@edit, dp(6)); val freq = column()
    fun look() {
        icons.removeAllViews(); Habits.ICONS.forEach { n -> icons.addView(icon(Look.icon(n), "Dibujo $n") { img = n; chose = true; look() }.apply { minimumWidth = dp(48); minimumHeight = dp(48); isSelected = n == img; imageTintList = ColorStateList.valueOf(if (n == img) 0xFF1D0A22.toInt() else soft); background = ripple(round(if (n == img) Tint.habit(color) else panel, 16)) }) }
        colors.removeAllViews(); Tint.HABITS.forEachIndexed { i, c -> colors.addView(icon(R.drawable.ic_check, Tint.HABIT_NAMES[i]) { color = i; look() }.apply { minimumWidth = dp(48); minimumHeight = dp(48); isSelected = i == color; imageTintList = ColorStateList.valueOf(if (i == color) 0xFF1D0A22.toInt() else 0); background = android.graphics.drawable.InsetDrawable(oval(c), dp(5)) }) }
    }
    name.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable?) { if (!chose) HabitTalk.icon(e.toString()).let { if (it != img) { img = it; look() } } }; override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}; override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {} })
    section("Dibujo y color"); addView(icons, params()); addView(colors, params().apply { topMargin = dp(8) }); look()
    section("Cada cuánto"); addView(freq, params())
    fun stepper(t: String, get: () -> Int, set: (Int) -> Unit, min: Int, max: Int, after: () -> Unit) = row().apply { minimumHeight = dp(56); addView(label(t, 16f, cream), LinearLayout.LayoutParams(0, -2, 1f)); val v = label("${get()}", 20f, cream, bold = true).apply { gravity = Gravity.CENTER; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        fun to(n: Int) { set(n.coerceIn(min, max)); v.text = "${get()}"; after() }
        addView(button("−", false) { to(get() - 1) }.apply { contentDescription = "Menos" }, LinearLayout.LayoutParams(dp(56), dp(48))); addView(v, LinearLayout.LayoutParams(dp(48), -2)); addView(button("+", false) { to(get() + 1) }.apply { contentDescription = "Más" }, LinearLayout.LayoutParams(dp(56), dp(48))) }
    fun draw() {
        freq.removeAllViews()
        freq.addView(Flow(this@edit, dp(8)).apply { addView(button("Días fijos", week == 0) { week = 0; draw() }); addView(button("Veces por semana", week > 0) { if (week == 0) week = 3; draw() }) }, params())
        if (week == 0) freq.addView(row().apply { "LMMJVSD".forEachIndexed { i, l -> val on = i + 1 in days; addView(label("$l", 16f, if (on) 0xFF1D0A22.toInt() else soft, bold = true).apply { gravity = Gravity.CENTER; isSelected = on; contentDescription = java.time.DayOfWeek.of(i + 1).getDisplayName(TextStyle.FULL, ES) + if (on) ", sí" else ", no"; background = ripple(round(if (on) Look.accent else panel, 16)); setOnClickListener { days = if (on) days - (i + 1) else days + (i + 1); draw() } }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (i < 6) rightMargin = dp(6) }) } }, params().apply { topMargin = dp(10) })
        else freq.addView(stepper("Veces por semana", { week }, { week = it }, 1, 7) {}, params().apply { topMargin = dp(6) })
        freq.addView(stepper("Veces en el día", { goal }, { goal = it }, 1, 30) {}, params())
        freq.addView(entry("Aviso", if (at < 0) "Sin aviso" else Habits.clock(at)) { TimePickerDialog(this@edit, { _, a, b -> at = a * 60 + b; draw() }, if (at < 0) 9 else at / 60, if (at < 0) 0 else at % 60, true).show() }.apply { background = ripple(round(panel, 18, edge)) }, params().apply { topMargin = dp(8) })
        if (at >= 0) freq.addView(line("Sacar el aviso") { at = -1; draw() }.apply { setTextColor(sky) })
    }
    draw()
    section("Más"); val more = column(); addView(more, params())
    fun extra() { more.removeAllViews()
        more.toggle("Es algo que quiero dejar", "Cada día sin hacerlo cuenta solo. Si un día pasa, lo anotás y seguimos, sin drama.", quit) { quit = it; extra() }; if (quit) return
        more.addView(stepper("Minutos del temporizador", { mins }, { mins = it }, 0, 120) {}, params())
        val others = book.habits.all.filter { it.id != h.id }; if (others.isNotEmpty()) more.addView(entry("Después de este, seguir con", others.firstOrNull { it.id == then }?.name ?: "Nada") { pick("¿Cuál le sigue?", listOf<Pair<String, () -> Unit>>("Ninguno" to { then = ""; extra() }) + others.map { o -> o.name to { then = o.id; extra() } }) })
        if (Health.can()) more.addView(entry("Marcarse solo", if (auto.isEmpty()) "No" else auto.substringAfter(':').toInt().let { if (auto.startsWith("pasos")) "$it pasos" else "${it / 60} h de sueño" }) { pick("Se marca solo con", listOf<Pair<String, () -> Unit>>("No, lo marco yo" to { auto = ""; extra() }) + listOf(4000, 6000, 8000, 10000).map { n -> "$n pasos" to { auto = "pasos:$n"; extra() } } + listOf(7, 8).map { n -> "$n horas de sueño" to { auto = "sueño:${n * 60}"; extra() } }) })
        if (auto.isNotEmpty() && !(store.healthOn && Health.allowed(this@edit))) more.addView(label("Falta darme permiso en Ajustes, en Hábitos.", 14f, gold), params(h = 12, v = 4)) }
    extra()
    addView(button("Guardar", true) {
        val n = name.text.toString().trim(); if (n.isEmpty()) { name.requestFocus(); toast("Falta el nombre"); return@button }; if (week == 0 && days.isEmpty()) { toast("Elegí al menos un día"); return@button }
        book.change { put(h.copy(name = n.take(60), cue = cue.text.toString().trim(), why = why.text.toString().trim(), icon = img, color = color, goal = goal, week = week, days = days.ifEmpty { Habit.ALL }, at = at, quit = quit, mins = if (quit) 0 else mins, then = if (quit) "" else then, auto = if (quit) "" else auto)) }
        hideKeys(); open(if (id.isEmpty()) "habitos" else "habito:$id")
    }, params().apply { topMargin = dp(22) })
    if (id.isNotEmpty()) addView(button("Borrar", false) { Popup(this@edit).setMessage("¿Borro ${h.name} con todo lo anotado?").setPositiveButton("Borrar") { _, _ -> book.change { remove(id) }; open("habitos") }.setNegativeButton("Cancelar", null).show() }, params().apply { topMargin = dp(10) })
    addView(button("Cancelar", false) { hideKeys(); open(if (id.isEmpty()) "habitos" else "habito:$id") }, params().apply { topMargin = dp(10) })
    refresh = {}
}
private fun MainActivity.hideKeys() { currentFocus?.let { getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) } }

// ---- El ánimo ----

/** Cinco caritas para decir cómo se siente. [wide]: con el historial abajo. */
private fun MainActivity.mood(box: LinearLayout, wide: Boolean) {
    val book = Book.get(this); val last = book.habits.feelings.lastOrNull { it.day == now }
    box.addView(column().apply { background = round(panel, 26); setPadding(dp(16), dp(12), dp(10), dp(12))
        addView(row().apply { addView(label(if (last == null) "¿Cómo estás hoy?" else "Hoy: ${Habits.MOODS[last.level - 1].lowercase()}", 17f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); if (!wide) addView(label("Ver", 16f, sky).apply { gravity = Gravity.CENTER; minWidth = dp(56); minHeight = dp(48); contentDescription = "Ver mi ánimo"; background = ripple(round(0, 16)); setOnClickListener { open("animo") } }) })
        addView(row().apply { for (n in 1..5) { val on = last?.level == n; addView(Drawn(this@mood, 0, dp(56)) { k, w, x -> Look.face(k, w / 2, x / 2, minOf(w, x) * 0.42f, n, if (last == null || on) Look.MOODS[n - 1] else Tint.alpha(Look.MOODS[n - 1], 0x66)) }.apply {
            contentDescription = Habits.MOODS[n - 1] + if (on) ". Elegido" else ""; isSelected = on; background = ripple(round(if (on) 0x22FFFFFF else 0, 20)); setOnClickListener { v -> feel(n, v) } }, LinearLayout.LayoutParams(0, dp(56), 1f)) } }, params())
    }, params().apply { topMargin = dp(12) })
}
private fun MainActivity.feel(n: Int, v: View) {
    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); fun save(note: String) { val t = java.time.LocalTime.now(); Book.get(this).change { feel(n, note, minute = t.hour * 60 + t.minute) } }
    panel(Habits.MOODS[n - 1]) { d ->
        val note = field("¿Por qué? (opcional)", "").apply { contentDescription = "Por qué"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        addView(Flow(this@feel, dp(8)).apply { listOf("Trabajo", "Estudio", "Familia", "Amigos", "Pareja", "Salud", "Descanso", "Plata", "Un rato para mí").forEach { w -> addView(chip(w) { note.append((if (note.text.isEmpty()) "" else ", ") + w) }.apply { setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0); setPadding(dp(16), 0, dp(16), 0) }) } }, params(h = 8, v = 6))
        addView(note, params(h = 8, v = 8))
        addView(row().apply { addView(button("Guardar", true) { d.dismiss(); save(note.text.toString()) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) }); addView(button("Contarte", false) { d.dismiss(); save(note.text.toString()); open("chat"); talk() }, LinearLayout.LayoutParams(0, -2, 1f)) }, params(h = 8, v = 8))
    }
}

internal fun MainActivity.moods(): View = page("Mi ánimo", "Solo para vos, para ver qué te hace bien.") {
    val book = Book.get(this@moods); val box = column(); addView(box, params())
    fun draw() {
        box.removeAllViews(); val all = book.habits.feelings; mood(box, true); val by = all.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.level } / l.size.toDouble() }
        if (all.isEmpty()) { box.addView(label("Cuando anotes algunos días, acá ves cómo venís.", 16f, soft), params(v = 14)); return }
        val year = LocalDate.now().year; val mine = by.filter { LocalDate.ofEpochDay(it.key).year == year }
        box.addView(card().apply { addView(label("Últimos 30 días", 17f, cream, bold = true))
            addView(Drawn(this@moods, 0, dp(150)) { k, w, x -> val p = Paint(Paint.ANTI_ALIAS_FLAG); val left = dp(30).toFloat()
                fun y(v: Double) = (x - dp(12) - (v - 1) / 4 * (x - dp(24))).toFloat()
                fun px(d: Long) = left + dp(8) + (d - (now - 29)) / 29f * (w - left - dp(16))
                for (n in 1..5) { Look.face(k, dp(11).toFloat(), y(n.toDouble()), dp(9).toFloat(), n, Look.MOODS[n - 1]); p.color = 0x14FFFFFF; p.strokeWidth = dp(1).toFloat(); k.drawLine(left, y(n.toDouble()), w, y(n.toDouble()), p) }
                val l = by.filterKeys { it > now - 30 }.toSortedMap(); val path = Path(); l.entries.forEachIndexed { i, (d, v) -> if (i == 0) path.moveTo(px(d), y(v)) else path.lineTo(px(d), y(v)) }
                p.style = Paint.Style.STROKE; p.strokeWidth = dp(3).toFloat(); p.strokeJoin = Paint.Join.ROUND; p.color = -1; p.shader = LinearGradient(0f, 0f, 0f, x, Look.MOODS[4], Look.MOODS[0], Shader.TileMode.CLAMP); k.drawPath(path, p); p.shader = null; p.style = Paint.Style.FILL
                l.forEach { (d, v) -> p.color = Look.MOODS[Math.round(v).toInt() - 1]; k.drawCircle(px(d), y(v), dp(4).toFloat(), p) } }.apply { contentDescription = "Gráfico del ánimo. " + by.filterKeys { it > now - 30 }.values.let { if (it.isEmpty()) "Sin datos" else "Promedio ${"%.1f".format(ES, it.average())} de 5" } }, LinearLayout.LayoutParams(-1, dp(150)).apply { topMargin = dp(10) }) }, params().apply { topMargin = dp(12) })
        box.addView(card().apply { addView(row().apply { addView(label("$year", 17f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(label("${mine.size} ${if (mine.size == 1) "día" else "días"}, promedio ${"%.1f".format(ES, mine.values.average().let { if (it.isNaN()) 0.0 else it })} de 5", 14f, soft)) })
            addView(Drawn(this@moods, 0, dp(182)) { k, w, x -> val cw = w / 31; val ch = x / 12; val p = Paint(Paint.ANTI_ALIAS_FLAG); for (m in 1..12) for (d in 1..java.time.YearMonth.of(year, m).lengthOfMonth()) { val v = by[LocalDate.of(year, m, d).toEpochDay()]; p.color = if (v == null) 0x12FFFFFF else Look.MOODS[Math.round(v).toInt() - 1]; k.drawRoundRect((d - 1) * cw + 1, (m - 1) * ch + 1, d * cw - 1.5f, m * ch - 1.5f, cw * 0.28f, cw * 0.28f, p) } }.apply { contentDescription = "El año, un cuadradito por día y una fila por mes" }, LinearLayout.LayoutParams(-1, dp(182)).apply { topMargin = dp(12) }) }, params().apply { topMargin = dp(12) })
        box.section("Lo último"); all.takeLast(20).reversed().forEach { m -> box.addView(row().apply { minimumHeight = dp(56); addView(Drawn(this@moods, dp(34), dp(34)) { k, w, _ -> Look.face(k, w / 2, w / 2, w * 0.46f, m.level, Look.MOODS[m.level - 1]) }, square(34)); addView(column().apply { addView(label(Habits.MOODS[m.level - 1], 16f, cream)); if (m.note.isNotEmpty()) addView(label(m.note, 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }); addView(label(date(m.day, "d MMM") + ", " + Habits.clock(m.minute), 14f, soft)) }, params(v = 4)) }
        box.addView(label("Esto te ayuda a conocerte, no reemplaza a un profesional. Si venís varios días muy para atrás, hablalo con alguien de confianza.", 14f, soft), params(v = 14))
    }
    draw(); book.watcher = { draw() }; refresh = {}
}
