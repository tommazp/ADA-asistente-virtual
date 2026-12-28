package app.ada.movil

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.ada.movil.core.*
import java.time.LocalDate
import java.time.LocalDateTime

// Lo del día: tareas de Duet, recordatorios, rutinas, listas, notas y metas; y las pantallas para el auto, respirar y concentrarse.

private const val DARK = 0xFF1D0A22.toInt()
private fun today() = LocalDate.now().toEpochDay()
internal fun ago(at: Long): String { val m = (System.currentTimeMillis() - at) / 60_000; return if (at <= 0 || m < 2) "Recién" else if (m < 60) "Hace $m min" else if (m < 1440) "Hace ${m / 60} h" else if (m < 2880) "Ayer" else "Hace ${m / 1440} días" }

/** Un cuadro para escribir algo corto. */
internal fun MainActivity.jot(title: String, hint: String, value: String = "", done: String = "Guardar", lines: Boolean = false, f: (String) -> Unit) {
    val e = field(hint, value).apply { contentDescription = title; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or if (lines) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0; if (lines) maxLines = 8; setSelection(length()) }
    Popup(this).setTitle(title).setView(FrameLayout(this).apply { setPadding(dp(22), dp(10), dp(22), 0); addView(e) }).setPositiveButton(done) { _, _ -> e.text.toString().trim().let { if (it.isNotEmpty()) f(it) } }.setNegativeButton("Cancelar", null).show()
        .window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
}
internal fun MainActivity.sure(q: String, yes: String = "Borrar", f: () -> Unit) { Popup(this).setMessage(q).setPositiveButton(yes) { _, _ -> f() }.setNegativeButton("Cancelar", null).show() }

/** El cartelito de estado, con palabras y no solo color. */
private fun MainActivity.badge(t: String, c: Int) = label(t, 13f, c, bold = true).apply { background = round(Tint.alpha(c, 0x26), 12); setPadding(dp(10), dp(4), dp(10), dp(4)) }
private fun MainActivity.small(t: String) = label(t, 14f, soft, bold = true)

// ---- La tarjeta del mensaje para Duet ----

