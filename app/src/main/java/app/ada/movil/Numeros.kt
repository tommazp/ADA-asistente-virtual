package app.ada.movil

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import app.ada.movil.core.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.*

private val ES = Locale("es", "AR")
private const val MONTH = 1
/** Qué se está mirando: semana, mes o año, cuántos meses atrás y qué día. */
internal object Span { var kind = MONTH; var back = 0; var day = 0L }
private fun MONTHS(m: LocalDate, year: Boolean = false) = m.month.getDisplayName(TextStyle.FULL, ES).replaceFirstChar { it.uppercase() } + if (year) " ${m.year}" else ""

/** Paisajes dibujados, uno por mes, con las estaciones de acá. */
object Scene {
    /** El mes en grande, apoyado abajo y un poco cortado, con lo que se hizo en un cartelito. */
    fun draw(k: Canvas, w: Float, h: Float, u: Float, month: Int, name: String, pill: String, side: String = "", grow: Float = 1f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val f = RectF(0f, 0f, w, h)
        Photo.draw(k, f, Photo.month(month), 1.12f - 0.12f * grow); Photo.shade(k, f, 0x1A0C0A11, 0x990C0A11.toInt())
        p.shader = null; p.typeface = Face.black; p.letterSpacing = -0.03f; p.textSize = 100f; val size = min(100f * w * 0.88f / p.measureText(name), h * 0.56f); p.textSize = size; val x = (w - p.measureText(name)) / 2; val y = h + size * 0.05f + size * 0.5f * (1 - grow)
        p.color = -1; p.shader = LinearGradient(0f, y - size * 0.75f, 0f, y, 0xF2FFFFFF.toInt(), 0x59FFFFFF, Shader.TileMode.CLAMP); k.drawText(name, x, y, p); p.letterSpacing = 0f; p.shader = null
        fun tag(t: String, right: Boolean) { if (t.isEmpty()) return; p.typeface = Face.bold; p.textSize = 14 * u; val a = p.measureText(t) + 24 * u; val l = if (right) w - 14 * u - a else 14 * u; val o = RectF(l, 14 * u, l + a, 44 * u); p.color = 0x59140C1E; k.drawRoundRect(o, 15 * u, 15 * u, p); p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * u; p.color = 0x8CFFFFFF.toInt(); k.drawRoundRect(o, 15 * u, 15 * u, p); p.style = Paint.Style.FILL; p.color = -1; k.drawText(t, l + 12 * u, 34 * u, p) }
        tag(pill, false); tag(side, true)
    }
}

/** Barras con el número arriba. */
private fun bars(k: Canvas, w: Float, h: Float, u: Float, v: List<Int>, names: List<String>, now: Int, grow: Float) {
    val top = max(1, v.maxOrNull() ?: 1); val gap = 5 * u; val b = min(46 * u, (w - gap * (v.size - 1)) / v.size); val x0 = (w - b * v.size - gap * (v.size - 1)) / 2; val foot = 22 * u; val head = 20 * u; val room = h - foot - head; val p = Charts.paint(); val t = Tint.now; val small = min(13 * u, b * 0.5f)
    v.forEachIndexed { i, n -> val x = x0 + (b + gap) * i; val tall = max(4 * u, room * n / top * grow); val y = head + room - tall; val r = min(8 * u, b / 3); p.shader = if (n == 0) null else LinearGradient(0f, y, 0f, head + room, if (i == now) t.glow else Tint.mix(t.main, t.deep, 0.35f), Tint.alpha(t.deep, 0xB0), Shader.TileMode.CLAMP); p.color = if (n == 0) Charts.OFF else -1; k.drawRoundRect(x, y, x + b, head + room, r, r, p); p.shader = null
        if (n > 0) Charts.text(k, "$n", x + b / 2, y - 6 * u, small, if (i == now) Charts.INK else Charts.SOFT, bold = true, align = Paint.Align.CENTER); Charts.text(k, names[i], x + b / 2, h - 4 * u, small, if (i == now) Charts.INK else Charts.SOFT, bold = i == now, align = Paint.Align.CENTER) }
}

