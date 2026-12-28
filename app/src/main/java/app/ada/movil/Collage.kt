package app.ada.movil

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import app.ada.movil.core.*
import java.time.LocalDate
import kotlin.math.*

/** Un collage de cuatro columnas: cada pieza ocupa los lugares que pide y cae en el primer hueco donde entra. */
class Bento(c: Context, private val gap: Int, private val tall: Int) : ViewGroup(c) {
    private class At(val w: Int, val h: Int) : LayoutParams(0, 0) { var x = 0; var y = 0 }
    fun put(v: View, w: Int, h: Int) = addView(v, At(w, h))
    private fun cell(width: Int) = (width - gap * 3) / 4f
    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w); val one = cell(width); val full = ArrayList<BooleanArray>()
        for (i in 0 until childCount) { val v = getChildAt(i); val p = v.layoutParams as At; var y = 0
            search@ while (true) { while (full.size < y + p.h) full += BooleanArray(4)
                for (x in 0..4 - p.w) if ((y until y + p.h).all { r -> (x until x + p.w).none { full[r][it] } }) { p.x = x; p.y = y; for (r in y until y + p.h) for (q in x until x + p.w) full[r][q] = true; break@search }
                y++ }
            v.measure(MeasureSpec.makeMeasureSpec((one * p.w + gap * (p.w - 1)).toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(tall * p.h + gap * (p.h - 1), MeasureSpec.EXACTLY)) }
        setMeasuredDimension(width, max(0, full.size * (tall + gap) - gap))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { val one = cell(r - l); for (i in 0 until childCount) getChildAt(i).let { v -> val p = v.layoutParams as At; val x = (p.x * (one + gap)).toInt(); val y = p.y * (tall + gap); v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight) } }
}