/** [state]: 0 espera un sí ahora, 1 quedó sin mandar, 2 ya se mandó. */
internal fun MainActivity.draftCard(text: String, state: Int, answers: String? = null, id: String? = null, after: () -> Unit = {}): View = card().apply {
    val reply = answers ?: Shelf.get(this@draftCard).desk.allDrafts.firstOrNull { it.text == text }?.reply
    val amber = Aviso.Status.LISTO_RESPONDER.color; val green = Aviso.Status.RESUELTA.color
    addView(row().apply { addView(label("Mensaje para Duet", 17f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(badge(if (state == 2) "Mandado" else "Sin mandar", if (state == 2) green else amber)) })
    addView(small("Mensaje"), params().apply { topMargin = dp(10) }); addView(label(text, 17f, cream))
    if (state == 2) { addView(label("Lo ve en su próxima pasada.", 14f, soft), params().apply { topMargin = dp(8) }); return@apply }
    val say = label("", 14f, bad).apply { visibility = View.GONE; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
    addView(row().apply {
        addView(button("Mandar", true) {}.apply { setOnClickListener {
            if (state == 0) { AdaService.instance?.draft(null); return@setOnClickListener }
            isEnabled = false; Thread { val r = runCatching { if (mind.post.on) mind.post.send(text, reply) else throw app.ada.movil.core.llm.CloudError("El puente con Duet no está armado. Se activa en Ajustes, en Copia en la nube.") }
                runOnUiThread { isEnabled = true; r.onSuccess { Shelf.get(this@draftCard).change { did("Le dejé un mensaje a Duet"); allDrafts.filter { it.id == id || id == null && it.text == text }.forEach { removeDraft(it.id) } }
                    State.update { copy(messages = messages.map { if (it.draft == 1 && it.text == text) Message(false, text, draft = 2) else it }) }; after() }.onFailure { say.text = it.message ?: "No pude mandarlo."; say.visibility = View.VISIBLE } } }.start() } }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) })
        addView(button("Editar", false) { jot("Mensaje para Duet", "Qué le digo", text, lines = true) { n -> if (state == 0) AdaService.instance?.draft(n) else { Shelf.get(this@draftCard).change { allDrafts.filter { it.id == id || id == null && it.text == text }.forEach { edit(it.id, n) } }; State.update { copy(messages = messages.map { if (it.draft == 1 && it.text == text) Message(false, n, draft = 1) else it }) }; after() } } }, LinearLayout.LayoutParams(0, -2, 1f))
    }, params().apply { topMargin = dp(12) }); addView(say)
}

// ---- Tareas ----

private object Shown { var done = false; var notes = "" }

internal fun MainActivity.tasks(): View = page("Tareas", "") {
    val box = column(); addView(box, params()); val post = mind.post; var sent: List<Bridge.Sent> = emptyList()
    fun draw() {
        box.removeAllViews(); val l = post.tasks(); val need = l.filter { it.status?.needs == true }; val drafts = Shelf.get(this@tasks).desk.allDrafts
        val say = if (!post.on) "Acá vas a ver lo que Duet tiene entre manos." else if (need.isEmpty()) (if (l.isEmpty()) "Duet no dejó ninguna tarea." else "Ninguna te necesita ahora.") else "${if (need.size == 1) "Una te necesita" else "${need.size} te necesitan"}. Lo primero es ${need[0].title.replaceFirstChar { it.lowercase() }}."
        box.addView(label(say, 17f, cream), params())
        if (!post.on) box.addView(card().apply {
            addView(label("Falta armar el puente", 17f, cream, bold = true)); addView(label("Con tu Supabase, Duet deja ahí sus tareas y sus avisos, y yo le dejo lo que me digas. Los pasos están en Ajustes, en Copia en la nube.", 15f, soft), params(v = 6)); addView(button("Ver los pasos", true) { store.cloudOn = true; settingsAt("Copia en la nube") }, params().apply { topMargin = dp(6) }) }, params().apply { topMargin = dp(14) })
        else if (post.trouble.isNotEmpty()) box.addView(card().apply { addView(badge("Sin conexión con Duet", bad), LinearLayout.LayoutParams(-2, -2)); addView(label(post.trouble, 15f, soft), params(v = 8)); addView(button("Probar de nuevo", false) { post.retry(); toast("Probando…") }) }, params().apply { topMargin = dp(14) })
        if (drafts.isNotEmpty()) { box.section("Borradores para Duet"); drafts.reversed().forEach { d -> box.addView(draftCard(d.text, 1, d.reply, d.id) { draw() }.apply { setOnLongClickListener { sure("¿Borro este borrador?") { Shelf.get(this@tasks).change { removeDraft(d.id) }; draw() }; true } }, params().apply { bottomMargin = dp(10) }) } }
        val other = post.fresh().filter { it.kind != Aviso.Kind.TAREA && it.status == null }
        if (other.isNotEmpty()) { box.section("Lo que te dejó"); other.take(12).forEach { a -> box.addView(avisoCard(a), params().apply { bottomMargin = dp(10) }) } }
        l.groupBy { it.status ?: Aviso.Status.PROXIMA }.toSortedMap().forEach { (s, all) -> val fold = s == Aviso.Status.RESUELTA && !Shown.done
            box.addView(row().apply { minimumHeight = dp(48); addView(View(this@tasks).apply { background = oval(s.color) }, square(10)); addView(label(s.label, 18f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) }); addView(label("${all.size}", 15f, soft))
                if (s == Aviso.Status.RESUELTA) { contentDescription = "Resueltas, ${all.size}. ${if (fold) "Mostrar" else "Esconder"}"; background = ripple(round(0, 16)); setOnClickListener { Shown.done = !Shown.done; draw() } } }, params().apply { topMargin = dp(20) })
            if (!fold) all.forEach { a -> box.addView(card().apply { alpha = if (s == Aviso.Status.RESUELTA) 0.6f else 1f; foreground = ripple(round(0, 26)); contentDescription = "${a.title}. ${s.label}. Ver"
                addView(row().apply { gravity = Gravity.TOP; addView(label(a.title, 17f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(label(ago(a.at), 13f, soft)) }); addView(label(a.text, 15f, soft).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }, params().apply { topMargin = dp(4) })
                if (a.steps.isNotEmpty()) addView(bar(a.steps.count { it.state == 2 }, a.steps.size, s.color), LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(12) })
                setOnClickListener { open("tarea:${a.id}") } }, params().apply { bottomMargin = dp(10) }) } }
        if (sent.isNotEmpty()) { box.section("Lo que le mandaste"); sent.take(10).forEach { s -> box.addView(card().apply { addView(row().apply { addView(badge(when (s.status) { "hecho" -> "Hecho"; "visto", "leido" -> "Lo vio"; else -> "Mandado" }, if (s.status == "hecho") Aviso.Status.RESUELTA.color else soft)); addView(View(this@tasks), LinearLayout.LayoutParams(0, 1, 1f)); addView(label(ago(s.at), 13f, soft)) })
            addView(label(s.text, 16f, cream), params().apply { topMargin = dp(6) }); if (s.answer.isNotEmpty()) addView(label(s.answer, 15f, soft), params().apply { topMargin = dp(4) }) }, params().apply { bottomMargin = dp(10) }) } }
        box.addView(Flow(this@tasks, dp(8)).apply { addView(button("Escribirle a Duet", l.isEmpty() && post.on) { write("Duet, ") }); addView(button("Ver la actividad", false) { open("actividad") }) }, params().apply { topMargin = dp(20) })
    }
    draw(); post.watcher = { if (screen == "tareas") draw() }; refresh = {}
    if (post.on) Thread { post.refresh(); val s = runCatching { post.sent() }.getOrNull(); if (s != null) runOnUiThread { if (screen == "tareas") { sent = s; draw() } } }.start()
}
private fun MainActivity.bar(n: Int, of: Int, c: Int) = Drawn(this, 0, dp(6)) { k, w, x -> val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0x22FFFFFF; k.drawRoundRect(0f, 0f, w, x, x, x, p); if (n > 0) { p.color = c; k.drawRoundRect(0f, 0f, maxOf(x, w * n / of), x, x, x, p) } }.apply { contentDescription = "$n de $of pasos" }

/** Manda lo elegido por el mismo camino de siempre: primero se lee, después se confirma. */
private fun MainActivity.choose(a: Aviso, o: String) { mind.post.about(a); open("chat"); say(o) }

private fun MainActivity.avisoCard(a: Aviso) = card().apply {
    val c = when (a.kind) { Aviso.Kind.IMPORTANTE -> Aviso.Status.LISTO_RESPONDER.color; Aviso.Kind.RESPUESTA -> Aviso.Status.RESUELTA.color; else -> gold }
    addView(row().apply { addView(badge(when (a.kind) { Aviso.Kind.SUGERENCIA -> "Sugerencia"; Aviso.Kind.IMPORTANTE -> "Importante"; Aviso.Kind.RESUMEN -> "Resumen"; Aviso.Kind.RESPUESTA -> "Te contestó"; else -> "Pendiente" }, c)); addView(View(this@avisoCard), LinearLayout.LayoutParams(0, 1, 1f)); addView(label(ago(a.at), 13f, soft)) })
    addView(label(a.title, 17f, cream, bold = true), params().apply { topMargin = dp(8) }); if (a.text != a.title) addView(body(a.text, soft), params().apply { topMargin = dp(2) })
    addView(Flow(this@avisoCard, dp(8)).apply { a.options.forEachIndexed { i, o -> addView(button(o, i == 0) { choose(a, o) }) }; addView(button("Listo", false) { mind.post.seen(a) }) }, params().apply { topMargin = dp(12) })
}

