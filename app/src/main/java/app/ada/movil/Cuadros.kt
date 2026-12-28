package app.ada.movil

import android.content.Context
import android.graphics.*
import app.ada.movil.core.*
import app.ada.movil.core.llm.Weather
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.*

/** Los gráficos dibujados a mano. Los usan «Todo a mano» y los widgets, así se ven iguales. */
object Charts {
    const val INK = 0xFFFAF4FC.toInt(); const val SOFT = 0xFFD8CCE2.toInt(); const val OFF = 0x24FFFFFF
    fun paint(c: Int = INK) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }

    /** Un renglón que se achica o se corta para entrar en [room]. [y]: la línea de base. */
    fun text(k: Canvas, t: String, x: Float, y: Float, size: Float, color: Int = INK, room: Float = 1e6f, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
        val p = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); p.color = color; p.textSize = size; p.textAlign = align; p.typeface = if (bold) Face.bold else Face.plain
        val w = p.measureText(t); if (w > room) p.textSize = max(size * 0.85f, size * room / w)
        k.drawText(android.text.TextUtils.ellipsize(t, p, room, android.text.TextUtils.TruncateAt.END).toString(), x, y, p)
    }
    /** Números de puntitos. Devuelve el ancho. [cell]: de un puntito al otro. */
    fun digits(k: Canvas, t: String, x: Float, y: Float, cell: Float, color: Int = INK, square: Boolean = false): Float { val p = paint(color); val r = cell * 0.43f
        Digits.each(t) { a, b -> val cx = x + (a + 0.5f) * cell; val cy = y + (b + 0.5f) * cell; if (square) k.drawRect(cx - r, cy - r, cx + r, cy + r, p) else k.drawCircle(cx, cy, r, p) }
        return Digits.wide(t) * cell }

    /** Puntitos en grilla; [level] de 0 a 1, o menos de 0 para no dibujar ninguno. [ring]: el de hoy. */
    fun dots(k: Canvas, x: Float, y: Float, w: Float, h: Float, n: Int, cols: Int, color: Int, ring: Int = -1, level: (Int) -> Float) {
        val rows = (n + cols - 1) / cols; val cell = min(w / cols, h / rows); val dx = if (cols > 1) (w - cell) / (cols - 1) else 0f; val dy = if (rows > 1) min((h - cell) / (rows - 1), cell * 1.25f) else 0f; val p = paint(); val r = cell * 0.41f
        for (i in 0 until n) { val v = level(i); if (v < 0) continue; val cx = x + i % cols * dx + cell / 2; val cy = y + i / cols * dy + cell / 2
            p.color = if (v == 0f) OFF else Tint.alpha(color, (70 + 185 * v.coerceAtMost(1f)).toInt()); k.drawCircle(cx, cy, r, p)
            if (i == ring) { p.style = Paint.Style.STROKE; p.strokeWidth = max(1.5f, cell * 0.09f); p.color = INK; k.drawCircle(cx, cy, r, p); p.style = Paint.Style.FILL } } }

    /** Barras con forma de cápsula. Los valores van de 0 a 1; menos de 0 es que no hay dato. */
    fun capsules(k: Canvas, x: Float, y: Float, w: Float, h: Float, v: List<Float>, now: Int, labels: String = "", grow: Float = 1f) {
        val step = w / v.size; val b = min(step * 0.56f, h * 0.4f); val foot = if (labels.isEmpty()) 0f else min(h * 0.24f, step * 0.62f); val tall = h - foot; val p = paint(); val t = Tint.now
        v.forEachIndexed { i, s -> val l = x + step * i + (step - b) / 2; p.shader = null; p.color = OFF; k.drawRoundRect(l, y, l + b, y + tall, b, b, p)
            if (s > 0) { val top = y + tall - max(b, tall * s.coerceAtMost(1f) * grow); p.color = -1; p.shader = LinearGradient(0f, y, 0f, y + tall, t.glow, if (i == now) t.main else Tint.mix(t.main, t.deep, 0.6f), Shader.TileMode.CLAMP); k.drawRoundRect(l, top, l + b, y + tall, b, b, p) }
            if (foot > 0) text(k, labels[i].toString(), l + b / 2, y + h - foot * 0.08f, foot * 0.82f, if (i == now) INK else SOFT, bold = i == now, align = Paint.Align.CENTER) } }

    /** Una curva suave con relleno. Los huecos se saltan. [lo] y [hi]: los extremos. [first]: el punto va al principio y no al final. */
    fun curve(k: Canvas, x: Float, y: Float, w: Float, h: Float, v: List<Float?>, lo: Float, hi: Float, color: Int = Tint.now.main, grow: Float = 1f, first: Boolean = false) {
        val pts = v.mapIndexedNotNull { i, s -> s?.let { PointF(x + w * i / max(1, v.size - 1), y + h - h * ((it - lo) / max(0.01f, hi - lo)).coerceIn(0f, 1f) * grow) } }; val p = paint(color)
        if (pts.isEmpty()) return; val wide = max(2f, min(h * 0.05f, w * 0.014f)); if (pts.size == 1) { k.drawCircle(pts[0].x, pts[0].y, wide * 1.6f, p); return }
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; val m = (a.x + b.x) / 2; cubicTo(m, a.y, m, b.y, b.x, b.y) } }
        p.shader = LinearGradient(0f, y, 0f, y + h, Tint.alpha(color, 0x70), Tint.alpha(color, 0), Shader.TileMode.CLAMP); k.drawPath(Path(path).apply { lineTo(pts.last().x, y + h); lineTo(pts[0].x, y + h); close() }, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = wide; p.strokeCap = Paint.Cap.ROUND; k.drawPath(path, p); p.style = Paint.Style.FILL; p.color = INK; val at = if (first) pts[0] else pts.last(); k.drawCircle(at.x, at.y, wide * 1.5f, p)
    }

    /** El recorrido del sol: el arco y por dónde va. */
    fun sun(k: Canvas, x: Float, y: Float, w: Float, h: Float, rise: Int, set: Int, now: Int) {
        val p = paint(); p.style = Paint.Style.STROKE; p.strokeWidth = max(2f, h * 0.06f); p.strokeCap = Paint.Cap.ROUND; val f = ((now - rise) / max(1, set - rise).toFloat()); val o = RectF(x, y, x + w, y + h * 2)
        p.color = OFF; k.drawArc(o, 180f, 180f, false, p); if (f in 0f..1f) { p.color = Tint.now.main; k.drawArc(o, 180f, 180 * f, false, p); val a = PI * (1 + f); p.style = Paint.Style.FILL; p.color = 0xFFFFD98A.toInt(); k.drawCircle(o.centerX() + w / 2 * cos(a).toFloat(), o.centerY() + h * sin(a).toFloat(), max(4f, h * 0.13f), p) } }

    private fun Paint.blendMode(clear: Boolean) { xfermode = if (clear) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null }
    /** El cielo en un dibujito: sol, luna, nubes, lluvia. [back]: el color del fondo, o 0 si es transparente. */
    fun sky(k: Canvas, cx: Float, cy: Float, r: Float, code: Int, night: Boolean, back: Int = 0xFF17111F.toInt()) {
        val p = paint(); val clear = code == 0; val some = code in 1..2
        fun star(x: Float, y: Float, s: Float) { if (night) { p.color = 0xFFE9E2FF.toInt(); val m = Path().apply { addCircle(x, y, s, Path.Direction.CW) }; m.op(Path().apply { addCircle(x + s * 0.5f, y - s * 0.32f, s * 0.86f, Path.Direction.CW) }, Path.Op.DIFFERENCE); k.drawPath(m, p) }
            else { p.color = 0xFFFFD166.toInt(); k.drawCircle(x, y, s * 0.62f, p); p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.14f; p.strokeCap = Paint.Cap.ROUND; for (i in 0 until 8) { val a = i * PI / 4; k.drawLine(x + cos(a).toFloat() * s * 0.8f, y + sin(a).toFloat() * s * 0.8f, x + cos(a).toFloat() * s, y + sin(a).toFloat() * s, p) }; p.style = Paint.Style.FILL } }
        if (clear) { star(cx, cy, r * 0.82f); return }
        if (some) star(cx + r * 0.32f, cy - r * 0.34f, r * 0.56f)
        val wet = code in 51..67 || code in 80..82 || code >= 95; val snow = code in 71..77 || code in 85..86; val y = if (wet || snow) cy - r * 0.12f else cy + r * 0.12f
        fun cloud(grow: Float) { k.drawCircle(cx - r * 0.42f, y + r * 0.12f, r * 0.3f + grow, p); k.drawCircle(cx - r * 0.04f, y - r * 0.14f, r * 0.42f + grow, p); k.drawCircle(cx + r * 0.42f, y + r * 0.08f, r * 0.34f + grow, p); k.drawRoundRect(cx - r * 0.72f - grow, y + r * 0.02f - grow, cx + r * 0.76f + grow, y + r * 0.42f + grow, r * 0.2f, r * 0.2f, p) }
        // El borde oscuro despega la nube del sol que tiene detrás.
        if (some) { if (back == 0) p.blendMode(true); p.color = if (back == 0) -1 else back; cloud(r * 0.07f); p.blendMode(false) }; p.color = if (some) 0xFFF1EAF7.toInt() else 0xFFC9BFD6.toInt(); cloud(0f)
        p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = r * 0.11f; if (wet) { p.color = 0xFF8FC8FF.toInt(); for (i in -1..1) k.drawLine(cx + i * r * 0.38f + r * 0.05f, y + r * 0.6f, cx + i * r * 0.38f - r * 0.05f, y + r * 0.86f, p) }
        if (snow) { p.color = -1; for (i in -1..1) k.drawCircle(cx + i * r * 0.38f, y + r * (if (i == 0) 0.86f else 0.66f), r * 0.08f, p) }
        if (code >= 95) { p.color = 0xFFFFD166.toInt(); k.drawPath(Path().apply { moveTo(cx + r * 0.1f, y + r * 0.3f); lineTo(cx - r * 0.2f, y + r * 0.74f); lineTo(cx + r * 0.01f, y + r * 0.74f); lineTo(cx - r * 0.1f, y + r * 1.08f); lineTo(cx + r * 0.26f, y + r * 0.6f); lineTo(cx + r * 0.06f, y + r * 0.6f); close() }, p) }
    }

    /** Un anillo con la parte hecha. [thick]: del radio. */
    fun ring(k: Canvas, cx: Float, cy: Float, r: Float, share: Float, thick: Float = 0.2f, a: Int = Tint.now.glow, b: Int = Tint.now.main, off: Int = OFF) { val p = paint(off); val w = r * thick; val o = RectF(cx - r + w / 2, cy - r + w / 2, cx + r - w / 2, cy + r - w / 2)
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND; k.drawOval(o, p); if (share <= 0) return
        p.color = -1; p.shader = LinearGradient(o.left, o.top, o.right, o.bottom, a, b, Shader.TileMode.CLAMP); k.drawArc(o, -90f, 360 * share.coerceAtMost(1f), false, p) }
    /** Un ícono de la app, del color que haga falta. */
    fun icon(k: Canvas, c: Context, id: Int, x: Float, y: Float, side: Float, color: Int = INK) { c.getDrawable(id)?.mutate()?.run { setTint(color); setBounds(x.toInt(), y.toInt(), (x + side).toInt(), (y + side).toInt()); draw(k) } }

    // ---- Tarjetas enteras, que se acomodan al tamaño ----

    private const val WEEK = "LMMJVSD"
    fun minute() = LocalDateTime.now().let { it.hour * 60 + it.minute }
    /** El pronóstico guardado, si sirve. */
    fun forecast(c: Context): Weather.Sky? = Store(c).run { if (city.isEmpty() || skyKept.isEmpty()) null else Weather.read(skyKept, city, System.currentTimeMillis(), LocalDate.now().toString(), LocalDateTime.now().hour) }
    fun night(s: Weather.Sky, m: Int = minute()) = if (s.rise < 0 || s.set < 0) m < 7 * 60 || m > 20 * 60 else m < s.rise || m > s.set
    private fun fit(w: Float, a: Float, b: Float) = min(a, b).coerceAtLeast(w)

    /** La semana de hábitos: el número en puntitos, las siete barras y, si hay lugar, los últimos 35 días. */
    fun week(k: Canvas, w: Float, h: Float, u: Float, b: Habits, grow: Float = 1f) {
        val day = LocalDate.now().toEpochDay(); val pct = Score.percent(b, day); val now = Math.floorMod(day + 3, 7L).toInt(); val pad = 14 * u; val wide = w > 250 * u; val left = if (wide) w * 0.56f else w; val cell = min((left - pad * 2) / 24f, h * 0.036f).coerceAtMost(4.6f * u)
        text(k, "Mi semana", pad, pad + 12 * u, 14 * u, SOFT, left - pad * 1.5f, true)
        if (pct < 0) text(k, "Sin hábitos todavía", pad, pad + 38 * u, 17 * u, INK, left - pad * 1.5f, true) else digits(k, "${(pct * grow).roundToInt()}%", pad, pad + 20 * u, cell)
        val top = pad + 20 * u + cell * 7 + 10 * u; if (h - pad - top > 24 * u) capsules(k, pad - 3 * u, top, left - pad * 2 + 6 * u, h - pad * 0.8f - top, Score.week(b, day), now, WEEK, grow)
        if (!wide) return
        // Bajito no entran cinco filas de puntitos: van las barras.
        if (h < 125 * u) { capsules(k, left, pad, w - pad - left, h - pad * 1.8f, Score.week(b, day), now, WEEK, grow); return }
        val x = left + 4 * u; val best = Score.best(b); val low = if (best != null) 24 * u else 0f; val first = Score.monday(day) - 28; val room = w - pad - x
        text(k, "35 días", x, pad + 12 * u, 14 * u, SOFT, room, true); dots(k, x, pad + 22 * u, room, h - pad * 2 - 22 * u - low, 35, 7, Tint.now.main, (day - first).toInt()) { i -> if (first + i > day) 0f else Score.share(b, first + i).coerceAtLeast(0f) * grow }
        best?.let { (x2, s) -> text(k, "${x2.name}: ${Habits.span(s)}", x, h - pad * 0.8f, 13 * u, INK, room) }
    }

    /** El clima: ahora, la curva de las próximas horas y los días que siguen. */
    fun weather(k: Canvas, w: Float, h: Float, u: Float, s: Weather.Sky?, city: String, grow: Float = 1f) {
        val pad = 14 * u; if (s == null || s.days.isEmpty()) { sky(k, w - pad - 22 * u, pad + 20 * u, 22 * u, 1, false); text(k, "El clima", pad, pad + 12 * u, 14 * u, SOFT, w - pad * 2 - 50 * u, true); text(k, if (city.isEmpty()) "Decime tu ciudad" else "Sin datos por ahora", pad, h - pad, 16 * u, INK, w - pad * 2, true); return }
        val m = minute(); val d = s.days[0]; val wide = w > 250 * u; val tall = h > 118 * u; val cell = min(5 * u, h * 0.045f); val now = d.now ?: d.max; val code = s.hours.firstOrNull()?.code ?: d.code
        RectF(0f, 0f, w, h).let { f -> Photo.draw(k, f, Photo.sky(code, night(s)), 1.12f - 0.12f * grow); Photo.shade(k, f, 0x800C0A11.toInt(), 0xA60C0A11.toInt()) }
        text(k, city.substringBefore('|').substringBefore(','), pad, pad + 12 * u, 14 * u, SOFT, w - pad * 2 - 50 * u, true); val n = digits(k, "$now°", pad, pad + 20 * u, cell)
        val low = pad + 20 * u + cell * 7; if (wide) { text(k, Weather.sky(code).replaceFirstChar { it.uppercase() }, pad + n + 12 * u, pad + 33 * u, 16 * u, INK, w - pad * 2 - n - 66 * u, true); text(k, "${d.min}° a ${d.max}°" + if (d.rain >= 30) " · lluvia ${d.rain}%" else "", pad + n + 12 * u, pad + 52 * u, 14 * u, SOFT, w - pad * 2 - n - 66 * u) }
        if (!tall) { if (!wide) text(k, "${d.min}° a ${d.max}°", pad, h - pad * 0.8f, 14 * u, SOFT, w - pad * 2); return }
        // El primer punto es lo que hace ahora, no lo que estaba previsto.
        val hs = s.hours.filterIndexed { i, _ -> i % 3 == 0 }.take(if (wide) 7 else 4).mapIndexed { i, q -> if (i == 0) Weather.Hour(q.hour, now, q.code) else q }; val next = s.days.drop(1).take(3); val days = if (h > 215 * u && next.isNotEmpty()) 62 * u else 0f; val end = h - pad * 0.8f - days
        if (hs.size > 2) { val lo = hs.minOf { it.temp } - 1f; val hi = hs.maxOf { it.temp }.toFloat(); val step = (w - pad * 2) / hs.size; val x = pad + step / 2
            if (end - low > 58 * u) { curve(k, x, low + 26 * u, step * (hs.size - 1), end - low - 44 * u, hs.map { it.temp.toFloat() }, lo, hi, grow = grow, first = true); hs.forEachIndexed { i, q -> val yy = low + 26 * u + (end - low - 44 * u) * (1 - (q.temp - lo) / max(0.01f, hi - lo) * grow); text(k, "${q.temp}°", x + step * i, yy - 6 * u, 12 * u, INK, align = Paint.Align.CENTER, bold = true) } }
            hs.forEachIndexed { i, q -> text(k, if (i == 0) "Ahora" else "${q.hour} h", x + step * i, end, 12 * u, SOFT, step, align = Paint.Align.CENTER) } }
        else if (!wide) { text(k, Weather.sky(code).replaceFirstChar { it.uppercase() }, pad, end - 22 * u, 16 * u, INK, w - pad * 2, true); text(k, "${d.min}° a ${d.max}°", pad, end - 2 * u, 14 * u, SOFT, w - pad * 2) }
        else if (s.rise >= 0) sun(k, pad + 6 * u, low + 12 * u, w - pad * 2 - 12 * u, end - low - 14 * u, s.rise, s.set, m)
        if (days > 0) { val step = (w - pad * 2) / next.size; next.forEachIndexed { i, q -> val x = pad + step * i; sky(k, x + 14 * u, h - pad - 20 * u, 13 * u, q.code, false); text(k, LocalDate.now().plusDays(i + 1L).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("es", "AR")).trimEnd('.').replaceFirstChar { it.uppercase() }, x + 32 * u, h - pad - 24 * u, 12 * u, SOFT, step - 34 * u); text(k, "${q.max}° ${q.min}°", x + 32 * u, h - pad - 8 * u, 13 * u, INK, step - 34 * u, true) } }
    }

    /** El ánimo de dos semanas. */
    fun mood(k: Canvas, w: Float, h: Float, u: Float, b: Habits, grow: Float = 1f) {
        val pad = 14 * u; val day = LocalDate.now().toEpochDay(); val l = Score.moods(b, day, 14); val last = b.feelings.lastOrNull { it.day == day }; val lv = last?.level ?: 4
        Look.face(k, w - pad - 17 * u, pad + 15 * u, 17 * u, lv, if (last == null) Tint.alpha(Look.MOODS[3], 0x90) else Look.MOODS[lv - 1])
        text(k, "Mi ánimo", pad, pad + 12 * u, 14 * u, SOFT, w - pad * 2 - 42 * u, true); text(k, last?.let { Habits.MOODS[it.level - 1] } ?: "¿Cómo estás?", pad, pad + 32 * u, 16 * u, INK, w - pad * 2 - 42 * u, true)
        val top = pad + 48 * u; if (l.count { it != null } < 2) { val p = paint(); for (i in 0 until 5) { p.color = Look.MOODS[i]; val step = (w - pad * 2) / 5; Look.face(k, pad + step * (i + 0.5f), (top + h - pad) / 2, min(step * 0.42f, (h - pad - top) / 2), i + 1, Tint.alpha(Look.MOODS[i], 0xC0)) } }
        else { curve(k, pad, top, w - pad * 2 - 3 * u, h - pad * 1.6f - top - 10 * u, l, 1f, 5f, grow = grow); text(k, "14 días", pad, h - pad * 0.7f, 12 * u, SOFT); text(k, "hoy", w - pad, h - pad * 0.7f, 12 * u, SOFT, align = Paint.Align.RIGHT) }
    }

    /** El mes o el año en puntitos. */
    fun calendar(k: Canvas, w: Float, h: Float, u: Float, year: Boolean, grow: Float = 1f) {
        val pad = 14 * u; val d = LocalDate.now(); val (at, of) = if (year) Score.year(d.toEpochDay()) else Score.month(d.toEpochDay()); val name = if (year) "${d.year}" else d.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "AR")).replaceFirstChar { it.uppercase() }
        val hh = h - pad * 2 - 22 * u; val ww = w - pad * 2; val n = if (year) 52 else of; val now = if (year) min(51, (at - 1) / 7) else at - 1; var cols = 1; var best = 0f; for (c in 1..n) { val s = min(ww / c, hh / ((n + c - 1) / c)); if (s > best) { best = s; cols = c } }
        dots(k, pad, pad, ww, hh, n, cols, Tint.now.main, now) { if (it <= now * grow) (if (it == now) 1f else 0.72f) else 0f }
        text(k, name, pad, h - pad * 0.8f, 14 * u, SOFT, ww * 0.62f, true); text(k, "${100 * at / of}%", w - pad, h - pad * 0.8f, 14 * u, INK, align = Paint.Align.RIGHT, bold = true)
    }
}