/** Todo lo que hace la app en una sola pantalla: gráficos con lo de la persona, ejemplos para tocar y botones, de distintos tamaños. */
internal fun MainActivity.everything(): View = page("Todo a mano", "") {
    val d = resources.displayMetrics.density; val u = d * resources.configuration.fontScale.coerceIn(1f, 1.2f); val box = Bento(this@everything, dp(10), (88 * u).roundToInt()); addView(box, params())
    var grow = if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f; var frame = 0; val charts = ArrayList<View>(); var film: View? = null

    /** Una pieza dibujada. [f] recibe el lienzo, el ancho, el alto y cuánto mide un dp. */
    fun art(w: Int, h: Int, said: String, back: android.graphics.drawable.Drawable = round(panel, 24, edge), go: () -> Unit, f: (Canvas, Float, Float, Float) -> Unit): View = Drawn(this@everything) { k, a, b -> f(k, a, b, u) }.apply {
        background = back; clipToOutline = true; foreground = ripple(round(0, 24)); contentDescription = said; accessibilityDelegate = object : View.AccessibilityDelegate() { override fun onInitializeAccessibilityNodeInfo(v: View, n: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(v, n); n.className = "android.widget.Button" } }
        setOnClickListener { go() }; box.put(this, w, h); charts += this }
    fun key(img: Int, name: String, go: () -> Unit) { box.put(column().apply { gravity = Gravity.CENTER; setPadding(dp(4), dp(6), dp(4), dp(6)); background = ripple(round(panel, 24, edge)); contentDescription = name; setOnClickListener { go() }
        addView(tile(img, 40), square(40)); addView(label(name, 13f, cream).apply { gravity = Gravity.CENTER; maxLines = 2; setLineSpacing(0f, 1f) }, params().apply { topMargin = dp(5) }) }, 1, 1) }
    fun wide(img: Int, name: String, about: String, w: Int = 2, back: android.graphics.drawable.Drawable = round(panel, 24, edge), ink: Int = cream, under: Int = soft, go: () -> Unit) { box.put(row().apply { setPadding(dp(12), dp(6), dp(10), dp(6)); background = ripple(back); contentDescription = if (about.isEmpty()) name else "$name. $about"; setOnClickListener { go() }
        addView(if (ink == cream) tile(img, 40) else ImageView(this@everything).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(ink); setPadding(dp(6), dp(6), dp(6), dp(6)) }, square(40))
        addView(column().apply { addView(label(name, 15f, ink, bold = true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(0f, 1f) }); if (about.isNotEmpty()) addView(label(about, 13f, under).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) }) }, w, 1) }
    /** Un ejemplo de lo que se le puede decir: tocarlo lo manda. */
    fun phrase(i: Int, w: Int = 2) { val t = Widgets.phrases[i]; box.put(label("«$t»", 15f, cream).apply { gravity = Gravity.CENTER_VERTICAL; maxLines = 3; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(14), dp(6), dp(12), dp(6)); background = ripple(GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Tint.alpha(Tint.now.main, 0x3D), Tint.alpha(Tint.now.deep, 0x2E))).apply { cornerRadius = dp(24).toFloat() }); contentDescription = "Decirme: $t"; setOnClickListener { run(t) } }, w, 1) }
    fun head(k: Canvas, t: String, w: Float, u: Float) = Charts.text(k, t, 14 * u, 26 * u, 14 * u, Charts.SOFT, w - 28 * u, true)

    fun draw() {
        box.removeAllViews(); charts.clear(); val b = Book.get(this@everything).habits; val t = Widgets.today(this@everything, b); val now = LocalDate.now(); val day = now.toEpochDay(); val pct = Score.percent(b, day); val es = java.util.Locale("es", "AR")
        val need = mind.post.tasks().count { it.status?.needs == true }; val tint = Tint.now

        wide(R.drawable.ic_mic, "Hablemos", "", back = blend(24), ink = 0xFF1D0A22.toInt()) { open("chat"); talk() }
        wide(R.drawable.ic_zoom, "Buscar", "En todo lo tuyo") { open("buscar") }
        if (need > 0) wide(R.drawable.ic_tasks, if (need == 1) "Una tarea de Duet te necesita" else "$need tareas de Duet te necesitan", "", 4, round(panel, 24, gold)) { open("tareas") }

        art(4, 2, "Hábitos. " + if (pct < 0) "Todavía no tenés ninguno" else "Esta semana hiciste el $pct por ciento", Mesh(24 * d, strength = 0x58), { open("habitos") }) { k, w, h, x -> Charts.week(k, w, h, x, b, grow) }

        val next = t.left.take(3); val month = now.month.getDisplayName(java.time.format.TextStyle.FULL, es); val name = now.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, es).replaceFirstChar { it.uppercase() }
        art(2, 2, "Mi día. $name ${now.dayOfMonth} de $month. " + if (next.isEmpty()) "Sin pendientes" else "Sigue: ${next[0].name}", go = { open("dia") }) { k, w, h, x ->
            head(k, "$name, $month", w - (if (t.all > 0) 44 * x else 0f), x); val n = Charts.digits(k, "${now.dayOfMonth}", 14 * x, 36 * x, 5.4f * x, tint.main)
            if (t.all > 0) { Charts.ring(k, w - 32 * x, 32 * x, 18 * x, t.done.size / t.all.toFloat() * grow); if (n < w * 0.7f) Charts.text(k, "${t.done.size} de ${t.all}", 14 * x + n + 12 * x, 70 * x, 14 * x, Charts.INK, w - n - 36 * x, true) }
            if (next.isEmpty()) Charts.text(k, if (t.all > 0) "Listo por hoy" else "Sin pendientes", 14 * x, h - 20 * x, 16 * x, Charts.INK, w - 28 * x, true)
            val step = min(26 * x, (h - 92 * x) / 3); next.forEachIndexed { i, s -> val y = 104 * x + step * i; k.drawRoundRect(14 * x, y - 12 * x, 17.5f * x, y + 4 * x, 2 * x, 2 * x, Charts.paint(if (i == 0) tint.main else Tint.alpha(tint.main, 0x70))); val hour = if (s.minute < 1440) Habits.clock(s.minute) else ""
                Charts.text(k, s.name, 25 * x, y, 14 * x, if (i == 0) Charts.INK else Charts.SOFT, w - 39 * x - (if (hour.isEmpty()) 0f else 42 * x)); if (hour.isNotEmpty()) Charts.text(k, hour, w - 14 * x, y, 13 * x, Charts.SOFT, align = Paint.Align.RIGHT) } }
        val sky = Charts.forecast(this@everything); val clear = sky?.days?.firstOrNull()
        art(2, 2, clear?.let { "El clima. " + app.ada.movil.core.llm.Weather.line(it, 0) } ?: if (store.city.isEmpty()) "El clima. Decime tu ciudad" else "El clima. Sin datos por ahora", Mesh(24 * d, strength = 0x40, a = { 0xFF4F7BFF.toInt() }, b = { tint.deep }), { if (store.city.isEmpty()) askCity { open("todo") } else if (clear == null) toast("Todavía no pude ver el clima") else say("¿Qué tiempo hace?") }) { k, w, h, x -> Charts.weather(k, w, h, x, sky, store.city, grow) }

        val from = now.withDayOfMonth(1).toEpochDay(); val some = (from..day).count { Score.made(b, it, it) > 0 }
        art(4, 2, "Tus números. En $month, " + (if (some == 1) "un día activo" else "$some días activos"), round(panel, 24), { Span.kind = 1; Span.back = 0; open("numeros") }) { k, w, h, x -> Scene.draw(k, w, h, x, now.monthValue, month.replaceFirstChar { it.uppercase() }, if (some == 1) "1 día activo" else "$some días activos", "Tus números", grow) }
        phrase(1); key(R.drawable.ic_edit, "Notas") { open("notas") }; key(R.drawable.ic_tasks, "Tareas") { open("tareas") }

        art(2, 2, "Mi ánimo. " + (b.feelings.lastOrNull { it.day == day }?.let { "Hoy: ${Habits.MOODS[it.level - 1]}" } ?: "¿Cómo estás?"), go = { open("animo") }) { k, w, h, x -> Charts.mood(k, w, h, x, b, grow) }
        art(1, 2, "Respirar", go = { open("respirar") }) { k, w, h, x -> val f = RectF(0f, 0f, w, h); Photo.draw(k, f, Photo.calm, 1.15f - 0.15f * grow); Photo.shade(k, f, 0x1A0C0A11, 0xA60C0A11.toInt()); Charts.text(k, "Respirar", w / 2, h - 16 * x, 13 * x, Charts.INK, w - 10 * x, align = Paint.Align.CENTER) }
        art(1, 1, "Foco. Veinticinco minutos", go = { open("foco:") }) { k, w, h, x -> val r = min(w, h) * 0.29f; Charts.ring(k, w / 2, h * 0.4f, r, 25 / 60f * grow, 0.2f); Charts.text(k, "25", w / 2, h * 0.4f + 5.5f * x, 15 * x, bold = true, align = Paint.Align.CENTER); Charts.text(k, "Foco", w / 2, h - 11 * x, 13 * x, align = Paint.Align.CENTER) }
        key(R.drawable.ic_car, "Modo auto") { mind.butler.use(Mode.CAR); open("auto") }

        val g = Gallery(this@everything); val pic = (g.get(store.artShown) ?: g.get("latido")!!); val side = (150 * d).toInt(); val shots = pic.frames.indices.map { lazy(LazyThreadSafetyMode.NONE) { Pixels.draw(pic, side, it) } }
        film = art(2, 2, "Pixel art. ${pic.name}", round(pic.back, 24), { open("arte") }) { k, w, h, x -> val m = shots[frame % shots.size].value; val s = min((w - 20 * x) / m.width, (h - 44 * x) / m.height); val a = m.width * s; val q = m.height * s
            k.drawBitmap(m, null, RectF((w - a) / 2, 10 * x + (h - 44 * x - q) / 2, (w + a) / 2, 10 * x + (h - 44 * x + q) / 2), Charts.paint().apply { isFilterBitmap = true }); Charts.text(k, "Pixel art", 14 * x, h - 13 * x, 14 * x, Charts.INK, w - 28 * x, true) }
        art(2, 2, "El año. Pasó el ${Score.year(day).let { 100 * it.first / it.second }} por ciento", go = { Span.kind = 2; Span.back = 0; open("numeros") }) { k, w, h, x -> Charts.calendar(k, w, h, x, true, grow) }
        phrase(2); phrase(4)

        art(2, 1, "Test de oído. " + if (store.earScore >= 0) "Te entiendo ${store.earScore} de cada 100 palabras" else "Sin hacer", go = { open("oido") }) { k, w, h, x -> Charts.text(k, "Test de oído", 14 * x, 26 * x, 14 * x, Charts.SOFT, w - 28 * x, true)
            Charts.text(k, if (store.earScore >= 0) "${store.earScore} de 100" else "Enseñame", 14 * x, 48 * x, 17 * x, Charts.INK, w - 28 * x, true); val n = 24; val step = (w - 28 * x) / n; val on = if (store.earScore < 0) 0f else store.earScore / 100f * n * grow
            for (i in 0 until n) { val tall = (5 + 8 * abs(sin(i * 0.9f))) * x; val a = 14 * x + step * i; k.drawRoundRect(a, h - 20 * x - tall / 2, a + step * 0.55f, h - 20 * x + tall / 2, step, step, Charts.paint(if (i < on) tint.main else Charts.OFF)) } }
        wide(R.drawable.ic_heart, "Lo que sé de vos", "Lo ves y lo borrás") { open("memoria") }
        key(R.drawable.ic_teach, "Cómo me llamás") { open("voz") }; key(R.drawable.ic_voices, "Voces") { open("voces") }; key(R.drawable.ic_star, "Favoritos") { open("guardados") }; key(R.drawable.ic_links, "Conexiones") { open("conexiones") }

        art(2, 2, "Widgets y atajos. Para la pantalla de inicio y la de bloqueo", go = { open("atajos") }) { k, w, h, x -> head(k, "Widgets y atajos", w, x); val p = Charts.paint(); val l = 14 * x; val top = 38 * x; val r = w - 14 * x; val end = h - 14 * x; val mid = (l + r) / 2; val m = top + (end - top) * 0.52f
            fun plate(a: Float, c: Float, e: Float, f: Float, col: Int) { p.color = col; k.drawRoundRect(a, c, e, f, 12 * x, 12 * x, p) }
            plate(l, top, r, m - 3 * x, Tint.alpha(tint.main, 0x3A)); Charts.capsules(k, l + 8 * x, top + 8 * x, (r - l) * 0.5f, m - top - 19 * x, listOf(.5f, .8f, .4f, 1f, .7f), 3, grow = grow); Charts.digits(k, "76%", l + (r - l) * 0.57f, (top + m) / 2 - 10 * x, 2.7f * x)
            plate(l, m + 3 * x, mid - 3 * x, end, Tint.alpha(tint.deep, 0x4A)); Charts.ring(k, (l + mid) / 2 - 2 * x, (m + end) / 2 + 1 * x, (end - m) * 0.33f, 0.67f * grow); plate(mid + 3 * x, m + 3 * x, r, end, 0x1FFFFFFF); Charts.sky(k, (mid + r) / 2 + 2 * x, (m + end) / 2 + 1 * x, (end - m) * 0.36f, 1, false, 0xFF2B2534.toInt()) }
        wide(R.drawable.ic_model, "Modelo", mind.chosen()?.name ?: "Automático") { models() }
        key(R.drawable.ic_laptop, "Mis equipos") { open("equipos") }; key(R.drawable.ic_log, "Actividad") { open("actividad") }
        wide(R.drawable.ic_pulse, "Estado del celular", "Memoria, batería y apps abiertas", 4) { open("celular") }
        phrase(6, 4)
        wide(R.drawable.ic_ada, "Qué puedo hacer", "") { tour() }; wide(R.drawable.ic_settings, "Ajustes", "") { open("ajustes") }
        store.shortcuts.forEachIndexed { i, (n, x) -> wide(R.drawable.ic_chat, n, x.trim(), if (i == store.shortcuts.lastIndex && i % 2 == 0) 4 else 2) { run(x) } }
    }
    draw(); Book.get(this@everything).watcher = { if (screen == "todo") draw() }; refresh = {}
    if (grow < 1f) ValueAnimator.ofFloat(0f, 1f).apply { duration = 650; startDelay = Turn.rest; interpolator = DecelerateInterpolator(1.6f); addUpdateListener { grow = it.animatedValue as Float; charts.forEach { v -> v.invalidate() } }; start() }
    // El dibujo se mueve solo mientras la pantalla está a la vista.
    if (ValueAnimator.areAnimatorsEnabled()) box.postDelayed(object : Runnable { override fun run() { if (screen != "todo" || !box.isAttachedToWindow) return; if (MainActivity.visible) { frame++; film?.invalidate() }; box.postDelayed(this, 380) } }, 380)
    if (mind.weather.ready()) Thread { val ok = runCatching { mind.weather.days() }.isSuccess; if (ok) Turn.after(box) { if (screen == "todo") draw() } }.start()
}