internal fun MainActivity.task(id: String): View = page("", "") {
    removeAllViews(); val box = column(); addView(box, params())
    fun draw() {
        val a = mind.post.get(id); box.removeAllViews(); if (a == null) { root.post { if (screen == "tarea:$id") open("tareas") }; return }
        val s = a.status ?: Aviso.Status.PROXIMA
        box.addView(row().apply { addView(icon(R.drawable.ic_back, "Volver a las tareas") { open("tareas") }.apply { background = ripple(oval(panel, edge)) }, square(48)); addView(View(this@task), LinearLayout.LayoutParams(0, 1, 1f)); addView(badge(s.label, s.color)) }, params())
        box.addView(label(a.title, 26f, cream, bold = true), params().apply { topMargin = dp(14) }); box.addView(body(a.text), params().apply { topMargin = dp(6) })
        if (a.options.isNotEmpty()) box.addView(card().apply { background = round(Tint.mix(ink, gold, 0.20f), 26, gold)
            addView(small("Pregunta")); addView(label(if ("?" in a.text) a.text.substring(maxOf(a.text.lastIndexOf('¿'), 0)) else "¿Qué hacemos?", 18f, cream, bold = true), params().apply { topMargin = dp(2) })
            if (a.why.isNotEmpty()) { val w = label(a.why, 15f, soft).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }; addView(w, params().apply { topMargin = dp(4) }); if (a.why.length > 45) addView(line("Leer más") { w.maxLines = 20 }.apply { setTextColor(sky); setPadding(0, 0, 0, 0) }) }
            addView(Flow(this@task, dp(8)).apply { a.options.forEachIndexed { i, o -> addView(button(o, i == 0) { choose(a, o) }) } }, params().apply { topMargin = dp(12) }) }, params().apply { topMargin = dp(16) })
        if (a.next.isNotEmpty()) box.addView(card().apply { background = round(Tint.mix(panel, s.color, 0.16f), 26); addView(small("Próximo paso")); addView(label(a.next, 17f, cream), params().apply { topMargin = dp(2) }) }, params().apply { topMargin = dp(12) })
        if (a.steps.isNotEmpty()) box.addView(card().apply { val n = a.steps.count { it.state == 2 }
            addView(row().apply { addView(small("Pasos"), LinearLayout.LayoutParams(0, -2, 1f)); addView(label("$n de ${a.steps.size}", 14f, soft)) }); addView(bar(n, a.steps.size, s.color), LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(8); bottomMargin = dp(6) })
            a.steps.forEach { p -> addView(row().apply { minimumHeight = dp(40); contentDescription = "${p.text}. ${listOf("Sin empezar", "En curso", "Hecho")[p.state]}"
                addView(label(listOf("○", "✱", "✓")[p.state], 18f, if (p.state == 0) soft else s.color, bold = true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(28), -2)); addView(label(p.text, 16f, if (p.state == 2) soft else cream), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) }) }) } }, params().apply { topMargin = dp(12) })
        if (s != Aviso.Status.RESUELTA) box.addView(button("Ya lo hice", a.options.isEmpty()) { mind.post.about(a); open("chat"); say("Duet, ya hice lo de «${a.title}»") }, params().apply { topMargin = dp(16) })
        box.addView(button("Preguntarle a Duet", false) { write("Duet, sobre «${a.title}»: ") }, params().apply { topMargin = dp(10) })
        box.addView(label("${ago(a.at)}, de Duet", 13f, soft), params(v = 12))
    }
    draw(); mind.post.watcher = { if (screen == "tarea:$id") draw() }; refresh = {}
}

// ---- Mi día ----

