package app.ada.movil

import android.content.Context
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.ada.movil.core.Art
import app.ada.movil.core.Pixel
import app.ada.movil.core.Tint
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Los dibujos de ADA: los que hizo ella, guardados como texto en el teléfono, y los que vienen con la app. */
class Gallery(private val c: Context) {
    private val dir = File(c.filesDir, "arte").apply { mkdirs() }
    /** Los suyos, el más nuevo primero. */
    fun mine(): List<String> = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.lastModified() }.map { OWN + it.name.removeSuffix(".json") }
    fun all(): List<String> = mine() + LIVE + Pixel.READY.map { it.id }

    fun get(id: String): Art? = when {
        id == LIVE -> { val b = Book.get(c).habits; val t = LocalDate.now().toEpochDay()
            Pixel.weeks(t, 12, Tint.now.main) { d -> val due = b.all.filter { it.due(d) && (it.week == 0 || b.done(it, d)) }; if (due.isEmpty()) -1f else due.count { b.done(it, d) } / due.size.toFloat() } }
        id.startsWith(OWN) -> file(id)?.takeIf { it.exists() }?.let { f -> runCatching { Art.read(JSONObject(f.readText())) }.getOrNull() }
        else -> Pixel.ready(id, LocalDate.now().toEpochDay())
    }
    private fun file(id: String) = id.removePrefix(OWN).takeIf { NAME.matches(it) }?.let { File(dir, "$it.json") }
    fun add(a: Art): String { val n = UUID.randomUUID().toString(); val f = File(dir, "$n.tmp"); f.writeText(a.json().toString()); f.renameTo(File(dir, "$n.json")); mine().drop(MANY).forEach(::remove); return OWN + n }
    fun remove(id: String) { file(id)?.delete() }
    fun png(a: Art, side: Int = 960): ByteArray = ByteArrayOutputStream().also { Pixels.draw(a, side).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    companion object { const val OWN = "mio:"; const val LIVE = "habitos"; private const val MANY = 200; private val NAME = Regex("[0-9a-f-]{36}") }
}

/** Pasa un dibujo a imagen, con la grilla oscura a la vista. */
object Pixels {
    fun draw(a: Art, side: Int, frame: Int = 0): Bitmap = if (a.text.isNotEmpty()) letters(a, side) else {
        val cell = maxOf(2, minOf(side / (a.w + 1), side / (a.h + 1))); val gap = maxOf(1f, cell / 12f); val edge = cell / 2
        val small = cell * 1.15f; val foot = if (a.labels.isEmpty()) 0 else (small * 2.7f).toInt()
        Bitmap.createBitmap(a.w * cell + edge * 2, a.h * cell + edge * 2 + foot, Bitmap.Config.ARGB_8888).also { b -> val k = Canvas(b); k.drawColor(a.back); val p = Paint(); val f = a.frames[frame % a.frames.size]
            for (y in 0 until a.h) for (x in 0 until a.w) { val c = f[y * a.w + x]; p.color = if (c != 0) c else Tint.mix(a.back, -1, 0.045f); val l = edge + x * cell; val t = edge + y * cell; k.drawRect(l + gap / 2, t + gap / 2, l + cell - gap / 2, t + cell - gap / 2, p) }
            if (foot > 0) { val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = small }; val step = (a.w - 1f) / a.labels.size
                a.labels.forEachIndexed { i, s -> val x = edge + (1 + i * step + (step - 1) / 2) * cell; val (n, v) = s.split('\n').let { it[0] to it.getOrElse(1) { "" } }; val y = edge + a.h * cell + small * 1.05f
                    q.color = 0xFFD8CCE2.toInt(); q.textSize = fit(q, n, step * cell * 0.96f, small); k.drawText(n, x, y, q); q.color = 0xFFFAF4FC.toInt(); q.textSize = fit(q, v, step * cell * 0.96f, small); k.drawText(v, x, y + small * 1.2f, q) } } } }
    private fun fit(p: Paint, t: String, room: Float, most: Float): Float { p.textSize = most; val w = p.measureText(t); return if (w <= room) most else most * room / w }
    private fun letters(a: Art, side: Int): Bitmap { val l = a.text.lines(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; color = 0xFFFAF4FC.toInt(); textSize = 100f }
        val wide = l.maxOf { it.length }; val one = p.measureText("M") / 100f; val size = minOf(side * 0.92f / (wide * one), side * 0.92f / (l.size * 1.16f), side / 9f); p.textSize = size; val pad = side * 0.04f
        val b = Bitmap.createBitmap(maxOf(1, (wide * one * size + pad * 2).toInt()), maxOf(1, (l.size * size * 1.16f + pad * 2).toInt()), Bitmap.Config.ARGB_8888); val k = Canvas(b); k.drawColor(a.back)
        // Cada letra en su casillero: así no se corre nada aunque el teléfono use otra fuente para algún signo.
        l.forEachIndexed { y, s -> s.forEachIndexed { x, ch -> if (ch != ' ') k.drawText(ch.toString(), pad + x * one * size, pad + (y + 0.86f) * size * 1.16f, p) } }; return b }
}

