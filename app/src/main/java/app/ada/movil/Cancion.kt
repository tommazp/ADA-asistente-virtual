package app.ada.movil

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import app.ada.movil.core.*
import org.json.JSONObject
import java.io.File

/** Lo que se puede hacer con una canción que ADA encontró. */
object Songs {
    /** Lo último que puso ADA. Sirve para mostrar la tapa mientras dura: después puede estar sonando otra cosa. */
    class Playing(val song: Song, val art: Bitmap?, private val at: Long = android.os.SystemClock.elapsedRealtime()) { fun fresh() = android.os.SystemClock.elapsedRealtime() - at < 240_000 }
    @Volatile var last: Playing? = null
    /** En qué app la puso, y cuándo. */
    @Volatile var from: Pair<String, Long>? = null
    fun into(pkg: String) { from = pkg to android.os.SystemClock.elapsedRealtime(); last = null }
    @Volatile private var hint: Song? = null
    /** Se puso [what]; si el catálogo la reconoce por [title], trae la tapa. */
    fun began(c: Context, what: String, title: String) { val h = hint?.takeIf { "${it.title} ${it.artist}" == what }; hint = null; last = null; val app = c.applicationContext
        pool.execute { runCatching { val s = h ?: Mind.get(app).tune.first(what)?.takeIf { Tune.base(it.title) in Tune.plain(title) } ?: return@execute; last = Playing(s, picture(app, s.cover)); Island.tune() } } }
    private fun picture(app: Context, url: String): Bitmap? { if (!Tune.pictured(url)) return null; kept.get(url)?.let { return it }
        val f = File(File(app.cacheDir, "tapas").apply { mkdirs() }, Integer.toHexString(url.hashCode()) + ".jpg")
        return runCatching { (if (f.exists()) f.readBytes() else Mind.get(app).art.download(url)?.also { f.writeBytes(it) })?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()?.also { kept.put(url, it) } }

    /** La pone en YouTube Music. [done] cuenta qué pasó, en el hilo de la pantalla. */
    fun play(c: Context, s: Song, done: (String) -> Unit) {
        // Que no se quede hablando ni escuchando encima de la canción.
        if (State.now.phase == Phase.SPEAKING || State.now.phase == Phase.LISTENING) AdaService.instance?.interrupt()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread { val r = runCatching { start(c, s) }.getOrElse { it.message ?: "No la pude poner." }; main.post { done(r) } }.start()
    }
    fun start(c: Context, s: Song): String { hint = s; return Mind.get(c).phone.run("reproducir", JSONObject().put("nombre", "${s.title} ${s.artist}").put("tipo", "cancion").put("app", "musica")) }
    private fun line(s: Song) = s.name.take(120).trim().trimEnd('.')
    fun saved(c: Context, s: Song) = Shelf.get(c).desk.allLists[Tune.LIST].orEmpty().any { it.text.equals(line(s), true) }
    fun save(c: Context, s: Song, on: Boolean = true): String { val shelf = Shelf.get(c)
        if (!on) { shelf.desk.allLists[Tune.LIST].orEmpty().firstOrNull { it.text.equals(line(s), true) }?.let { x -> shelf.change { drop(Tune.LIST, x.text) } }; return "La saqué de tu lista ${Tune.LIST}." }
        shelf.change { add(Tune.LIST, listOf(line(s))) }; shelf.did("Guardé ${line(s)}"); return "Guardé ${s.name} en tu lista ${Tune.LIST}." }

    // ---- Las tapas ----

    private val kept = android.util.LruCache<String, Bitmap>(24)
    private val pool = java.util.concurrent.Executors.newFixedThreadPool(2) { Thread(it, "ada-tapas").apply { isDaemon = true } }
    /** Los colores de una tapa. */
    fun colors(b: Bitmap): Tint? = runCatching { val n = 24; val s = Bitmap.createScaledBitmap(if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b, n, n, true); IntArray(n * n).also { s.getPixels(it, 0, n, 0, 0, n, n) } }.getOrNull()?.let(Tint::from)
    /** Las muestra cuando llegan. Quedan en la memoria temporal del teléfono, que Android vacía solo. */
    fun cover(c: Context, url: String, v: ImageView, tint: (Tint) -> Unit = {}) {
        fun put(b: Bitmap) { v.setImageBitmap(b); v.imageTintList = null; v.scaleType = ImageView.ScaleType.CENTER_CROP; colors(b)?.let(tint) }
        if (!Tune.pictured(url)) return; kept.get(url)?.let { put(it); return }
        val app = c.applicationContext
        pool.execute {
            val b = picture(app, url) ?: return@execute; v.post { put(b) }
        }
    }
}

/** Las canciones que puede ser, para escucharlas, guardarlas o saber más. La misma en la charla y en la ventana flotante. */
class SongCards(c: Context, songs: List<Song>, /** Le pide algo a ADA. */ ask: (String) -> Unit, /** Solo la primera, para la burbuja. */ brief: Boolean = false) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private fun dp(n: Int) = (n * d).toInt()
    private val cream = 0xFFFAF4FC.toInt(); private val soft = 0xFFCDBFD9.toInt(); private val dark = 0xFF1D0A22.toInt()
    private val gold get() = Tint.now.main
    private fun round(color: Int, r: Int, line: Int = 0) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat(); if (line != 0) setStroke(dp(1), line) }
    private fun ripple(g: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, GradientDrawable().apply { cornerRadius = g.cornerRadius; setColor(-1) })
    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply { text = t; textSize = size; setTextColor(color); typeface = if (bold) Face.bold else Face.plain; maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
    private fun toast(t: String) = Toast.makeText(context.applicationContext, t, Toast.LENGTH_LONG).show()

    init {
        orientation = VERTICAL
        // Con una sola segura, o la primera, van los botones con nombre; las demás, más chicas.
        (if (brief) songs.take(1) else songs).forEachIndexed { i, s -> addView(card(s, i == 0, songs.size, ask), LayoutParams(-1, -2).apply { if (i > 0) topMargin = dp(8) }) }
    }

    private fun card(s: Song, big: Boolean, n: Int, ask: (String) -> Unit): View = LinearLayout(context).apply {
        var hue = Tint.now; val lit = ArrayList<View>(); orientation = VERTICAL; background = round(0xFF241C2F.toInt(), 20, 0xFF453A55.toInt()); setPadding(dp(10), dp(10), dp(10), dp(10))
        val side = if (big) 68 else 52
        val cover = ImageView(context).apply { background = round(Tint.mix(0xFF241C2F.toInt(), gold, 0.18f), 14); setImageResource(R.drawable.hb_musica); imageTintList = ColorStateList.valueOf(gold); scaleType = ImageView.ScaleType.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            clipToOutline = true; outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(14).toFloat()) } }
        // Al llegar la tapa, la tarjeta y sus botones toman sus colores.
        Songs.cover(context, s.cover, cover) { t -> hue = t; background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(Tint.mix(0xFF1B1622.toInt(), t.deep, 0.55f), Tint.mix(0xFF1B1622.toInt(), t.deep, 0.16f))).apply { cornerRadius = dp(20).toFloat(); setStroke(dp(1), Tint.alpha(t.main, 0x40)) }; lit.forEach { it.background?.invalidateSelf(); it.invalidate() } }
        val about = listOf(s.artist, s.note.ifEmpty { if (big) s.album.takeIf { Tune.base(it) != Tune.base(s.title) }.orEmpty() else "" }).filter { it.isNotEmpty() }.joinToString(" · ")
        fun play() { toast("Buscando ${s.title}…"); Songs.play(context, s) { toast(it) } }
        val star = { on: Boolean -> if (on) "Sacar ${s.title} de tu lista" else "Guardar ${s.title}" }
        addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL
            addView(cover, LayoutParams(dp(side), dp(side)))
            addView(LinearLayout(context).apply { orientation = VERTICAL; addView(label(s.title, if (big) 17f else 16f, cream, bold = true)); addView(label(about, 14f, soft))
                if (!big) { minimumHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; background = ripple(round(0, 12)); contentDescription = "Saber más de ${s.name}"; setOnClickListener { ask(Tune.about(s)) } } }, LayoutParams(0, -2, 1f).apply { leftMargin = dp(12); rightMargin = dp(4) })
            if (!big) {
                addView(ImageButton(context).apply { fun put(on: Boolean) { setImageResource(R.drawable.ic_star); imageTintList = ColorStateList.valueOf(if (on) gold else soft); contentDescription = star(on); isSelected = on }; put(Songs.saved(context, s)); background = ripple(round(0, 24)); setOnClickListener { val on = !isSelected; toast(Songs.save(context, s, on)); put(on) } }, LayoutParams(dp(48), dp(48)))
                addView(ImageButton(context).apply { setImageResource(R.drawable.ic_play); imageTintList = ColorStateList.valueOf(dark); background = Lit(dp(24).toFloat()) { hue }.touch(); lit += this; contentDescription = "Escuchar ${s.name}"; setOnClickListener { play() } }, LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(2) })
            }
        })
        if (big) addView(Flow(context, dp(8)).apply {
            fun button(t: String, img: Int, strong: Boolean, what: String, go: (TextView) -> Unit) = label(t, 15f, if (strong) dark else cream, bold = strong).apply { gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(11), 0, dp(12), 0); contentDescription = what; background = if (strong) Lit(dp(24).toFloat()) { hue }.touch() else ripple(round(0x33FFFFFF, 24)); if (strong) lit += this
                if (img != 0) setCompoundDrawablesRelative(context.getDrawable(img)!!.mutate().apply { setBounds(0, 0, dp(18), dp(18)) }, null, null, null); compoundDrawablePadding = dp(5); compoundDrawableTintList = ColorStateList.valueOf(if (strong) dark else cream); setOnClickListener { go(this) } }
            addView(button("Escuchar", R.drawable.ic_play, true, "Escuchar ${s.name} en YouTube Music") { play() })
            val on = Songs.saved(context, s)
            addView(button(if (on) "Guardada" else "Guardar", R.drawable.ic_star, false, star(on)) { v -> val now = !Songs.saved(context, s); toast(Songs.save(context, s, now)); v.text = if (now) "Guardada" else "Guardar"; v.contentDescription = star(now) })
            addView(button("Contame", 0, false, "Saber más de ${s.name}") { ask(Tune.about(s)) })
        }, LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }
}

