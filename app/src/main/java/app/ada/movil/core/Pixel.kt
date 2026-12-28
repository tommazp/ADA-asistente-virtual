package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Un dibujo de cuadraditos. [cells]: el color de cada uno, o 0 si es fondo; más de un cuadro es una animación. */
class Art(val name: String, val w: Int, val h: Int, val frames: List<IntArray>, val back: Int = Pixel.NIGHT, /** Debajo de cada columna, en los gráficos. */ val labels: List<String> = emptyList(), /** Si es arte ASCII, el texto. */ val text: String = "") {
    val cells get() = frames[0]
    fun json(): JSONObject = JSONObject().put("name", name).put("w", w).put("h", h).put("back", back).put("labels", JSONArray(labels)).put("text", text)
        .put("frames", JSONArray(frames.map { f -> JSONArray(f.toList()) }))
    companion object {
        fun read(o: JSONObject): Art { val w = o.getInt("w"); val h = o.getInt("h"); require(w in 1..Pixel.MOST && h in 1..Pixel.MOST)
            return Art(o.getString("name"), w, h, o.getJSONArray("frames").let { a -> List(a.length()) { i -> a.getJSONArray(i).let { f -> require(f.length() == w * h); IntArray(w * h) { f.getInt(it) } } } }.also { require(it.isNotEmpty()) }, o.optInt("back", Pixel.NIGHT),
                o.optJSONArray("labels")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(), o.optString("text")) }
        fun ascii(name: String, text: String): Art { val t = text.replace("\r", "").replace("\t", "    ").lines().map { it.trimEnd().take(Pixel.WIDE) }.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.take(Pixel.TALL)
            require(t.isNotEmpty()) { "El dibujo vino vacío." }; val cut = t.filter { it.isNotBlank() }.minOf { l -> l.takeWhile { it == ' ' }.length }
            return Art(name, 1, 1, listOf(IntArray(1)), text = t.joinToString("\n") { it.drop(cut) }) }
    }
}

/** Pixel art: lo que dibuja la IA, los gráficos y unos cuantos dibujos propios que siempre están. */
object Pixel {
    const val MOST = 64; const val WIDE = 60; const val TALL = 40
    const val NIGHT = 0xFF14121A.toInt()
    private val NAMES = mapOf("negro" to 0x000000, "blanco" to 0xFFFFFF, "gris" to 0x8A8A94, "rojo" to 0xE5484D, "verde" to 0x46C66D, "azul" to 0x3E7BFA, "amarillo" to 0xFFD23F, "naranja" to 0xFF8A3D, "violeta" to 0x9B7BFF, "lila" to 0xC9B6FF, "rosa" to 0xF29BD4, "celeste" to 0x7FC8FF, "marron" to 0x8B5A3C, "beige" to 0xEBD3AE, "turquesa" to 0x3FD0C9)

    fun color(s: String): Int? { val t = Wake.plain(s.trim()); NAMES[t]?.let { return it or (0xFF shl 24) }; val x = t.removePrefix("#").removePrefix("0x")
        return when { !x.matches(Regex("[0-9a-f]+")) -> null; x.length == 3 -> x.map { "$it$it" }.joinToString("").toInt(16) or (0xFF shl 24); x.length == 6 -> x.toInt(16) or (0xFF shl 24); x.length == 8 -> x.takeLast(6).toInt(16) or (0xFF shl 24); else -> null } }

    /** [palette]: «r=#FF0000 b=azul». [rows]: un renglón por fila, una letra por cuadradito; punto o espacio es fondo. */
    fun parse(name: String, palette: String, rows: String, back: String = ""): Art {
        val key = Regex("([^\\s=:,;])\\s*[=:]\\s*(#?\\w+)").findAll(palette).mapNotNull { m -> color(m.groupValues[2])?.let { m.groupValues[1][0] to it } }.toMap()
        require(key.isNotEmpty()) { "Falta la paleta, por ejemplo: r=#FF0000 a=#3E7BFA" }
        val l = rows.replace("\\n", "\n").replace("\r", "").lines().map { it.trimEnd() }.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        require(l.size in 4..MOST) { "Tiene que tener entre 4 y $MOST filas, y tiene ${l.size}." }; val w = l.maxOf { it.length }; require(w in 4..MOST) { "Cada fila tiene que tener entre 4 y $MOST letras, y la más larga tiene $w." }
        val strange = l.joinToString("").filter { it != '.' && it != ' ' && it !in key }.toSet(); require(strange.isEmpty()) { "Estas letras no están en la paleta: ${strange.joinToString(" ")}" }
        val c = IntArray(w * l.size) { i -> l[i / w].getOrNull(i % w)?.let { key[it] } ?: 0 }; require(c.any { it != 0 }) { "No quedó ningún cuadradito pintado." }
        return Art(name.trim().take(40).ifEmpty { "Dibujo" }, w, l.size, listOf(c), color(back) ?: NIGHT)
    }