// ---- La galería ----

internal fun MainActivity.gallery(): View = page("Pixel art", "Pedime «dibujame un gato en pixel art» o «haceme un gráfico de mis hábitos». Tocá uno para ponerlo en tu pantalla de inicio.") {
    val g = Gallery(this@gallery); val shown = store.artShown
    addView(Flow(this@gallery, dp(8)).apply { addView(button("Pedir un dibujo", true) { write("Dibujame en pixel art ") }); addView(button("Agregar el widget", false) { pinArt() }) }, params(v = 4))
    g.all().chunked(2).forEach { two -> addView(row().apply { gravity = Gravity.TOP
        two.forEachIndexed { i, id -> val a = g.get(id); addView(if (a == null) View(this@gallery) else column().apply { background = round(panel, 22, if (id == shown) gold else 0); foreground = ripple(round(0, 22)); setPadding(dp(8), dp(8), dp(8), dp(10)); contentDescription = a.name + if (id == shown) ". Está en el widget" else ""
            addView(ImageView(this@gallery).apply { scaleType = ImageView.ScaleType.FIT_CENTER; background = round(a.back, 16); clipToOutline = true; setImageBitmap(Pixels.draw(a, 360)) }, LinearLayout.LayoutParams(-1, dp(132))); addView(label(a.name, 15f, cream).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER }, params().apply { topMargin = dp(8) })
            setOnClickListener { drawing(id, a) } }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i == 0) rightMargin = dp(10) }) }
        if (two.size == 1) addView(View(this@gallery), LinearLayout.LayoutParams(0, 1, 1f)) }, params().apply { topMargin = dp(10) }) }
    refresh = {}
}
private fun MainActivity.pinArt() { if (!Widgets.pin(this, Widgets.all.first { it.type == PixelWidget::class.java })) toast("Mantené apretada la pantalla de inicio, tocá Widgets y buscá ADA") }
private fun MainActivity.drawing(id: String, a: Art) = pick(a.name, listOfNotNull(
    "Ponerlo en el widget" to { store.artShown = id; Widgets.ids(this, PixelWidget::class.java).forEach { Store(this).widget(it, null) }; Widgets.refresh(this); if (Widgets.ids(this, PixelWidget::class.java).isEmpty()) pinArt() else toast("Listo, ya está en tu pantalla de inicio"); open("arte") },
    "Compartir o guardar la imagen" to { Thread { val r = runCatching { mind.files.add(Files.clean(a.name) + ".png", "image/png", Gallery(this).png(a)).first() }; runOnUiThread { r.onSuccess { file(it) }.onFailure { toast("No pude armar la imagen") } } }.start() },
    if (a.text.isNotEmpty()) "Copiar el texto" to { getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(a.name, a.text)); toast("Copiado") } else null,
    if (id.startsWith(Gallery.OWN)) "Borrar" to { sure("¿Borro «${a.name}»?") { Gallery(this).remove(id); if (store.artShown == id) store.artShown = "latido"; Widgets.refresh(this); open("arte") } } else null))
