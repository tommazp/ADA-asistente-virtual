package app.ada.movil

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.text.format.DateUtils
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import app.ada.movil.core.Tint
import app.ada.movil.core.Attach
import app.ada.movil.core.Make
import kotlin.math.abs

/** La raíz de la app: debajo la pantalla, y a la izquierda un panel que se abre y se cierra arrastrándolo con el dedo. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class Slider(c: Context, /** Arma lo que va adentro, cada vez que se abre. */ private val fill: (FrameLayout) -> Unit) : FrameLayout(c) {
    private val shade = View(c).apply { setBackgroundColor(Color.BLACK); alpha = 0f; visibility = GONE; contentDescription = "Cerrar el menú"; setOnClickListener { close() } }
    val side = FrameLayout(c).apply { visibility = GONE; isClickable = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }
    private val slop = ViewConfiguration.get(c).scaledTouchSlop; private val fling = ViewConfiguration.get(c).scaledMinimumFlingVelocity * 6
    private val wide get() = minOf((width * 0.86f).toInt(), (340 * resources.displayMetrics.density).toInt()).coerceAtLeast(1)
    /** De 0, cerrado, a 1, abierto. */
    private var at = 0f
    private var x0 = 0f; private var y0 = 0f; private var from = 0f; private var dragging = false; private var speed: VelocityTracker? = null
    var isOpen = false; private set
    /** La pantalla que se ve. */
    var now: View? = null
    /** Lo del panel que aparece subiendo cuando el panel ya entró. */
    var rise: List<View> = emptyList()
    private val dense = resources.displayMetrics.density

    init { addView(shade, LayoutParams(-1, -1)); addView(side, LayoutParams(1, -1)) }

    /** Cambia la pantalla de abajo sin tocar el panel. */
    fun page(v: View) { addView(v, 0, LayoutParams(-1, -1)); if (at > 0f) behind(v) }
    fun clear() { for (i in childCount - 1 downTo 0) getChildAt(i).let { if (it !== shade && it !== side) removeViewAt(i) } }

    private fun place(v: Float) {
        at = v.coerceIn(0f, 1f); val w = wide
        if (side.layoutParams.width != w) { side.layoutParams.width = w; side.requestLayout() }
        side.translationX = (at - 1) * w; shade.alpha = at * 0.5f
        for (i in 0 until childCount) getChildAt(i).let { if (it !== shade && it !== side) behind(it) }
        rise.forEachIndexed { i, v -> val t = ((at - 0.5f - 0.2f * i / rise.size) / 0.3f).coerceIn(0f, 1f); v.alpha = t; v.translationY = (1 - t) * 26 * dense }
        (if (at > 0f) VISIBLE else GONE).let { shade.visibility = it; side.visibility = it }
    }
    /** Lo de atrás se corre un poco y queda fuera de foco, igual que con las hojas. */
    private fun behind(v: View) { v.translationX = at * 30 * dense; if (android.os.Build.VERSION.SDK_INT < 31) return; val b = (at * 7).toInt() * 2 * dense
        if (v.getTag(R.id.foco) == b) return; v.setTag(R.id.foco, b); v.setRenderEffect(if (b < 1f) null else android.graphics.RenderEffect.createBlurEffect(b, b, android.graphics.Shader.TileMode.CLAMP)) }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); if (isOpen || side.visibility == VISIBLE) post { place(if (isOpen) 1f else 0f) } }

    private var moving: android.animation.ValueAnimator? = null
    private fun settle(open: Boolean) {
        moving?.cancel(); val was = isOpen; isOpen = open
        moving = android.animation.ValueAnimator.ofFloat(at, if (open) 1f else 0f).apply { duration = if (open) 420 else 260; interpolator = if (open) android.view.animation.PathInterpolator(0.2f, 0.85f, 0.2f, 1f) else DecelerateInterpolator(); addUpdateListener { place(it.animatedValue as Float) }; start() }
        if (open && !was) side.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED)
    }
    fun open() { if (!isOpen) { fill(side); bring(); settle(true) } }
    fun close() { settle(false) }
    private fun bring() { bringChildToFront(shade); bringChildToFront(side) }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; from = at; dragging = false; speed?.recycle(); speed = VelocityTracker.obtain().also { it.addMovement(e) } }
            MotionEvent.ACTION_MOVE -> {
                speed?.addMovement(e); val dx = e.x - x0; val dy = e.y - y0
                // Tiene que ser claramente hacia el costado, para no robarle el gesto al que sube y baja la charla.
                if (!dragging && abs(dx) > slop * 1.6f && abs(dx) > abs(dy) * 1.8f && (if (isOpen) dx < 0 else dx > 0)) { dragging = true; x0 = e.x; if (!isOpen) { fill(side); bring() }; moving?.cancel(); return true }
            }
        }
        return dragging
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!dragging) return super.onTouchEvent(e)
        speed?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> place(from + (e.x - x0) / wide)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { dragging = false; val v = speed?.run { computeCurrentVelocity(1000); xVelocity } ?: 0f; settle(if (abs(v) > fling) v > 0 else at > 0.5f) }
        }
        return true
    }
}