    /** «lun=3, mar=5,5» o «lunes: 3; martes: 5». */
    fun data(s: String): List<Pair<String, Double>> = Regex("([^=:;,\\n]+?)\\s*[=:]\\s*(-?\\d+(?:[.,]\\d+)?)").findAll(s).map { it.groupValues[1].trim() to it.groupValues[2].replace(',', '.').toDouble() }.toList()
    /** Barras de cuadraditos, con el nombre y el número abajo de cada una. */
    fun chart(name: String, data: List<Pair<String, Double>>, main: Int, soft: Int): Art {
        require(data.size in 2..12) { "Un gráfico así lleva entre 2 y 12 datos, y vinieron ${data.size}." }; require(data.all { it.second >= 0 }) { "Con números negativos no puedo hacerlo." }
        val bar = if (data.size <= 5) 4 else if (data.size <= 8) 3 else 2; val w = data.size * (bar + 1) + 1; val h = 18; val top = data.maxOf { it.second }.takeIf { it > 0 } ?: 1.0; val c = IntArray(w * h)
        for (x in 0 until w) c[(h - 1) * w + x] = soft
        data.forEachIndexed { i, (_, v) -> val n = if (v <= 0) 0 else max(1, (v / top * (h - 3)).roundToInt()); for (y in 0 until n) for (x in 0 until bar) c[(h - 2 - y) * w + 1 + i * (bar + 1) + x] = if (v == top) main else Tint.mix(main, NIGHT, 0.35f) }
        return Art(name.trim().take(40).ifEmpty { "Gráfico" }, w, h, listOf(c), labels = data.map { (n, v) -> "${n.take(9)}\n${if (v == floor(v)) "${v.toLong()}" else String.format(java.util.Locale("es", "AR"), "%.1f", v)}" })
    }

    class Ready(val id: String, val name: String)
    val READY = listOf(Ready("latido", "Latido"), Ready("luna", "La luna de hoy"), Ready("ojos", "Ojos"), Ready("noche", "Noche"), Ready("nubes", "Nubes"), Ready("corazon", "Corazón"), Ready("flor", "Flor"), Ready("fuego", "Fuego"))

    private class Pad(val w: Int, val h: Int) { val c = IntArray(w * h)
        fun set(x: Int, y: Int, v: Int) { if (x in 0 until w && y in 0 until h) c[y * w + x] = v or (0xFF shl 24) }
        fun disc(cx: Double, cy: Double, r: Double, v: (Double, Double) -> Int) { for (y in 0 until h) for (x in 0 until w) { val dx = x - cx; val dy = y - cy; if (hypot(dx, dy) <= r) set(x, y, v(dx, dy)) } }
        fun sprite(x0: Int, y0: Int, rows: List<String>, key: Map<Char, Int>) = rows.forEachIndexed { y, l -> l.forEachIndexed { x, ch -> key[ch]?.let { set(x0 + x, y0 + y, it) } } } }

    /** Cuánto lleva la luna, de 0, nueva, a 1, nueva otra vez. */
    fun moon(day: Long): Double { val s = 29.530588; val x = (day + 0.5 - 10962.76) % s; return (if (x < 0) x + s else x) / s }