/** Graba unos segundos para reconocer una canción. Queda solo en la memoria: no se escribe en ningún lado. */
object Take {
    /** [each]: cada tanto, cuántos segundos faltan y el volumen; si devuelve false, se corta. */
    @android.annotation.SuppressLint("MissingPermission") // La llama solo quien ya comprobó el permiso.
    fun record(seconds: Int, each: (Int, Float) -> Boolean): ShortArray? {
        val rate = Listener.RATE; val out = ShortArray(rate * seconds); var n = 0
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // Sin el filtro de voz del teléfono: borraría la música como si fuera ruido.
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate * 2))
        try {
            if (rec.state != AudioRecord.STATE_INITIALIZED) throw IllegalArgumentException("No pude usar el micrófono: puede que lo esté usando otra app.")
            rec.startRecording()
            while (n < out.size) {
                val k = rec.read(out, n, minOf(rate / 10, out.size - n)); if (k <= 0) throw IllegalArgumentException("Se cortó el micrófono. Pedímelo de nuevo.")
                var top = 0; for (i in n until n + k) top = maxOf(top, kotlin.math.abs(out[i].toInt())); n += k
                if (!each((out.size - n + rate - 1) / rate, top / 32768f)) return null
            }
            return out
        } finally { runCatching { rec.stop() }; rec.release() }
    }
}