internal fun MainActivity.day(): View = page("Mi día", "") {
    both(this, "dia")
    val shelf = Shelf.get(this@day); val box = column(); addView(box, params()); val known = Charts.forecast(this@day)
    // Con lo último que se supo del clima el cartel ya sale entero, y no hay que rearmarlo a mitad de la animación.
    var sky2 = known?.days?.firstOrNull()?.let { app.ada.movil.core.llm.Weather.line(it, 0) }.orEmpty(); val dark = known?.let(Charts::night) ?: false; var code = known?.days?.firstOrNull()?.code
    fun draw() {
        box.removeAllViews(); val d = shelf.desk; val now = System.currentTimeMillis()
        val plans = d.allPlans.filter { !it.routine }.map { it to it.next(now) }.sortedBy { it.second ?: Long.MAX_VALUE }
        val events = Agenda.day(this@day, 0)
        box.addView(column().apply { background = Mesh(dp(28).toFloat(), live = true, over = code?.let { c -> { k, f, s -> Photo.drift(k, f, Photo.sky(c, dark), s); Photo.shade(k, f, 0x7A0C0A11, 0xB80C0A11.toInt()) } }); setPadding(dp(20), dp(18), dp(20), dp(18))
            addView(label(java.time.format.DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", java.util.Locale("es", "AR")).format(LocalDate.now()).replaceFirstChar { it.uppercase() }, 22f, cream, bold = true))
            val end = LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(); val l = (events.map { (if (it.whole) 0L else it.from) to it.title } + plans.filter { (it.second ?: Long.MAX_VALUE) < end }.map { it.second!! to it.first.name }).sortedBy { it.first }
            if (l.isEmpty()) addView(label("Por ahora no tenés nada con hora.", 16f, 0xFFE6DDEE.toInt()), params().apply { topMargin = dp(6) })
            l.take(6).forEach { (at, t) -> addView(row().apply { minimumHeight = dp(34); addView(label(if (at == 0L) "Hoy" else Agenda.hour(at), 15f, Tint.now.glow, bold = true), LinearLayout.LayoutParams(dp(64), -2)); addView(label(t, 16f, cream).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f)) }) }
            if (sky2.isNotEmpty()) addView(label(Signs.show(sky2), 14f, 0xFFE6DDEE.toInt()), params().apply { topMargin = dp(8) })
            addView(button("Contame mi día", true) { Thread { val t = mind.butler.morning(); runOnUiThread { mind.sparked(t); State.add(Message(false, t)); open("chat"); AdaService.instance?.aloud(t) } }.start() }, params().apply { topMargin = dp(12) }) }, params())
        if (!Agenda.allowed(this@day)) box.addView(line("Sumar mi calendario") { askCalendar() }.apply { setTextColor(sky) }, params().apply { topMargin = dp(4) })
        if (store.city.isEmpty()) box.addView(line("Sumar el clima de mi ciudad") { askCity { open("dia") } }.apply { setTextColor(sky) })

        box.section("Modo"); box.addView(Flow(this@day, dp(8)).apply { Mode.entries.forEach { m -> val on = store.mode == m; addView(label(m.label, 16f, if (on) DARK else cream).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(18), 0, dp(18), 0); isSelected = on; background = ripple(if (on) blend(24) else round(panel, 24, edge)); contentDescription = "Modo ${m.label}. ${m.about}" + if (on) ". Elegido" else ""
            setOnClickListener { toast(mind.butler.use(m)); if (screen == "dia") draw() } }) } }, params()); box.addView(label(store.mode.about, 14f, soft), params(h = 4, v = 6))

        head(box, "Recordatorios", "Nuevo recordatorio") { plan(null, false) }
        if (plans.isEmpty()) box.empty("Decime «recordame mañana a las 9 llamar al banco».")
        val made = store.ready(today()); plans.forEach { (p, at) -> box.addView(item(p.name, if (p.id in made) "Hecho hoy" else p.rhythm(), if (at == null) soft else gold, R.drawable.ic_day) { plan(p, false) }, params().apply { bottomMargin = dp(8) }) }

        head(box, "Rutinas", "Nueva rutina") { plan(null, true) }
        val r = d.allPlans.filter { it.routine }; if (r.isEmpty()) box.empty("Varios pedidos de una: música, el resumen y el modo auto, todo con «arrancá la rutina de la mañana».")
        r.forEach { p -> box.addView(row().apply { addView(item(p.name, "${p.rhythm()}. ${p.steps.size} ${if (p.steps.size == 1) "paso" else "pasos"}", gold, R.drawable.ic_cards) { plan(p, true) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) }); addView(button("Hacer", false) { if (mic()) { open("chat"); AdaService.instance?.routine(p) ?: talk() } else askPermissions() }) }, params().apply { bottomMargin = dp(8) }) }

        head(box, "Listas", "Nueva lista") { jot("Nueva lista", "Compras") { n -> open("lista:$n") } }
        if (d.allLists.isEmpty()) box.empty("Decime «agregá leche a la lista de compras».")
        d.allLists.forEach { (n, l) -> val left = l.count { !it.done }; box.addView(item(n, if (left == 0) "Todo tachado" else "$left sin tachar", gold, R.drawable.ic_tasks) { open("lista:$n") }, params().apply { bottomMargin = dp(8) }) }

        head(box, "Metas", "Nueva meta") { goal(null) }
        if (d.allGoals.isEmpty()) box.empty("Algo grande partido en pasos chicos. Decime «quiero preparar el final de química» y lo armamos.")
        d.allGoals.forEach { g -> val n = g.steps.count { it.done }; box.addView(card().apply { foreground = ripple(round(0, 26)); addView(row().apply { addView(label(g.name, 17f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(label("$n de ${g.steps.size}", 14f, soft)) }); if (g.steps.isNotEmpty()) addView(bar(n, g.steps.size, gold), LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(10); bottomMargin = dp(4) })
            g.steps.forEachIndexed { i, s -> addView(tick(s.text, s.done) { on -> shelf.change { put(g.copy(steps = g.steps.mapIndexed { j, x -> if (i == j) x.copy(done = on) else x })) } }) }; setOnClickListener { goal(g) } }, params().apply { bottomMargin = dp(8) }) }

        head(box, "Notas", "Nueva nota") { jot("Nota nueva", "Qué anoto", lines = true) { shelf.change { note(it) } } }
        val all = d.allNotes.filter { it.kind != "auto" }; if (all.isEmpty()) box.empty("Decime «anotá que la patente es AB 123 CD», o «anotá en mi diario que…».")
        all.take(4).forEach { box.addView(note(it), params().apply { bottomMargin = dp(8) }) }
        if (all.size > 4) box.addView(line("Buscar entre las ${all.size}") { open("notas") }.apply { setTextColor(sky) })
        d.allNotes.firstOrNull { it.kind == "auto" }?.let { box.addView(item("Dónde quedó el auto", "${it.text}. ${ago(it.at)}", gold, R.drawable.ic_car) { sure("¿Borro dónde quedó el auto?") { shelf.change { removeNote(it.id) } } }, params().apply { topMargin = dp(8) }) }

        box.section("Un momento"); box.addView(Flow(this@day, dp(8)).apply { addView(button("Respirar", false) { open("respirar") }); addView(button("Concentrarme", false) { open("foco:") }); addView(button("Modo auto", false) { mind.butler.use(Mode.CAR); open("auto") }); addView(button("Escribir el diario", false) { jot("Diario de hoy", "Cómo fue el día", lines = true) { shelf.change { note(it, "diario") } } }) }, params())
    }
    draw(); shelf.watcher = { if (screen == "dia") draw() }; refresh = {}
    if (mind.weather.ready()) Thread { runCatching { mind.weather.said(0) to mind.weather.days().first().code }.getOrNull()?.let { (t, c) -> Turn.after(box) { if (screen == "dia" && (sky2 != t || code != c)) { sky2 = t; code = c; draw() } } } }.start()
}