internal fun MainActivity.numbers(): View = page("Tus números", "") {
    both(this, "numeros"); val book = Book.get(this@numbers); val top = column(); val box = column(); addView(top, params()); addView(box, params()); val u = resources.displayMetrics.density * resources.configuration.fontScale.coerceIn(1f, 1.2f); val tint = Tint.now
    var fresh = true
    fun draw() {
        top.removeAllViews(); box.removeAllViews(); val b = book.habits; val today = LocalDate.now(); val day = today.toEpochDay()
        val first = b.all.flatMap { h -> b.marks(h.id).map { it.day } }.minOrNull() ?: day; val most = max(0, java.time.temporal.ChronoUnit.MONTHS.between(LocalDate.ofEpochDay(first).withDayOfMonth(1), today.withDayOfMonth(1)).toInt()); Span.back = Span.back.coerceIn(0, most)
        if (b.all.isEmpty()) { box.addView(column().apply { background = Mesh(dp(28).toFloat(), live = true); setPadding(dp(20), dp(22), dp(20), dp(20)); addView(label("Todavía no hay nada para contar", 22f, cream, bold = true)); addView(label("Cuando marques tu primer hábito, acá vas a ver la semana, el mes y el año.", 16f, 0xFFE6DDEE.toInt()), params().apply { topMargin = dp(8) }); addView(button("Ir a Hábitos", true) { open("habitos") }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16) }) }, params()); return }
        top.addView(segment(listOf("Semana", "Mes", "Año"), Span.kind, Was.span) { val side = it.compareTo(Span.kind); Span.kind = it; Span.back = 0; Span.day = 0; fresh = true; Turn.swap(box, side) { draw() } }, params().apply { bottomMargin = dp(12) }); Was.span = Span.kind
        val shown = Span.back
        val month = today.withDayOfMonth(1).minusMonths(Span.back.toLong()); val (a, z) = Score.range(Span.kind, day, Span.back); val (a0, z0) = Score.before(Span.kind, a, z)
        val made = Score.made(b, a, z); val full = Score.full(b, a, z); val best = Score.run(b, a, z); val old = a0 >= first
        val span = when (Span.kind) { 0 -> "Esta semana"; MONTH -> MONTHS(month, true); else -> "En ${today.year}" }

        // Tres números. Tocarlos abre el detalle.
        fun stat(img: Int, n: Int, was: Int?, name: String, go: () -> Unit) = column().apply { val up = was?.let { Score.change(n, it) }; background = ripple(round(panel, 24, edge)); setPadding(dp(10), dp(10), dp(10), dp(12)); contentDescription = "$n $name" + (up?.let { if (it == 0) ", igual que antes" else ", ${abs(it)} por ciento ${if (it > 0) "más" else "menos"} que antes" } ?: "") + ". Ver"; setOnClickListener { go() }
            addView(row().apply { addView(ImageView(this@numbers).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(tint.main) }, square(18)); addView(label(up?.let { (if (it > 0) "+" else "") + "$it%" } ?: "", 13f, if ((up ?: 0) > 0) 0xFF86E3A8.toInt() else soft, bold = true).apply { gravity = Gravity.END; maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f)) }, params())
            addView(if (fresh) Roll(this@numbers, "$n", 30 * u, cream, true) else label("$n", 30f, cream).apply { typeface = Face.black; gravity = Gravity.CENTER; setLineSpacing(0f, 1f); textSize = 30 * u / resources.displayMetrics.scaledDensity }, params().apply { topMargin = dp(2) }); addView(label(name, 13f, soft).apply { gravity = Gravity.CENTER; maxLines = 2; setLineSpacing(0f, 1f) }, params()) }
        fun chart(tall: Int, said: String, f: (Canvas, Float, Float, Float) -> Unit) = FrameLayout(this@numbers).apply { background = round(0x66100C17, 22, edge); setPadding(dp(14), dp(14), dp(14), dp(12)); addView(grown(this@numbers, dp(tall), f).apply { contentDescription = said }, FrameLayout.LayoutParams(-1, dp(tall))) }
        fun detail(n: Int, was: Int?, what: String, about: String, more: LinearLayout.() -> Unit) = panel(span) { val up = was?.let { Score.change(n, it) }
            addView(row().apply { addView(Roll(this@numbers, "$n", 56 * u, cream), LinearLayout.LayoutParams(-2, -2)); if (up != null && up != 0) addView(label((if (up > 0) "+" else "") + "$up%", 14f, if (up > 0) 0xFF86E3A8.toInt() else soft, bold = true).apply { background = round(if (up > 0) 0x3386E3A8 else 0x22FFFFFF, 12); setPadding(dp(9), dp(3), dp(9), dp(3)) }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) }) }, params(h = 12))
            addView(label(what, 19f, cream, bold = true), params(h = 12)); addView(label(about, 16f, 0xFFD8CCE2.toInt()), params(h = 12, v = 6)); more() }
        fun cuts(): Triple<List<Pair<Long, Long>>, List<String>, Int> = when (Span.kind) { 0 -> Triple((a..a + 6).map { it to it }, "LMMJVSD".map { "$it" }, (day - a).toInt())
            MONTH -> { val end = month.plusMonths(1).toEpochDay() - 1; val l = (Score.monday(a)..end step 7).map { max(a, it) to min(end, it + 6) }; Triple(l, l.map { "${LocalDate.ofEpochDay(it.first).dayOfMonth}-${LocalDate.ofEpochDay(it.second).dayOfMonth}" }, l.indexOfFirst { day in it.first..it.second }) }
            else -> Triple((1..12).map { m -> LocalDate.of(today.year, m, 1).let { it.toEpochDay() to it.plusMonths(1).toEpochDay() - 1 } }, "EFMAMJJASOND".map { "$it" }, today.monthValue - 1) }
        top.addView(row().apply { gravity = Gravity.TOP; val l = listOf(
            stat(R.drawable.ic_check, made, if (old) Score.made(b, a0, z0) else null, if (made == 1) "hábito hecho" else "hábitos hechos") { val (l, names, at) = cuts(); val v = l.map { (p, q) -> if (p > day) 0 else Score.made(b, p, min(q, day)) }; val days = (a..z).count { Score.made(b, it, it) > 0 }
                detail(made, if (old) Score.made(b, a0, z0) else null, "hábitos marcados", if (days == 0) "Todavía no marcaste ninguno." else "En $days ${if (days == 1) "día" else "días"}. Son unos ${"%.1f".format(ES, made / days.toFloat())} por día que hiciste algo.") { addView(chart(170, names.indices.joinToString { "${names[it]}: ${v[it]}" }) { k, w, h, g -> bars(k, w, h, u, v, names, at, g) }, params(v = 10)) } },
            stat(R.drawable.ic_star, full, if (old) Score.full(b, a0, z0) else null, if (full == 1) "día completo" else "días completos") { val want = (a..z).count { Score.share(b, it) >= 0 }
                detail(full, if (old) Score.full(b, a0, z0) else null, if (full == 1) "día completo" else "días completos", "Son los días en que hiciste todo lo que tocaba, de $want ${if (want == 1) "posible" else "posibles"}.") { val v = Score.trend(b, a, z); if (v.size > 1) addView(chart(150, "Cuánto hiciste, de principio a fin") { k, w, h, g -> Charts.curve(k, 2 * u, 10 * u, w - 12 * u, h - 14 * u, v, 0f, 1f, grow = g) }, params(v = 10)) } },
            stat(R.drawable.ic_flame, best, null, if (best == 1) "día seguido" else "días seguidos") { detail(best, null, "tu mejor racha", "Días seguidos con al menos un hábito hecho.") { val l = b.all.map { it to b.stats(it) }.filter { it.second.streak > 0 }.sortedByDescending { it.second.streak }.take(5); val top2 = l.maxOfOrNull { it.second.streak } ?: 1
                if (l.isNotEmpty()) addView(label("Rachas vivas", 14f, soft, bold = true), params(h = 12, v = 4)); l.forEach { (h, s) -> addView(row().apply { minimumHeight = dp(44); addView(label(h.name, 16f, cream).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f)); addView(grown(this@numbers, dp(10)) { k, w, x, g -> k.drawRoundRect(0f, 0f, w, x, x, x, Charts.paint(Charts.OFF)); k.drawRoundRect(0f, 0f, max(x, w * s.streak / top2 * g), x, x, x, Charts.paint(Tint.habit(h.color))) }, LinearLayout.LayoutParams(dp(110), dp(10)).apply { leftMargin = dp(10); rightMargin = dp(10) }); addView(label(Habits.span(s), 14f, soft).apply { gravity = Gravity.END; minWidth = dp(78) }) }, params(h = 12)) } } })
            l.forEachIndexed { i, v -> addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i < 2) rightMargin = dp(10) }) } }, params().apply { bottomMargin = dp(12) })

        when (Span.kind) { 0 -> week(box, b, day, u); MONTH -> month(box, b, month, day, most, fresh, u) { val side = if (it) shown.compareTo(Span.back) else 0; fresh = it; Turn.swap(box, side) { draw() } }
            else -> { var n = 0; for (i in 0..min(most, 11)) { val m = today.withDayOfMonth(1).minusMonths(i.toLong()); val e = min(day, m.plusMonths(1).toEpochDay() - 1); val some = (m.toEpochDay()..e).count { Score.made(b, it, it) > 0 }; if (some == 0 && i > 0) continue; val all = Score.full(b, m.toEpochDay(), e); n++
                box.addView(grown(this@numbers, dp(190)) { k, w, h, g -> Scene.draw(k, w, h, u, m.monthValue, MONTHS(m), if (some == 1) "1 día activo" else "$some días activos", if (all > 0) (if (all == 1) "1 completo" else "$all completos") else "", g) }.apply { background = round(panel, 28); clipToOutline = true; foreground = ripple(round(0, 28)); contentDescription = "${MONTHS(m, true)}. $some días activos, $all completos. Ver"; setOnClickListener { Span.kind = MONTH; Span.back = i; Span.day = 0; fresh = true; draw() } }, LinearLayout.LayoutParams(-1, dp(190)).apply { bottomMargin = dp(12) }) } } }
        fresh = false
    }
    draw(); book.watcher = { draw() }; refresh = {}
}