/** Si se ven todas las charlas o solo las últimas. */
private object Fold { var all = false }

/** Lo que va en el panel: charla nueva, buscar, las guardadas y las charlas. Abajo, apagar y ajustes. */
internal fun MainActivity.sidebar(box: FrameLayout) {
    // Con nombre propio: adentro de cada vista, «top» es otra cosa y el título quedaba debajo de la hora.
    val glass = 0x17FFFFFF; val rim = 0x24FFFFFF; val list = column().apply { setPadding(dp(10), 0, dp(10), dp(16)) }
    fun leave(f: () -> Unit) { slider.close(); f() }
    fun item(t: String, img: Int, f: () -> Unit) = row().apply {
        minimumHeight = dp(56); setPadding(dp(12), 0, dp(12), 0); background = ripple(round(0, 16)); contentDescription = t; setOnClickListener { leave(f) }
        addView(tile(img, 36), square(36)); addView(label(t, 17f, cream), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(14) })
    }
    fun draw() {
        val chats = mind.db.chats(); val here = mind.db.chat; list.removeAllViews()
        list.addView(label("Chats", 15f, soft).apply { setPadding(dp(12), dp(10), dp(12), dp(6)) })
        if (chats.isEmpty()) list.addView(label("Lo que hablemos va quedando acá.", 15f, soft).apply { setPadding(dp(12), dp(4), dp(12), dp(8)) })
        (if (Fold.all) chats else chats.take(20)).forEach { c -> list.addView(row().apply {
            val on = c.id == here; minimumHeight = dp(56); setPadding(dp(12), dp(4), 0, dp(4)); background = ripple(if (on) round(0x24FFFFFF, 18, rim) else round(0, 16)); isSelected = on
            val date = if (System.currentTimeMillis() - c.at < 60_000) "Recién" else DateUtils.getRelativeTimeSpanString(c.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(); contentDescription = "${c.title}. $date" + if (on) ". Abierta" else ""
            addView(column().apply { addView(label(c.title, 16f, cream).apply { if (c.pinned) { setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_pin_s, 0, 0, 0); compoundDrawablePadding = dp(6); compoundDrawableTintList = ColorStateList.valueOf(gold) }; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(label(date, 13f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label("⋮", 22f, soft).apply { gravity = Gravity.CENTER; contentDescription = "Opciones de ${c.title}"; background = ripple(oval(0)); setOnClickListener { manage(c) { draw() } } }, square(48))
            setOnClickListener { leave { visit(c.id) } }; setOnLongClickListener { manage(c) { draw() }; true }
        }, params().apply { topMargin = dp(2) }) }
        if (chats.size > 20) list.addView(line(if (Fold.all) "Ver menos" else "Ver las ${chats.size}") { Fold.all = !Fold.all; draw() }.apply { setTextColor(sky) })
    }
    draw(); box.removeAllViews()
    // La misma hoja que sube desde abajo, pero de costado: suelta de los bordes, con la luz que se mueve en el fondo.
    val card = FrameLayout(this).apply { background = Glow(dp(30).toFloat(), 0xFB17131E.toInt(), edge, resources.displayMetrics.density, 1.9f); clipToOutline = true }
    box.addView(card, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(8), this@sidebar.top + dp(6), 0, dp(8)) })
    card.addView(View(this).apply { background = round(0x59FFFFFF, 2); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, FrameLayout.LayoutParams(dp(4), dp(38), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(6) })
    card.addView(column().apply {
        setPadding(0, dp(16), 0, dp(8))
        addView(row().apply { setPadding(dp(22), 0, dp(10), dp(8)); addView(FrameLayout(this@sidebar).apply { addView(Brand.lockup(this@sidebar, dp(40).toFloat()), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL)) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_close, "Cerrar el menú") { slider.close() }, square(48)) }, params())
        addView(row().apply {
            gravity = Gravity.CENTER; minimumHeight = dp(52); background = ripple(blend(26)); contentDescription = "Nuevo chat"; setOnClickListener { leave { fresh() } }
            addView(ImageView(this@sidebar).apply { setImageResource(R.drawable.ic_new); imageTintList = ColorStateList.valueOf(0xFF1D0A22.toInt()) }, square(22)); addView(label("Nuevo chat", 17f, 0xFF1D0A22.toInt()), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
        }, params(h = 16, v = 8))
        addView(row().apply {
            addView(row().apply { gravity = Gravity.CENTER; minimumHeight = dp(52); background = ripple(round(glass, 26, rim)); contentDescription = "Buscar en los chats"; setOnClickListener { leave { open("buscar") } }
                addView(ImageView(this@sidebar).apply { setImageResource(R.drawable.ic_zoom); imageTintList = ColorStateList.valueOf(gold) }, square(22)); addView(label("Buscar", 17f, cream), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) })
            addView(icon(R.drawable.ic_star, "Favoritos") { leave { open("guardados") } }.apply { background = ripple(oval(glass, rim)); imageTintList = ColorStateList.valueOf(gold) }, square(52))
        }, params(h = 16, v = 2))
        addView(ScrollView(this@sidebar).apply { isVerticalScrollBarEnabled = false; addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(6) })
        addView(View(this@sidebar).apply { setBackgroundColor(rim) }, LinearLayout.LayoutParams(-1, dp(1)).apply { setMargins(dp(20), 0, dp(20), dp(4)) })
        addView(if (State.now.phase == Phase.OFF) item("Despertarme", R.drawable.ic_power) { store.on = true; if (mic()) AdaService.send(this@sidebar) else askPermissions() } else item("Apagarme", R.drawable.ic_power) { AdaService.send(this@sidebar, AdaService.STOP) }, params(h = 10))
        addView(item("Ajustes", R.drawable.ic_settings) { open("ajustes") }, params(h = 10))
        slider.rise = (0 until childCount).map(::getChildAt)
    }, FrameLayout.LayoutParams(-1, -1))
}

/** Cambiar de charla corta lo que esté pasando en la anterior. */
private fun MainActivity.switch(f: () -> Unit) { picked.clear(); if (screen != "chat") open("chat") else redraw(); AdaService.instance?.interrupt(); Thread(f).start() }
internal fun MainActivity.fresh() = switch { mind.fresh() }
internal fun MainActivity.visit(id: String) { if (id == mind.db.chat) { if (screen != "chat") open("chat") } else switch { mind.open(id) } }

private fun MainActivity.manage(c: Chat, after: () -> Unit) = pick(c.title, listOf(
    "Abrir" to { slider.close(); visit(c.id) },
    (if (c.pinned) "Soltar" else "Fijar arriba") to { mind.db.pin(c.id, !c.pinned); after() },
    "Cambiar el nombre" to { val f = field("Nombre de la charla", c.title).apply { contentDescription = "Nombre de la charla"; selectAll() }
        Popup(this).setTitle("Cambiar el nombre").setView(FrameLayout(this).apply { setPadding(dp(22), dp(10), dp(22), 0); addView(f) }).setPositiveButton("Guardar") { _, _ -> mind.rename(c.id, f.text.toString()); after() }.setNegativeButton("Cancelar", null).show(); Unit },
    "Guardar en un archivo" to { pick("¿En qué formato?", listOf("PDF" to "pdf", "Word" to "docx", "Texto" to "md").map { (t, e) -> t to { export(Files.clean(c.title).take(50) + ".$e") { mind.export(c.id) } } }) },
    "Borrar" to { Popup(this).setMessage("¿Borrar «${c.title}»${if (mind.sync.signedIn()) ", también de la copia en la nube" else ""}?").setPositiveButton("Borrar") { _, _ -> if (c.id == mind.db.chat) AdaService.instance?.interrupt(); Thread { mind.remove(c.id); runOnUiThread(after) }.start() }.setNegativeButton("Cancelar", null).show(); Unit },
))

/** Arma un archivo y lo deja en Descargas. */
internal fun MainActivity.export(name: String, share: Boolean = false, text: () -> String) { Thread {
    val r = runCatching { val b = Make.build(name, text()); if (share) mind.files.add(name, Files.mime(name), b).first() else mind.files.save(name, b) }
    runOnUiThread { r.onSuccess { if (share) send(it) else toast("Guardado en Descargas, en la carpeta ADA: $it") }.onFailure { Report.note(app.ada.movil.core.Faults.OTHER, "No pude guardar un archivo", it); toast("No pude guardarlo") } }
}.start() }

// ---- Archivos en la charla ----

internal fun kind(name: String) = when (Make.ext(name)) { "xlsx", "xls", "csv", "ods", "tsv" -> R.drawable.ic_file_table; "pptx", "ppt", "odp" -> R.drawable.ic_file_chart; "mp3", "wav", "ogg", "opus", "m4a", "flac", "aac" -> R.drawable.ic_file_audio; "mp4", "mkv", "webm", "mov", "avi", "3gp" -> R.drawable.ic_file_video
    "zip", "rar", "7z", "gz", "tar", "apk", "jar" -> R.drawable.ic_file_zip; "svg", "png", "jpg", "jpeg", "psd" -> R.drawable.ic_file_image; "kt", "java", "py", "js", "ts", "html", "css", "json", "xml", "c", "cpp", "cs", "go", "rs", "php", "sh", "sql", "yml", "yaml" -> R.drawable.ic_file_code; else -> R.drawable.ic_file }

internal fun MainActivity.fileChip(ref: String, open: () -> Unit = { read(ref) }): View = row().apply {
    val name = Attach.name(ref); minimumHeight = dp(56); setPadding(dp(12), dp(6), dp(14), dp(6)); background = ripple(round(0xFF2A2435.toInt(), 16, edge)); contentDescription = "Archivo $name"; setOnClickListener { open() }; setOnLongClickListener { file(ref); true }
    addView(ImageView(this@fileChip).apply { setImageResource(kind(name)); imageTintList = ColorStateList.valueOf(gold) }, square(28))
    addView(column().apply { addView(label(name, 15f, cream).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(label(mind.files.about(ref), 13f, soft).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
}

private fun MainActivity.send(ref: String) { val u = mind.files.uri(ref); go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(Files.mime(Attach.name(ref))).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", u) }, null)) }
internal fun MainActivity.file(ref: String) {
    val f = mind.files.file(ref); val name = Attach.name(ref); if (f == null) { toast("El archivo ya no está"); return }
    pick(name, listOf(
        "Abrir en otra app" to { other(ref) },
        "Compartir" to { send(ref) },
        "Guardar en Descargas" to { Thread { val r = runCatching { mind.files.save(name, f.readBytes()) }; runOnUiThread { toast(if (r.isSuccess) "Guardado en Descargas, en la carpeta ADA" else "No pude guardarlo") } }.start() }))
}

// ---- Errores ----

/** Al fondo de Ajustes: lo que falló aunque no se haya notado, para bajarlo en un documento. */
internal fun MainActivity.faults(body: LinearLayout) {
    val all = Report.all(); val groups = app.ada.movil.core.Faults.group(all); val wishes = all.filter { it.kind == app.ada.movil.core.Faults.WISH }
    body.section("Errores y mejoras")
    body.addView(label("Voy anotando lo que me falla, aunque no lo notes, y lo que me pidas mejorar. Bajalo y pasáselo a quien me arregle. No lleva lo que hablamos ni tus claves.", 14f, soft), params())
    body.addView(column().apply { background = round(panel, 18, edge); setPadding(dp(16), dp(12), dp(16), dp(12))
        addView(row().apply { addView(ImageView(this@faults).apply { setImageResource(R.drawable.ic_bug); imageTintList = ColorStateList.valueOf(gold) }, square(24))
            addView(label(if (groups.isEmpty() && wishes.isEmpty()) "Nada anotado por ahora" else listOfNotNull(groups.size.takeIf { it > 0 }?.let { if (it == 1) "1 error distinto" else "$it errores distintos" }, wishes.size.takeIf { it > 0 }?.let { if (it == 1) "1 mejora pedida" else "$it mejoras pedidas" }).joinToString(" y "), 16f, cream), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }) })
        wishes.takeLast(2).reversed().forEach { addView(label("Mejorar: ${it.what}", 14f, soft), params(v = 4)) }
        groups.take(4).forEach { addView(label("${it.kind}: ${it.what}${if (it.times > 1) " (${it.times} veces)" else ""}", 14f, soft), params(v = 4)) }
    }, params(v = 10))
    body.toggle("Diagnóstico de voz", "Anota cuánto tarda cada parte cuando hablamos y lo suma al informe. Son números, nunca lo que decimos.", store.diagnose) { store.diagnose = it; open("ajustes") }
    if (store.diagnose) body.addView(column().apply { background = round(panel, 18, edge); setPadding(dp(16), dp(12), dp(16), dp(12))
        Report.voice().forEachIndexed { i, (k, v) -> addView(label(k, 14f, soft), params(v = if (i == 0) 0 else 8)); addView(label(v, 16f, cream), params()) } }, params(v = 6))
    val name = { "ADA-informe-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date()) }
    body.addView(Flow(this, dp(8)).apply {
        addView(button("Descargar el informe", true) { export(name() + ".pdf") { Report.document(this@faults, mind) } }); addView(button("Compartirlo", false) { export(name() + ".md", share = true) { Report.document(this@faults, mind) } })
        addView(button("Anotar una mejora", false) { val f = field("Qué te gustaría que haga mejor", "").apply { contentDescription = "Mejora"; isSingleLine = false; maxLines = 6 }
            Popup(this@faults).setTitle("Anotar una mejora").setView(FrameLayout(this@faults).apply { setPadding(dp(22), dp(10), dp(22), 0); addView(f) }).setPositiveButton("Guardar") { _, _ -> if (f.text.isNotBlank()) { Report.note(app.ada.movil.core.Faults.WISH, f.text.toString()); toast("Anotado") } }.setNegativeButton("Cancelar", null).show() })
        if (all.isNotEmpty()) addView(button("Vaciar", false) { Popup(this@faults).setMessage("¿Borro todo lo anotado?").setPositiveButton("Borrar") { _, _ -> Report.clear(); open("ajustes") }.setNegativeButton("Cancelar", null).show() })
    }, params())
}