private fun MainActivity.head(box: LinearLayout, t: String, add: String, f: () -> Unit) = box.addView(row().apply { addView(label(t, 20f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_plus, add) { f() }, square(48)) }, params().apply { topMargin = dp(20) })
private fun LinearLayout.empty(t: String) { val a = context as MainActivity; addView(a.label(t, 15f, a.soft), a.params(v = 2)) }
private fun MainActivity.item(name: String, about: String, c: Int, img: Int, f: () -> Unit) = row().apply { minimumHeight = dp(64); setPadding(dp(14), dp(8), dp(14), dp(8)); background = ripple(round(panel, 20)); contentDescription = "$name. $about"
    addView(ImageView(this@item).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(c) }, square(24)); addView(column().apply { addView(label(name, 16f, cream).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(label(about, 14f, soft).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }); setOnClickListener { f() } }
private fun MainActivity.tick(t: String, on: Boolean, f: (Boolean) -> Unit) = row().apply { minimumHeight = dp(48); isSelected = on; contentDescription = "$t. ${if (on) "Hecho" else "Sin hacer"}"; background = ripple(round(0, 14))
    addView(ImageView(this@tick).apply { background = if (on) blend(9) else round(0, 9, soft); if (on) { setImageResource(R.drawable.ic_check); imageTintList = ColorStateList.valueOf(DARK) } }, square(24)); addView(label(t, 16f, if (on) soft else cream).apply { if (on) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }); setOnClickListener { f(!on) } }
private fun MainActivity.note(n: Note) = card().apply { foreground = ripple(round(0, 26)); addView(label((if (n.kind == "diario") "Diario, " else "") + ago(n.at).let { if (n.kind == "diario") it.replaceFirstChar { c -> c.lowercase() } else it }, 13f, soft)); addView(label(n.text, 16f, cream).apply { maxLines = 6; ellipsize = android.text.TextUtils.TruncateAt.END })
    setOnClickListener { val s = Shelf.get(this@note); pick("Nota", listOf("Leer entera" to { Popup(this@note).setMessage(n.text).setPositiveButton("Cerrar", null).show(); Unit }, "Compartir" to { go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, n.text), null)) },
        "Pasarla a un recordatorio" to { plan(Plan("", n.text.take(80), -1), false) }, "Borrar" to { sure("¿Borro esta nota?") { s.change { removeNote(n.id) }; if (screen == "notas") open("notas") } })) } }

/** Crear o cambiar un recordatorio o una rutina. */
private fun MainActivity.plan(old: Plan?, routine: Boolean) = panel(if (old == null || old.id.isEmpty()) (if (routine) "Rutina nueva" else "Recordatorio nuevo") else if (routine) "Cambiar rutina" else "Cambiar recordatorio") { d ->
    val shelf = Shelf.get(this@plan); val now = LocalDateTime.now()
    var minute = old?.minute ?: if (routine) -1 else (now.hour * 60 + 60) % 1440; if (!routine && minute < 0) minute = (now.hour * 60 + 60) % 1440
    var days = old?.days ?: emptySet(); var date = old?.date?.takeIf { it >= 0 } ?: (today() + if (minute <= now.hour * 60 + now.minute) 1 else 0)
    val box = column().apply { setPadding(dp(12), 0, dp(12), 0) }; addView(box)
    val name = box.input(if (routine) "Cómo se llama" else "Qué te recuerdo", if (routine) "La mañana" else "Llamar al banco", old?.name.orEmpty()).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
    val steps = if (routine) box.input("Qué hago, un pedido por renglón", "Modo casa\nPoné música tranquila\nResumen del día", old?.steps.orEmpty().joinToString("\n")).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; minLines = 3; gravity = Gravity.TOP } else null
    val time = column(); box.addView(time, params().apply { topMargin = dp(8) })
    fun draw() { time.removeAllViews()
        time.addView(entry("Hora", if (minute < 0) "Cuando lo pida" else Habits.clock(minute)) { TimePickerDialog(this@plan, { _, a, b -> minute = a * 60 + b; draw() }, if (minute < 0) 8 else minute / 60, if (minute < 0) 0 else minute % 60, true).show() })
        if (minute >= 0) { if (days.isEmpty() && !routine) time.addView(entry("Día", When.days(days, date, today())) { val t = LocalDate.ofEpochDay(date); DatePickerDialog(this@plan, { _, y, m, x -> date = LocalDate.of(y, m + 1, x).toEpochDay(); draw() }, t.year, t.monthValue - 1, t.dayOfMonth).show() })
            time.addView(label(if (routine) "Qué días" else "Repetir", 14f, soft), params(h = 12, v = 4)); time.addView(week(days) { days = it; draw() }, params(h = 8))
            if (routine) time.addView(line("Sin hora, solo cuando la pida") { minute = -1; draw() }.apply { setTextColor(sky) }) } }
    draw()
    box.addView(button("Guardar", true) {
        val n = name.text.toString().trim(); val s = steps?.text?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(12).orEmpty(); if (n.isEmpty()) { toast(if (routine) "Falta el nombre" else "Falta qué recordarte"); return@button }
        if (routine && s.isEmpty()) { toast("Escribí al menos un pedido"); return@button }; if (routine && minute >= 0 && days.isEmpty()) days = (1..7).toSet()
        val p = Plan(old?.id.orEmpty(), n.take(120), minute, days, if (days.isEmpty() && minute >= 0) date else -1, s); if (!routine && p.next(System.currentTimeMillis()) == null) { toast("Esa hora ya pasó"); return@button }
        shelf.change { put(p) }; d.dismiss() }, params().apply { topMargin = dp(14) })
    if (old != null && old.id.isNotEmpty()) box.addView(line("Borrar") { d.dismiss(); sure("¿Borro «${old.name}»?") { shelf.change { removePlan(old.id) } } }.apply { setTextColor(bad) })
}
private fun MainActivity.week(days: Set<Int>, f: (Set<Int>) -> Unit) = row().apply { "LMMJVSD".forEachIndexed { i, l -> val on = i + 1 in days; addView(label("$l", 16f, if (on) DARK else soft, bold = true).apply { gravity = Gravity.CENTER; isSelected = on; background = ripple(if (on) blend(16) else round(panel, 16)); contentDescription = java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "AR")) + if (on) ", sí" else ", no"
    setOnClickListener { f(if (on) days - (i + 1) else days + (i + 1)) } }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (i < 6) rightMargin = dp(5) }) } }

