package app.ada.movil

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Los archivos de la charla se leen acá mismo, sin bajarlos ni salir de la app. */
object Visor {
    private val NOTES = setOf("md", "markdown"); private val TABLES = setOf("csv", "tsv", "xlsx", "ods")
    private val OTHERS = setOf("mp3", "wav", "ogg", "opus", "m4a", "flac", "aac", "mp4", "mkv", "webm", "mov", "avi", "3gp", "zip", "rar", "7z", "gz", "tar", "apk", "jar", "psd", "doc", "xls", "ppt")
    /** Lo que se puede leer adentro. Lo demás se abre con otra app, como siempre. */
    fun reads(name: String) = Make.ext(name) !in OTHERS
    const val MOST = 400_000
    /** Un pedazo del documento: texto corrido o una tabla. */
    class Part(val text: CharSequence = "", val rows: List<List<String>> = emptyList(), val code: Boolean = false)

    /** Qué hay para mostrar; vacío si no tiene texto. Tarda: va fuera del hilo de la pantalla. */
    fun parts(name: String, f: File, read: String, rich: (String) -> CharSequence): List<Part> {
        val e = Make.ext(name); val raw = if (e in setOf("docx", "pptx", "xlsx", "odt", "ods", "odp", "rtf", "html", "htm", "epub", "pdf")) read else Docs.text(f.readBytes()) ?: read
        val t = raw.replace("\r\n", "\n").replace('\r', '\n').let { if (it.length > MOST) it.take(MOST) + "\n\n… El archivo sigue. Para verlo entero, abrilo en otra app." else it }; if (t.isBlank()) return emptyList()
        if (e in TABLES) { val rows = if (e == "csv") runCatching { Make.rows(t) }.getOrDefault(emptyList()) else t.lines().map { it.split('\t') }; if (rows.count { it.size > 1 } * 2 > rows.size) return listOf(Part(rows = rows)) }
        if (e in NOTES || e in setOf("docx", "odt", "pptx", "odp")) return notes(t).map { p -> if (p.rows.isEmpty()) Part(rich(p.text.toString())) else p }
        return cut(t).map { Part(it, code = e !in setOf("txt", "pdf", "rtf", "html", "htm", "epub", "")) }
    }
    /** Separa las tablas del texto. Lo que está entre ``` queda junto. */
    internal fun notes(t: String): List<Part> { val out = ArrayList<Part>(); val now = StringBuilder(); val table = ArrayList<String>(); var code = false
        fun text() { if (now.isNotBlank()) out += Part(now.toString().trim('\n')); now.clear() }
        fun rows() { if (table.isEmpty()) return; val r = Make.blocks(table.joinToString("\n")).firstOrNull { it.kind == "table" }?.rows.orEmpty(); if (r.isNotEmpty()) { text(); out += Part(rows = r) }; table.clear() }
        for (l in t.lines()) { if (l.trimStart().startsWith("```")) code = !code
            if (!code && l.trim().let { it.startsWith("|") && it.length > 1 }) { table += l; continue }; rows()
            now.append(l).append('\n'); if (now.length > 6000 && !code && l.isBlank()) text() }
        rows(); text(); return out }
    /** En pedazos por renglón: un texto larguísimo de una sola vez trabaría la pantalla. */
    internal fun cut(t: String, size: Int = 6000): List<String> { if (t.length <= size * 2) return listOf(t); val out = ArrayList<String>(); var i = 0
        while (i < t.length) { val end = if (i + size >= t.length) t.length else t.lastIndexOf('\n', i + size).let { if (it <= i) i + size else it }; out += t.substring(i, end); i = if (end < t.length && t[end] == '\n') end + 1 else end }; return out }
}