/** La semana: las barras y un renglón por hábito con su número gigante atrás. */
private fun MainActivity.week(box: LinearLayout, b: Habits, day: Long, u: Float) {
    val monday = Score.monday(day); val now = (day - monday).toInt(); val v = Score.week(b, day)
    box.addView(FrameLayout(this).apply { background = Mesh(dp(28).toFloat(), live = true); setPadding(dp(16), dp(18), dp(16), dp(12)); addView(grown(this@week, dp(150)) { k, w, h, g -> Charts.capsules(k, 0f, 0f, w, h, v, now, "LMMJVSD", g) }.apply { contentDescription = "La semana. " + v.take(now + 1).mapIndexedNotNull { i, s -> if (s < 0) null else LocalDate.ofEpochDay(monday + i).dayOfWeek.getDisplayName(TextStyle.FULL, ES) + " ${(s * 100).roundToInt()} por ciento" }.joinToString() }, FrameLayout.LayoutParams(-1, dp(150))) }, params())
    b.all.forEachIndexed { i, h -> val c = Tint.habit(h.color); val n = (monday..day).count { b.done(h, it) }; val want = if (h.week > 0) h.week else (monday..monday + 6).count { h.due(it) }
        box.addView(FrameLayout(this).apply { background = ripple(round(panel, 22, edge)); clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(22).toFloat()) }; contentDescription = "${h.name}, $n de $want esta semana. Ver"; setOnClickListener { open("habito:${h.id}") }
            addView(Drawn(this@week, 0, dp(76)) { k, w, x -> val p = Charts.paint(0x14FFFFFF); p.typeface = Face.black; p.textSize = x * 0.92f; p.textAlign = Paint.Align.RIGHT; k.drawText("%02d".format(i + 1), w - 8 * u, x * 1.02f, p) }, FrameLayout.LayoutParams(-1, -1))
            addView(row().apply { minimumHeight = dp(76); setPadding(dp(14), dp(10), dp(16), dp(10)); addView(tile(Look.icon(h.icon), 40), square(40)); addView(column().apply { addView(label(h.name, 16f, cream, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                addView(Drawn(this@week, dp(7 * 18), dp(14)) { k, _, x ->
                    for (d in 0..6) { val on = b.done(h, monday + d); val p = Charts.paint(if (on) c else if (d > now) 0x14FFFFFF else 0x33FFFFFF); k.drawRoundRect(d * x / 14 * 18, x * 0.14f, d * x / 14 * 18 + x, x * 0.86f, x, x, p) } }, LinearLayout.LayoutParams(dp(7 * 18), dp(14)).apply { topMargin = dp(8) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }); addView(label("$n de $want", 16f, cream, bold = true)) }, FrameLayout.LayoutParams(-1, -2)) }, params().apply { topMargin = dp(10) }) }
}

/** El mes: un cuadradito por día, cuánto se cumplió cada semana y el detalle del día que se toque. */
private fun MainActivity.month(box: LinearLayout, b: Habits, m: LocalDate, day: Long, most: Int, fresh: Boolean, u: Float, draw: (Boolean) -> Unit) {
    val a = m.toEpochDay(); val end = m.plusMonths(1).toEpochDay() - 1; if (Span.day !in a..min(end, day)) Span.day = min(end, day); val pick = Span.day; val full = Score.full(b, a, min(end, day)); val ink2 = 0xFF1D0A22.toInt(); val dark = 0xFF241E2E.toInt()
    box.addView(column().apply { background = round(0xFF15111C.toInt(), 28, edge); setPadding(dp(8), dp(14), dp(8), dp(8))
        addView(row().apply { setPadding(dp(8), 0, 0, 0); addView(column().apply { addView(label(MONTHS(m, true), 14f, soft, bold = true)); addView(row().apply { gravity = Gravity.BOTTOM; addView(label("$full", 32f, cream).apply { typeface = Face.black; setLineSpacing(0f, 1f) }); addView(label(if (full == 1) " día completo" else " días completos", 16f, soft).apply { setPadding(0, 0, 0, dp(6)) }) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(icon(R.drawable.ic_next, "Mes anterior") { Span.back++; Span.day = 0; draw(true) }.apply { rotation = 180f; isEnabled = Span.back < most; alpha = if (isEnabled) 1f else 0.3f; background = ripple(oval(dark)) }, square(48)); addView(icon(R.drawable.ic_next, "Mes siguiente") { Span.back--; Span.day = 0; draw(true) }.apply { isEnabled = Span.back > 0; alpha = if (isEnabled) 1f else 0.3f; background = ripple(oval(dark)) }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(6) }) }, params())
        fun side() = LinearLayout.LayoutParams(0, -1, 0.72f)
        val anim = fresh && ValueAnimator.areAnimatorsEnabled()
        addView(row().apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; "LMMJVSD".forEach { addView(label("$it", 13f, soft, bold = true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f)) }; addView(View(this@month), LinearLayout.LayoutParams(0, 1, 0.72f)) }, params().apply { topMargin = dp(10); bottomMargin = dp(2) })
        for (w in Score.monday(a)..end step 7) addView(row().apply {
            for (d in w..w + 6) { if (d !in a..end) { addView(View(this@month), LinearLayout.LayoutParams(0, 1, 1f)); continue }
                val s = if (d > day) -2f else Score.share(b, d); val date = LocalDate.ofEpochDay(d); val done = s >= 1f; val g = round(if (d > day || s < 0) 0 else if (done) cream else if (s > 0) Tint.mix(dark, Tint.now.main, 0.2f + 0.45f * s) else dark, 13); if (d > day) g.setStroke(dp(1), 0x40FFFFFF, dp(3).toFloat(), dp(3).toFloat()) else if (d == pick) g.setStroke(dp(2), Tint.now.main) else if (d == day) g.setStroke(dp(1), cream)
                addView(label("${date.dayOfMonth}", 15f, if (done) ink2 else if (d > day || s < 0) 0xB3BAAFC6.toInt() else cream, bold = true).apply { gravity = Gravity.CENTER; background = InsetDrawable(g, dp(3)); contentDescription = "${date.dayOfMonth} de ${MONTHS(m)}. " + (if (d > day) "Todavía no llegó" else if (s < 0) "Nada para hacer" else "${(s * 100).roundToInt()} por ciento") + if (d == pick) ". Elegido" else ""
                    if (d <= day) setOnClickListener { Span.day = d; draw(false) }; if (anim) { alpha = 0f; scaleX = 0.7f; scaleY = 0.7f; animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(Turn.rest + 14L * (d - a)).setDuration(220).start() } }, LinearLayout.LayoutParams(0, dp(47), 1f)) }
            val l = (max(a, w)..min(end, w + 6)); val want = l.count { it <= day && Score.share(b, it) >= 0 }; val got = l.count { it <= day && Score.share(b, it) >= 1f }
            addView(if (want > 0 && got == want) FrameLayout(this@month).apply { contentDescription = "Semana completa"; addView(ImageView(this@month).apply { setImageResource(R.drawable.ic_check); imageTintList = ColorStateList.valueOf(ink2); background = oval(Tint.now.main); setPadding(dp(4), dp(4), dp(4), dp(4)) }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)) } else label(if (want == 0) "" else "$got/$want", 13f, soft).apply { gravity = Gravity.CENTER; if (want > 0) contentDescription = "$got de $want días completos esa semana" }, side()) }, params())
        // El día elegido.
        val date = LocalDate.ofEpochDay(pick); val due = b.due(pick); val done = due.filter { b.done(it, pick) }; val mood = b.feelings.lastOrNull { it.day == pick }
        addView(View(this@month).apply { setBackgroundColor(edge) }, LinearLayout.LayoutParams(-1, dp(1)).apply { setMargins(dp(8), dp(10), dp(8), 0) })
        addView(row().apply { minimumHeight = dp(76); setPadding(dp(10), dp(8), dp(8), dp(8)); background = ripple(round(0, 22)); contentDescription = "${date.dayOfMonth} de ${MONTHS(m)}. ${done.size} de ${due.size}. " + (mood?.let { "Ánimo: ${Habits.MOODS[it.level - 1]}. " } ?: "") + "Ver ese día"; setOnClickListener { seeDay(pick); open("habitos") }
            addView(column().apply { addView(label(date.dayOfWeek.getDisplayName(TextStyle.SHORT, ES).take(3).uppercase(), 13f, soft, bold = true)); addView(label("${date.dayOfMonth}", 24f, cream).apply { typeface = Face.black; setLineSpacing(0f, 1f) }) }, LinearLayout.LayoutParams(dp(54), -2))
            addView(column().apply { addView(label(if (due.isEmpty()) "No tocaba ninguno" else if (done.size == due.size) "Todo hecho" else "${done.size} de ${due.size} hechos", 17f, cream, bold = true)); if (done.isNotEmpty()) addView(label(done.joinToString(", ") { it.name }, 14f, soft).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f))
            mood?.let { f -> addView(Drawn(this@month, dp(30), dp(30)) { k, w, _ -> Look.face(k, w / 2, w / 2, w * 0.46f, f.level, Look.MOODS[f.level - 1]) }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { leftMargin = dp(8) }) }
            addView(ImageView(this@month).apply { setImageResource(R.drawable.ic_next); imageTintList = ColorStateList.valueOf(soft) }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { leftMargin = dp(8) }) }, params().apply { topMargin = dp(4) })
    }, params())
}