private fun MainActivity.goal(g: Goal?) = panel(if (g == null) "Meta nueva" else "Cambiar meta") { d -> val s = Shelf.get(this@goal); val box = column().apply { setPadding(dp(12), 0, dp(12), 0) }; addView(box)
    val name = box.input("Qué querés lograr", "Preparar el final de química", g?.name.orEmpty()); val steps = box.input("Pasos, uno por renglón", "Resumir la unidad 1\nHacer dos parciales viejos", g?.steps.orEmpty().joinToString("\n") { it.text }).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; minLines = 3; gravity = Gravity.TOP }
    box.addView(button("Guardar", true) { val n = name.text.toString().trim(); if (n.isEmpty()) { toast("Falta la meta"); return@button }; s.change { put(Goal(g?.id.orEmpty(), n.take(120), steps.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(30).map { t -> Item(t, g?.steps?.firstOrNull { it.text == t }?.done == true) }, g?.until ?: -1)) }; d.dismiss() }, params().apply { topMargin = dp(14) })
    box.addView(line("Pensar los pasos con vos") { d.dismiss(); open("chat"); say("Ayudame a partir en pasos chicos esta meta y guardala: ${name.text.toString().ifBlank { g?.name ?: "todavía no sé cuál, preguntame" }}") }.apply { setTextColor(sky) })
    if (g != null) box.addView(line("Borrar") { d.dismiss(); sure("¿Borro la meta «${g.name}»?") { s.change { removeGoal(g.id) } } }.apply { setTextColor(bad) }) }

internal fun MainActivity.list(name: String): View = page(Shelf.get(this).desk.listName(name), "") {
    val s = Shelf.get(this@list); val n = s.desk.listName(name); val e = field("Sumar algo", "").apply { contentDescription = "Sumar algo a $n"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE }
    fun add() { val t = e.text.toString().split(',').filter { it.isNotBlank() }; if (t.isNotEmpty()) { e.setText(""); s.change { add(n, t) } } }
    e.setOnEditorActionListener { _, _, _ -> add(); true }; addView(row().apply { addView(e, LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_plus, "Sumar") { add() }, square(48)) }, params()); val box = column(); addView(box, params().apply { topMargin = dp(10) })
    fun draw() { box.removeAllViews(); val l = s.desk.allLists[n].orEmpty(); l.sortedBy { it.done }.forEach { i -> box.addView(tick(i.text, i.done) { on -> s.change { strike(n, i.text, on) } }.apply { setOnLongClickListener { sure("¿Saco «${i.text}» de la lista?", "Sacar") { s.change { drop(n, i.text) } }; true } }) }
        if (l.isNotEmpty()) box.addView(Flow(this@list, dp(8)).apply { if (l.any { it.done }) addView(button("Sacar lo tachado", false) { s.change { clear(n, true) } }); addView(button("Compartir", false) { go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, n + "\n" + l.filter { !it.done }.joinToString("\n") { "- ${it.text}" }), null)) }); addView(button("Borrar la lista", false) { sure("¿Borro la lista de ${n.lowercase()}?") { s.change { clear(n, false) }; open("dia") } }) }, params().apply { topMargin = dp(14) }) }
    draw(); s.watcher = { if (screen == "lista:$name") draw() }; refresh = {}
}

internal fun MainActivity.notes(): View = page("Notas", "") { val s = Shelf.get(this@notes); val q = field("Buscar", Shown.notes).apply { contentDescription = "Buscar en las notas" }; addView(q, params()); val box = column(); addView(box, params().apply { topMargin = dp(12) })
    fun draw() { box.removeAllViews(); val l = s.desk.findNotes(Shown.notes); if (l.isEmpty()) box.empty("No encontré ninguna."); l.take(60).forEach { box.addView(note(it), params().apply { bottomMargin = dp(8) }) } }
    typing(q) { Shown.notes = it; draw() }; draw(); s.watcher = { if (screen == "notas") draw() }; refresh = {} }
internal fun typing(e: EditText, f: (String) -> Unit) = e.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(x: android.text.Editable?) = f(e.text.toString()); override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}; override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {} })

// ---- Buscar, guardados, memoria y registro ----

internal fun MainActivity.find(): View = page("Buscar", "En todas tus charlas, sin mandar nada a ningún lado.") { val q = field("Una palabra o dos", "").apply { contentDescription = "Buscar en las charlas" }; addView(q, params()); val box = column(); addView(box, params().apply { topMargin = dp(12) }); var round = 0
    typing(q) { t -> val r = ++round; q.postDelayed({ if (r == round) Thread { val w = t.trim(); val l = if (w.length < 3) emptyList() else mind.db.find(w); val names = mind.db.chats().associate { it.id to it.title }; runOnUiThread { if (screen == "buscar" && r == round) { box.removeAllViews(); if (w.length > 2 && l.isEmpty()) box.empty("No encontré nada con eso.")
        l.forEach { m -> box.addView(card().apply { foreground = ripple(round(0, 26)); addView(row().apply { addView(label(names[m.chat] ?: "Charla", 14f, gold, bold = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f)); addView(label(ago(m.at), 13f, soft)) }); addView(label((if (m.role == "user") "Vos: " else "") + around(Attach.said(m.text), w), 16f, cream)); setOnClickListener { visit(m.chat) } }, params().apply { bottomMargin = dp(8) }) } } } }.start() }, 250) }
    q.requestFocus(); refresh = {} }
private fun around(t: String, w: String): String { val i = Wake.plain(t).indexOf(Wake.plain(w.split(' ')[0])); if (i < 0 || t.length < 160) return t.take(160); val a = maxOf(0, i - 60); return (if (a > 0) "…" else "") + t.substring(a, minOf(t.length, a + 160)).trim() + "…" }

internal fun MainActivity.kept(): View = page("Favoritos", "Los mensajes que marcaste para tener a mano.") { val box = column(); addView(box, params()); refresh = {}
    Thread { val l = mind.db.kept(); runOnUiThread { if (screen == "guardados") { if (l.isEmpty()) box.empty("Mantené apretado un mensaje y elegí «Guardar»."); l.forEach { m -> box.addView(card().apply { foreground = ripple(round(0, 26)); addView(label(ago(m.at), 13f, soft)); addView(body(Attach.said(SentenceCutter.unstamp(m.text)))); setOnClickListener { visit(m.chat) } }, params().apply { bottomMargin = dp(8) }) } } } }.start() }