/** Abre el archivo adentro de la app; si es de los que no se leen, ofrece lo de siempre. */
@SuppressLint("ClickableViewAccessibility")
internal fun MainActivity.read(ref: String) {
    val f = mind.files.file(ref); val name = Attach.name(ref); if (f == null) { toast("El archivo ya no está"); return }; if (!Visor.reads(name)) { file(ref); return }
    val d = Dialog(this, android.R.style.Theme_Material_NoActionBar); var pages: Pages? = null
    val body = FrameLayout(this); val wait = label("Abriendo…", 16f, soft).apply { gravity = Gravity.CENTER }; body.addView(wait, FrameLayout.LayoutParams(-1, -1))
    val root = column().apply { setBackgroundColor(ink)
        addView(row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)); addView(icon(R.drawable.ic_back, "Volver a la charla") { d.dismiss() }, square(48))
            addView(column().apply { addView(label(name, 17f, cream).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }); addView(label(mind.files.about(ref), 13f, soft).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8); rightMargin = dp(8) })
            addView(icon(R.drawable.ic_more, "Compartir, guardar o abrir en otra app") { file(ref) }, square(48)) }, LinearLayout.LayoutParams(-1, -2))
        addView(body, LinearLayout.LayoutParams(-1, 0, 1f)) }
    if (android.os.Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); i } else root.fitsSystemWindows = true
    d.setContentView(root); d.window?.run { setLayout(-1, -1); setBackgroundDrawable(android.graphics.drawable.ColorDrawable(ink)); statusBarColor = ink; navigationBarColor = ink; if (android.os.Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false) }
    fun put(v: View) { body.removeAllViews(); body.addView(v, FrameLayout.LayoutParams(-1, -1)); if (android.animation.ValueAnimator.areAnimatorsEnabled()) { v.alpha = 0f; v.translationY = dp(24).toFloat(); v.animate().alpha(1f).translationY(0f).setDuration(260).start() } }
    fun none(why: String) = put(column().apply { gravity = Gravity.CENTER; setPadding(dp(32), 0, dp(32), 0); addView(label(why, 17f, cream).apply { gravity = Gravity.CENTER }); addView(button("Abrir en otra app", true) { other(ref) }, params(v = 16)) })
    d.setOnDismissListener { pages?.close() }; d.show()
    val size = 16f * store.letters / 100f
    fun text() = Thread { val l = runCatching { Visor.parts(name, f, mind.files.text(ref)) { t -> Rich.of(t, dp(24), soft, sky, true) { u -> Card.address(u)?.let { go(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } } } }.getOrNull()
        runOnUiThread { if (!d.isShowing) return@runOnUiThread; if (l.isNullOrEmpty()) { none("Este archivo no tiene texto que se pueda leer acá."); return@runOnUiThread }
            put(ListView(this).apply { divider = null; selector = android.graphics.drawable.ColorDrawable(0); clipToPadding = false; setPadding(0, dp(8), 0, dp(32)); isVerticalScrollBarEnabled = true; adapter = Leaves(this@read, l, size) }) } }.start()
    if (Make.ext(name) == "pdf") Pages(this, f, { p -> if (d.isShowing) { put(p) } else p.close() }) { text() }.also { pages = it } else text()
}
internal fun MainActivity.other(ref: String) { runCatching { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(mind.files.uri(ref), Files.mime(Attach.name(ref))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { toast("No hay ninguna app para abrirlo") } }

/** Los pedazos del documento, uno abajo del otro. Las tablas se deslizan de costado. */
internal class Leaves(private val a: MainActivity, l: List<Visor.Part>, private val size: Float) : BaseAdapter() {
    // Una tabla larga va de a tandas, con las columnas del mismo ancho en todas.
    internal class Leaf(val part: Visor.Part, val wide: IntArray = IntArray(0), val head: Boolean = false)
    private val pen = Paint().apply { typeface = Face.bold; textSize = size * 0.95f * a.resources.displayMetrics.scaledDensity }
    private val all = l.flatMap { p -> if (p.rows.isEmpty()) listOf(Leaf(p)) else { val n = p.rows.maxOf { it.size }.coerceAtMost(40); val w = IntArray(n) { i -> p.rows.take(300).maxOf { r -> pen.measureText(r.getOrElse(i) { "" }.take(60)) }.toInt().coerceIn(a.dp(36), a.dp(220)) + a.dp(24) }; p.rows.chunked(40).mapIndexed { i, r -> Leaf(Visor.Part(rows = r), w, i == 0) } } }
    override fun getCount() = all.size; override fun getItem(i: Int) = all[i]; override fun getItemId(i: Int) = i.toLong(); override fun isEnabled(i: Int) = false; override fun areAllItemsEnabled() = false
    override fun getViewTypeCount() = 2; override fun getItemViewType(i: Int) = if (all[i].part.rows.isEmpty()) 0 else 1
    override fun getView(i: Int, old: View?, parent: ViewGroup): View { val f = all[i]
        if (f.part.rows.isNotEmpty()) return HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; setPadding(a.dp(12), if (f.head) a.dp(8) else 0, a.dp(12), 0); clipToPadding = false
            addView(a.column().apply { f.part.rows.forEachIndexed { r, cells -> addView(LinearLayout(a).apply { if (r == 0 && f.head) background = a.round(a.panel, 12); f.wide.forEachIndexed { k, w -> addView(a.label(cells.getOrElse(k) { "" }, size * 0.95f, a.cream).apply { setPadding(a.dp(12), a.dp(9), a.dp(12), a.dp(9)); setTextIsSelectable(true); if (r == 0 && f.head) typeface = Face.bold }, LinearLayout.LayoutParams(w, -2)) } }); addView(View(a).apply { setBackgroundColor(a.edge) }, LinearLayout.LayoutParams(-1, 1)) } }) }
        val t = old as? TextView ?: a.label("", size, a.cream).apply { setPadding(a.dp(20), a.dp(6), a.dp(20), a.dp(6)); setLineSpacing(0f, 1.3f); setLinkTextColor(a.sky) }
        t.typeface = if (f.part.code) Typeface.MONOSPACE else Face.plain; t.textSize = if (f.part.code) size * 0.82f else size; t.setTextIsSelectable(false); t.text = f.part.text; t.setTextIsSelectable(true)
        if (f.part.text is android.text.Spanned && f.part.text.getSpans(0, f.part.text.length, android.text.style.ClickableSpan::class.java).isNotEmpty()) t.movementMethod = android.text.method.LinkMovementMethod.getInstance(); return t }
}

/** Un PDF hoja por hoja: se desliza, se agranda con dos dedos o con doble toque, y solo dibuja lo que se está viendo. */
@SuppressLint("ViewConstructor")
internal class Pages(private val a: MainActivity, f: File, private val ready: (Pages) -> Unit, private val failed: () -> Unit) : View(a) {
    private val hand = Executors.newSingleThreadExecutor(); private val main = Handler(Looper.getMainLooper())
    private var fd: ParcelFileDescriptor? = null; private var pdf: PdfRenderer? = null; @Volatile private var closed = false
    /** Alto de cada hoja por cada punto de ancho. */ private var tall = FloatArray(0)
    private class Shot(val b: Bitmap, val w: Int)
    private val shots = HashMap<Int, Shot>(); private val asked = HashSet<Int>()
    var zoom = 1f; private set
    private var ox = 0f; private var oy = 0f; private val gap = a.dp(10).toFloat(); private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val into = RectF()
    private val fling = OverScroller(a)
    val count get() = tall.size
    /** La hoja que está en el medio, desde 1. */ val at: Int get() { var y = 0f; for (i in tall.indices) { y += (tall[i] * width + gap) * zoom; if (y > oy + height / 2f) return i + 1 }; return tall.size }
    private fun full() = tall.sumOf { (it * width + gap).toDouble() }.toFloat() * zoom

    init { hand.execute { try { val p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); fd = p; val r = PdfRenderer(p); pdf = r; val h = FloatArray(r.pageCount) { i -> r.openPage(i).use { it.height / it.width.toFloat() } }; if (h.isEmpty()) throw IllegalStateException("sin hojas"); main.post { tall = h; if (closed) shut() else ready(this) } } catch (e: Exception) { android.util.Log.w("ADA", "pdf: ${e.javaClass.simpleName}"); main.post { if (!closed) failed() } } } }
    fun close() { if (closed) return; closed = true; shut() }
    private fun shut() { runCatching { hand.execute { runCatching { pdf?.close() }; runCatching { fd?.close() }; pdf = null }; hand.shutdown() } }

    private fun hold() { ox = ox.coerceIn(0f, max(0f, width * (zoom - 1))); oy = oy.coerceIn(0f, max(0f, full() - height)); val n = at; if (n != told) { told = n; contentDescription = "Hoja $n de ${tall.size}" } }
    private var told = 0
    private fun grow(z: Float, x: Float, y: Float) { val n = z.coerceIn(1f, 5f); val k = n / zoom; ox = (ox + x) * k - x; oy = (oy + y) * k - y; zoom = n; hold(); invalidate() }
    private val pinch = ScaleGestureDetector(a, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(d: ScaleGestureDetector): Boolean { grow(zoom * d.scaleFactor, d.focusX, d.focusY); return true } })
    private val taps = GestureDetector(a, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean { fling.forceFinished(true); return true }
        override fun onScroll(p: MotionEvent?, e: MotionEvent, dx: Float, dy: Float): Boolean { ox += dx; oy += dy; hold(); invalidate(); return true }
        override fun onFling(p: MotionEvent?, e: MotionEvent, vx: Float, vy: Float): Boolean { fling.fling(ox.toInt(), oy.toInt(), -vx.toInt(), -vy.toInt(), 0, max(0f, width * (zoom - 1)).toInt(), 0, max(0f, full() - height).toInt()); postInvalidateOnAnimation(); return true }
        override fun onDoubleTap(e: MotionEvent): Boolean { val from = zoom; val to = if (zoom > 1.2f) 1f else 2.4f; if (!android.animation.ValueAnimator.areAnimatorsEnabled()) grow(to, e.x, e.y) else android.animation.ValueAnimator.ofFloat(from, to).apply { duration = 240; addUpdateListener { grow(it.animatedValue as Float, e.x, e.y) }; start() }; return true } })
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); if (!pinch.isInProgress) taps.onTouchEvent(e); if (e.actionMasked == MotionEvent.ACTION_UP) invalidate(); return true }
    override fun computeScroll() { if (fling.computeScrollOffset()) { ox = fling.currX.toFloat(); oy = fling.currY.toFloat(); hold(); postInvalidateOnAnimation() } }
    override fun canScrollVertically(d: Int) = if (d > 0) oy < full() - height else oy > 0
    override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.isScrollable = true; i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD); i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD) }
    override fun performAccessibilityAction(x: Int, b: android.os.Bundle?): Boolean { val k = when (x) { android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 1; android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -1; else -> return super.performAccessibilityAction(x, b) }; oy += k * height * 0.9f; hold(); invalidate(); return true }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { if (ow > 0) oy *= w / ow.toFloat(); shots.clear(); asked.clear(); hold() }

    override fun onDraw(k: Canvas) { if (width == 0 || tall.isEmpty()) return; var y = -oy; val w = width * zoom; val seen = HashSet<Int>()
        for (i in tall.indices) { val h = tall[i] * w; if (y + h > -height * 0.5f && y < height * 1.5f) { seen += i; into.set(-ox, y, w - ox, y + h); paint.color = -1; k.drawRect(into, paint); shots[i]?.let { k.drawBitmap(it.b, null, into, paint) }; want(i) }; y += h + gap * zoom; if (y > height * 1.5f) break }
        shots.keys.filter { it !in seen }.forEach { shots.remove(it) }
        if (tall.size > 1) { val t = "$at / ${tall.size}"; paint.textSize = 13 * resources.displayMetrics.scaledDensity; paint.typeface = Face.bold; val tw = paint.measureText(t); val h = a.dp(28).toFloat(); val b = height - a.dp(14).toFloat(); into.set((width - tw) / 2 - a.dp(12), b - h, (width + tw) / 2 + a.dp(12), b); paint.color = 0xD9100D16.toInt(); k.drawRoundRect(into, h / 2, h / 2, paint); paint.color = -1; k.drawText(t, (width - tw) / 2, b - h / 2 + a.dp(5), paint) } }
    /** Pide la hoja con la nitidez de este zoom, si no la tiene. */
    private fun want(i: Int) { val w = min(width * min(zoom, 2.5f), 2600f).toInt(); val old = shots[i]; if (old != null && (old.w >= w * 0.8f || pinch.isInProgress) || i in asked || closed) return; asked += i; val h = (tall[i] * w).toInt().coerceIn(1, 6000)
        runCatching { hand.execute { val b = runCatching { pdf?.openPage(i)?.use { p -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(-1); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } }.getOrNull(); main.post { asked -= i; if (b != null && !closed) { shots[i] = Shot(b, w); invalidate() } } } } }
}