    /** [day]: días desde 1970, para la luna de hoy. */
    fun ready(id: String, day: Long): Art? = when (id) {
        "latido" -> { val w = 32; val h = 16; val line = IntArray(w) { x -> when (x % 16) { 5 -> 7; 6 -> 6; 7 -> 9; 8 -> 2; 9 -> 13; 10 -> 7; 12 -> 7; 13 -> 6; else -> 8 } }
            Art("Latido", w, h, List(8) { f -> Pad(w, h).apply { val now = f * 4 + 3
                for (x in 0 until w) { val far = Math.floorMod(now - x, w); val v = if (far < 3) 0xB8FFC9 else if (far < 10) 0x46E07A else if (far < 20) 0x1F9A4C else 0x0F4F2A
                    val a = line[x]; val b = line[(x + w - 1) % w]; for (y in min(a, b)..max(a, b)) set(x, y, v) } }.c }, 0xFF0A120D.toInt()) }
        "luna" -> { val p = moon(day); val n = 21; val light = (1 - cos(p * 2 * PI)) / 2
            Art("La luna de hoy", n, n, listOf(Pad(n, n).apply { val r = 8.6
                for ((x, y) in listOf(2 to 3, 18 to 2, 19 to 15, 1 to 16, 16 to 19)) set(x, y, 0x8E86B5)
                // Vista desde el sur: la creciente se ilumina del lado izquierdo.
                disc(10.0, 10.0, r) { x0, dy -> val dx = -x0; val half = sqrt(max(0.0, r * r - dy * dy)); val edge = half * cos(p * 2 * PI)
                    val lit = if (p < 0.5) dx >= edge else dx <= -edge; val crater = hypot(dx + 3, dy + 2) < 2 || hypot(dx - 3, dy - 3) < 1.6 || hypot(dx - 2, dy + 4) < 1.2
                    if (!lit || light < 0.02) 0x2B2440 else if (crater) 0xB9A6E8 else if (hypot(dx, dy) > r - 1.4) 0xD3C4F5 else 0xEFE8FF } }.c), 0xFF110D1C.toInt()) }
        "ojos" -> Art("Ojos", 24, 13, listOf(0, 0, 1, 1, 0, 0, 2, 0).map { m -> Pad(24, 13).apply {
            for (x0 in listOf(6, 17)) if (m == 2) for (x in -4..4) set(x0 + x, 7 - abs(x) / 3, 0x4A6FA5) else disc(x0.toDouble(), 6.0, 4.6) { dx, dy -> val lx = dx - m
                if (dy < -4) 0x2A3D66 else if (hypot(lx, dy) < 1.3) 0x0B1220 else if (lx in 0.9..1.9 && dy in -2.1..-0.9) 0xFFFFFF else if (hypot(lx, dy) < 2.7) (if (dy > 0.5) 0x7CC4FF else 0x3E8BEF) else 0xEAF2FF } }.c }, 0xFF10141F.toInt())
        "noche" -> { val w = 32; val h = 24; Art("Noche", w, h, List(4) { f -> Pad(w, h).apply {
            for (y in 0 until h) for (x in 0 until w) { val s = sin((x + f * 0.8) / 3.1 + sin(y / 2.6) * 1.7) + cos(y / 2.2 - x / 7.0); set(x, y, if (s > 1.1) 0x6FA3E0 else if (s > 0.3) 0x3A6BB5 else if (s > -0.6) 0x244A8C else 0x172F63) }
            for ((i, p) in listOf(6 to 4, 14 to 3, 21 to 7, 11 to 10).withIndex()) { val r = if ((i + f) % 4 == 0) 2.3 else 1.5; disc(p.first.toDouble(), p.second.toDouble(), r) { dx, dy -> if (hypot(dx, dy) < 0.8) 0xFFF6C2 else 0xE9C44A } }
            disc(27.0, 4.0, 3.2) { dx, dy -> if (hypot(dx - 1.4, dy + 0.6) < 2.2) 0x3A6BB5 else 0xFFD65A }
            for (x in 0 until w) { val top = 18 + (sin(x / 4.0) * 1.6).roundToInt(); for (y in top until h) set(x, y, if (y == top) 0x2E5A57 else 0x16302F) }
            for (x in listOf(15, 19, 23, 27)) { set(x, 20, 0xFFC94D); set(x, 21, 0x7A4B1E) }
            for (y in 7 until h) { val t = ((y - 5) / 6).coerceAtMost(2); for (x in 3 - t..3 + t) set(x, y, if ((x + y) % 3 == 0) 0x1C3B26 else 0x0C1E14) } }.c }, 0xFF0C1020.toInt()) }
        "nubes" -> { val w = 30; val h = 20; Art("Nubes", w, h, List(6) { f -> Pad(w, h).apply {
            for (y in 0 until h) for (x in 0 until w) set(x, y, Tint.mix(0xFF5A1022.toInt(), 0xFFB3202E.toInt(), y / (h - 1f)) and 0xFFFFFF)
            disc(20.0, 7.0, 4.4) { dx, dy -> if (hypot(dx, dy) < 3.2) 0xFFE27A else 0xFFB52E }
            fun cloud(x0: Int, y0: Int, v: Int, top: Int) { for ((dx, r) in listOf(0 to 2.2, 3 to 3.2, 7 to 2.6, 10 to 1.8)) disc((Math.floorMod(x0 + dx + 6, w + 16) - 6).toDouble(), y0.toDouble(), r) { _, dy -> if (dy > 1.2) v else top } }
            cloud(1 + f, 13, 0xD9474B, 0xFF8A7A); cloud(17 - f, 17, 0x8E1B2B, 0xC23A41); cloud(20 + f, 10, 0xE8655C, 0xFFB09A) }.c }, 0xFF2A0810.toInt()) }
        "corazon" -> { val rows = listOf(".rrr...rrr.", "rwrrr.rrrrr", "rwrrrrrrrrd", "rrrrrrrrrrd", "rrrrrrrrrrd", ".rrrrrrrrd.", "..rrrrrrd..", "...rrrrd...", "....rrd....", ".....d.....")
            Art("Corazón", 15, 14, listOf(0xE5484D, 0xE5484D, 0xFF6B70, 0xE5484D, 0xFF6B70, 0xE5484D).map { v -> Pad(15, 14).apply { sprite(2, 2, rows, mapOf('r' to v, 'w' to 0xFFD9DA, 'd' to 0xA82A35)) }.c }, 0xFF1A0D12.toInt()) }
        "flor" -> Art("Flor", 15, 19, listOf(Pad(15, 19).apply { for (y in 9..17) set(7, y, 0x3E9B57); for ((x, y) in listOf(8 to 14, 9 to 13, 10 to 13, 9 to 14, 6 to 16, 5 to 15, 4 to 15, 5 to 16)) set(x, y, 0x5CC476)
            for ((x, y) in listOf(7 to 2, 7 to 9, 3 to 5, 11 to 5)) disc(x.toDouble(), y.toDouble().coerceAtMost(8.0), 2.1) { dx, dy -> if (dx + dy > 1.2) 0xC96BB0 else 0xF29BD4 }
            for ((x, y) in listOf(4 to 2, 10 to 2, 4 to 8, 10 to 8)) disc(x.toDouble(), y.toDouble(), 1.2) { _, _ -> 0xE07FC4 }; disc(7.0, 5.0, 1.8) { dx, dy -> if (dx + dy < -0.5) 0xFFE58A else 0xFFC93C } }.c), 0xFF121018.toInt())
        "fuego" -> { val r = java.util.Random(7); Art("Fuego", 16, 18, List(6) { Pad(16, 18).apply { for (x in 1 until 15) { val tall = (15 - abs(x - 7.5) * 1.75 + r.nextInt(4)).roundToInt(); for (k in 0 until tall) { val q = k / tall.toDouble() + abs(x - 7.5) / 16; set(x, 16 - k, if (q < 0.3) 0xFFF2B0 else if (q < 0.55) 0xFFC83D else if (q < 0.85) 0xFF8126 else 0xD63A1E) } }; for (x in 2 until 14) set(x, 17, 0x5B3520) }.c }, 0xFF160C0A.toInt()) }
        else -> null
    }

    /** Las últimas semanas de hábitos, en cuadraditos. [shade]: cuánto se hizo ese día, de 0 a 1, o menos de 0 si no tocaba nada. */
    fun weeks(day: Long, n: Int, main: Int, shade: (Long) -> Float): Art { val monday = day - Math.floorMod(day + 3, 7L); val c = IntArray(n * 7)
        for (k in 0 until n) for (d in 0 until 7) { val t = monday - (n - 1 - k) * 7L + d; if (t > day) continue; val s = shade(t); c[d * n + k] = if (s < 0) 0xFF25212E.toInt() else Tint.mix(0xFF2F2A3A.toInt(), main, if (s <= 0f) 0f else 0.25f + 0.75f * s.coerceAtMost(1f)) }
        return Art("Mis hábitos", n, 7, listOf(c)) }
}