internal fun MainActivity.memory(): View = page("Lo que sé de vos", "Lo uso para no preguntarte dos veces. Tocá algo para corregirlo o que lo olvide.") { val box = column(); addView(box, params())
    fun set(l: List<String>) { store.memories = l; mind.sync.soon(); mind.reload() }
    fun draw() { box.removeAllViews(); if (store.memories.isEmpty()) box.empty("Todavía nada. Decime «acordate de que…» y queda acá.")
        Topics.group(store.memories).forEach { (t, l) -> box.section(t); l.forEach { m -> box.addView(row().apply { minimumHeight = dp(52); setPadding(dp(14), dp(8), dp(6), dp(8)); background = ripple(round(panel, 18)); addView(label(m, 16f, cream), LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_close, "Olvidar: $m") { set(store.memories - m); draw(); toast("Listo, lo olvidé") }, square(48)); setOnClickListener { jot("Corregir", "Qué recuerdo", m, lines = true) { n -> set(store.memories.map { if (it == m) n else it }); draw() } } }, params().apply { bottomMargin = dp(8) }) } }
        box.addView(Flow(this@memory, dp(8)).apply { addView(button("Agregar algo", true) { jot("Qué tengo que saber", "Soy alérgico al maní", lines = true) { set((store.memories + it).distinct().takeLast(80)); draw() } }); if (store.memories.isNotEmpty()) addView(button("Borrar todo", false) { sure("¿Borro todo lo que recuerdo de vos?") { set(emptyList()); draw() } }) }, params().apply { topMargin = dp(18) }) }
    draw(); refresh = {} }

/** Lo que hizo sola en el teléfono, arriba de los encargos. */
internal fun MainActivity.did(box: LinearLayout) { val l = Shelf.get(this).desk.log.reversed(); if (l.isEmpty()) return; box.section("Lo que hice en el teléfono"); val c = card(); box.addView(c, params())
    l.take(25).forEach { d -> c.addView(row().apply { minimumHeight = dp(40); addView(label(d.what, 15f, cream), LinearLayout.LayoutParams(0, -2, 1f)); addView(label(ago(d.at), 13f, soft), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) }) }) }
    Shelf.get(this).undo?.let { (w, f) -> box.addView(button("Deshacer lo último", false) { f(); Shelf.get(this).undo = null; toast("Deshice: $w"); open(screen) }, params().apply { topMargin = dp(10) }) } }

// ---- Auto, respirar y concentrarse ----

/** Pantalla llena, sin barra de abajo. */
private fun MainActivity.full(fill: LinearLayout.() -> Unit): View { val c = column().apply { gravity = Gravity.CENTER_HORIZONTAL; fill() }; fit = { c.setPadding(dp(20), top + dp(16), dp(20), dp(20)) }; c.keepScreenOn = true; return android.widget.ScrollView(this).apply { isFillViewport = true; addView(c) } }

internal fun MainActivity.car(): View = full {
    addView(row().apply { addView(label("Modo auto", 26f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Salir", false) { mind.butler.use(Mode.NORMAL); open("chat") }) }, params())
    val state = label("", 22f, cream).apply { gravity = Gravity.CENTER; minLines = 2; maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; val main = icon(R.drawable.ic_mic, "Hablar") { if (active(State.now)) AdaService.instance?.interrupt() else talk() }.apply { background = ripple(blend(100)); imageTintList = ColorStateList.valueOf(DARK); scaleX = 1f; scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(dp(58), dp(58), dp(58), dp(58)) }
    addView(state, params().apply { topMargin = dp(16) }); addView(main, LinearLayout.LayoutParams(dp(196), dp(196)).apply { topMargin = dp(14); bottomMargin = dp(22) })
    fun two(vararg l: Pair<String, () -> Unit>) = addView(row().apply { l.forEachIndexed { i, (t, f) -> addView(label(t, 20f, cream, bold = true).apply { gravity = Gravity.CENTER; background = ripple(round(panel, 26, edge)); setPadding(dp(8), 0, dp(8), 0); setOnClickListener { f() } }, LinearLayout.LayoutParams(0, dp(92), 1f).apply { if (i == 0) rightMargin = dp(12) }) } }, params().apply { bottomMargin = dp(12) })
    fun music(a: String) = runCatching { mind.phone.run("musica", org.json.JSONObject().put("accion", a)) }.onFailure { toast(it.message.orEmpty()) }.let {}
    two("Pausar" to { music("pausar") }, "Seguir" to { music("reproducir") }); two("Tema siguiente" to { music("siguiente") }, "Qué me perdí" to { say("¿Qué me perdí?") }); two("Dónde estacioné" to { say("¿Dónde estacioné?") }, "Mi día" to { say("¿Qué tengo hoy?") })
    refresh = { s -> val on = active(s); main.setImageResource(if (on) R.drawable.ic_stop else R.drawable.ic_mic); main.contentDescription = if (on) "Parar" else "Hablar"; state.text = when (s.phase) { Phase.LISTENING -> "Te escucho…"; Phase.THINKING -> "Pensando…"; Phase.SPEAKING -> s.saying.ifEmpty { s.line }; Phase.OFF -> "Estoy apagada. Tocá para despertarme."; Phase.LOADING -> "Despertándome…"; else -> "Tocá o llamame" } }
}

internal fun MainActivity.breathe(): View = full {
    addView(row().apply { addView(label("Respirar", 26f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Listo", false) { open("dia") }) }, params())
    val say = label("", 26f, cream, bold = true).apply { gravity = Gravity.CENTER }; val count = label("", 16f, soft).apply { gravity = Gravity.CENTER }; var size = 0.45f
    val ring = Drawn(this@breathe, dp(300), dp(300)) { k, w, _ -> val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = w / 2 * size; val t = Tint.now
        p.shader = android.graphics.RadialGradient(w / 2, w / 2, w / 2 * minOf(1f, size + 0.12f), intArrayOf(0, Tint.alpha(t.main, 0x50), 0), floatArrayOf(0.55f, 0.82f, 1f), android.graphics.Shader.TileMode.CLAMP); k.drawCircle(w / 2, w / 2, w / 2, p)
        p.shader = android.graphics.LinearGradient(0f, 0f, w, w, t.glow, t.deep, android.graphics.Shader.TileMode.CLAMP); p.style = Paint.Style.STROKE; p.strokeWidth = dp(12).toFloat(); k.drawCircle(w / 2, w / 2, r - dp(8), p) }
    addView(FrameLayout(this@breathe).apply { addView(ring, FrameLayout.LayoutParams(dp(300), dp(300))); addView(say, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)) }, LinearLayout.LayoutParams(dp(300), dp(300)).apply { topMargin = dp(60); bottomMargin = dp(24) }); addView(count, params())
    // Cuatro para tomar aire, cuatro de pausa y seis para soltarlo.
    val start = android.os.SystemClock.uptimeMillis(); var last = ""; val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f; refresh = {}
    val go = object : Runnable { override fun run() { if (screen != "respirar" || !MainActivity.visible) return; val t = (android.os.SystemClock.uptimeMillis() - start) / 1000f; val n = (t / 14).toInt(); val x = t % 14
        if (n >= 6) { say.text = "Muy bien"; count.text = "Seis respiraciones. ¿Cómo quedaste?"; return }
        size = if (still) 0.8f else if (x < 4) 0.45f + 0.5f * ease(x / 4) else if (x < 8) 0.95f else 0.95f - 0.5f * ease((x - 8) / 6); val w = if (x < 4) "Inhalá" else if (x < 8) "Sostené" else "Soltá"
        if (w != last) { last = w; say.text = w; count.text = "Respiración ${n + 1} de 6"; say.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }; ring.invalidate(); ring.postDelayed(this, if (still) 200 else 33) } }
    ring.post(go)
}
private fun ease(x: Float) = (1 - Math.cos(x * Math.PI).toFloat()) / 2

internal fun MainActivity.focus(id: String): View = full {
    val h = Book.get(this@focus).habits.get(id); if (Focus.over()) Focus.stop(this@focus); if (Focus.on && Focus.id != id) Focus.stop(this@focus); Focus.pick(id, h?.name ?: "Concentración", h?.mins?.takeIf { it > 0 } ?: 25)
    addView(row().apply { addView(label(h?.name ?: "Concentrarme", 26f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Cerrar", false) { open(if (h == null) "dia" else "habito:$id") }) }, params())
    val left = label("", 52f, cream, bold = true).apply { gravity = Gravity.CENTER }; var share = 0f; val dial = Drawn(this@focus, dp(280), dp(280)) { k, w, _ -> Look.dial(k, w, share, Tint.now.glow, Tint.now.main) }
    addView(FrameLayout(this@focus).apply { addView(dial, FrameLayout.LayoutParams(dp(280), dp(280))); addView(left, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)) }, LinearLayout.LayoutParams(dp(280), dp(280)).apply { topMargin = dp(48); bottomMargin = dp(24) })
    val pick = Flow(this@focus, dp(8)); addView(pick, params()); val main = button("Empezar", true) {}; addView(main, params().apply { topMargin = dp(16) }); addView(label("Mientras corre no te saco charla. Si salís, sigue al lado de la cámara y te aviso al terminar.", 14f, soft).apply { gravity = Gravity.CENTER }, params().apply { topMargin = dp(10) })
    fun draw() { val on = Focus.on; val ms = Focus.left(); left.text = "%d:%02d".format(ms / 60_000, ms / 1000 % 60); share = Focus.share(); dial.invalidate(); main.text = if (on) "Parar" else "Empezar"; pick.visibility = if (on) View.GONE else View.VISIBLE }
    listOf(5, 10, 15, 25, 45).forEach { m -> pick.addView(button("$m min", false) { Focus.mins = m; draw() }) }
    val go = object : Runnable { override fun run() { if (screen != "foco:$id") return; draw(); if (Focus.over()) { Focus.stop(this@focus); main.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); if (h != null && Book.get(this@focus).habits.left().any { it.id == id }) toast(Book.get(this@focus).check(h)) else toast("Terminaste"); draw(); return }; if (Focus.on) dial.postDelayed(this, 500) } }
    main.setOnClickListener { if (Focus.on) Focus.stop(this@focus) else Focus.start(this@focus); dial.removeCallbacks(go); dial.post(go) }
    draw(); refresh = {}; if (Focus.on) dial.post(go)
}

// ---- Permisos y datos que hacen falta ----

internal fun MainActivity.askCalendar() { store.calendar = true; Reminders.schedule(this); if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 7) else open(screen) }
internal fun MainActivity.askCity(done: () -> Unit) = jot("Tu ciudad", "Rosario", store.city.substringBefore('|')) { t -> toast("Buscando…"); Thread { val r = runCatching { mind.weather.find(t) }; runOnUiThread { val c = r.getOrNull(); if (c != null) { store.city = c; done() } else toast(r.exceptionOrNull()?.message ?: "No encontré esa ciudad") } }.start() }

/** La primera vez: qué puede hacer, en cuatro pasos. */
internal fun MainActivity.tour(at: Int = 0) { store.toured = true
    val l = listOf(Triple("Llamame cuando quieras", "Decí «Che, ADA» y pedime algo, estés donde estés. Para cortar, despedite.", R.drawable.ic_mic), Triple("Tu día, en un lugar", "Recordatorios, rutinas, listas y metas están en Mi día. Decime «recordame mañana a las 9…» y listo.", R.drawable.ic_day),
        Triple("Duet y yo", "Si armás el puente, te cuento lo que Duet te dejó. Y si le querés decir algo, te leo el mensaje y lo mando solo cuando me decís que sí.", R.drawable.ic_tasks), Triple("Vos mandás", "Todo se apaga en Ajustes, tiene horario de silencio, y podés ver y borrar lo que sé de vos.", R.drawable.ic_settings))
    val (t, about, img) = l[at]; panel(t) { d -> addView(ImageView(this@tour).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(gold) }, square(56).apply { leftMargin = dp(12); topMargin = dp(6) }); addView(label(about, 17f, cream), params(h = 12, v = 12)); addView(row().apply { addView(label("${at + 1} de ${l.size}", 14f, soft), LinearLayout.LayoutParams(0, -2, 1f)); if (at < l.size - 1) addView(button("Saltar", false) { d.dismiss() }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) }); addView(button(if (at < l.size - 1) "Seguir" else "Empezar", true) { d.dismiss(); if (at < l.size - 1) tour(at + 1) }) }, params(h = 12)) } }
