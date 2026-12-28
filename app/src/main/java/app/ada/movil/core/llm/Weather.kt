package app.ada.movil.core.llm

import app.ada.movil.core.objects
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** El clima de Open-Meteo: sin clave y sin decir quién pregunta. Le llega solo la ciudad que la persona escribió. */
class Weather(private val place: () -> String, private val base: String? = null, private val clock: () -> Long = System::currentTimeMillis, /** Guarda el último pronóstico, para los widgets. */ private val keep: (String) -> Unit = {}) {
    class Day(val now: Int?, val min: Int, val max: Int, val rain: Int, val code: Int)
    class Hour(val hour: Int, val temp: Int, val code: Int)
    /** Todo lo que se dibuja. [rise] y [set]: minutos del día en que sale y se pone el sol, o -1. */
    class Sky(val days: List<Day>, val hours: List<Hour>, val rise: Int, val set: Int)
    @Volatile private var kept: Pair<Long, List<Day>>? = null; @Volatile private var of = ""
    fun ready() = place().isNotEmpty()

    /** «Nombre|lat|lon», para guardar; null si no la encontró. */
    fun find(city: String): String? = get("${base ?: "https://geocoding-api.open-meteo.com"}/v1/search?name=${URLEncoder.encode(city.trim(), "UTF-8")}&count=1&language=es").optJSONArray("results")?.objects()?.firstOrNull()?.let { "${it.getString("name")}${it.optString("admin1").let { a -> if (a.isEmpty() || a == it.getString("name")) "" else ", $a" }}|${it.getDouble("latitude")}|${it.getDouble("longitude")}" }

    /** Hoy y los tres que siguen. Lo guarda media hora. */
    fun days(): List<Day> {
        val p = place(); if (p.isEmpty()) return emptyList(); kept?.let { if (of == p && clock() - it.first < 30 * 60_000) return it.second }
        val (_, lat, lon) = p.split('|')
        val j = get("${base ?: "https://api.open-meteo.com"}/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code,sunrise,sunset&hourly=temperature_2m,weather_code,precipitation_probability&timezone=auto&forecast_days=4")
        return parse(j).also { kept = clock() to it; of = p; keep("$p\n${clock()}\n$j") }
    }
    fun said(day: Int): String { val d = days().getOrNull(day) ?: throw IllegalArgumentException("No pude ver el clima."); return line(d, day) }

    private fun get(u: String): JSONObject { val c = URL(u).openConnection() as HttpURLConnection
        try { c.connectTimeout = 5000; c.readTimeout = 8000; c.instanceFollowRedirects = false; if (c.responseCode != 200) throw IllegalArgumentException("El servicio del clima no contesta."); return JSONObject(c.inputStream.use { it.readBytes().decodeToString() }) } catch (e: IOException) { throw IllegalArgumentException("No pude ver el clima: falló la conexión.") } finally { c.disconnect() } }

    companion object {
        /** La chance de lluvia de lo que queda de hoy: si ya llovió, no cuenta. null si no vino por hora. */
        private fun ahead(j: JSONObject): Int? { val l = j.optJSONObject("hourly")?.optJSONArray("precipitation_probability") ?: return null; val h = j.optJSONObject("current")?.optString("time")?.substringAfter('T', "")?.take(2)?.toIntOrNull() ?: return null
            return (h until minOf(24, l.length())).filter { !l.isNull(it) }.maxOfOrNull { l.optInt(it) } }
        fun parse(j: JSONObject): List<Day> { val d = j.getJSONObject("daily"); val max = d.getJSONArray("temperature_2m_max"); val cur = j.optJSONObject("current")
            return (0 until max.length()).map { i -> Day(if (i == 0) cur?.optDouble("temperature_2m")?.takeIf { !it.isNaN() }?.let { Math.round(it).toInt() } else null, Math.round(d.getJSONArray("temperature_2m_min").getDouble(i)).toInt(), Math.round(max.getDouble(i)).toInt(), (if (i == 0) ahead(j) else null) ?: d.optJSONArray("precipitation_probability_max")?.optInt(i) ?: 0, d.getJSONArray("weather_code").getInt(i)) } }
        /** Lo que guardó [keep], si es de esa ciudad, de hoy y tiene menos de seis horas. [today]: «2026-01-31»; [hour]: la hora de ahora. */
        fun read(text: String, place: String, now: Long, today: String, hour: Int): Sky? = runCatching {
            val (p, at, body) = text.split('\n', limit = 3); if (p != place || now - at.toLong() !in 0..6 * 3_600_000L) return null
            val j = JSONObject(body); val d = j.getJSONObject("daily"); if (d.optJSONArray("time")?.optString(0).let { it != null && it != today }) return null; fun minute(k: String) = d.optJSONArray(k)?.optString(0)?.substringAfter('T', "")?.split(':')?.takeIf { it.size >= 2 }?.let { it[0].toInt() * 60 + it[1].toInt() } ?: -1
            val h = j.optJSONObject("hourly"); val t = h?.optJSONArray("temperature_2m"); val c = h?.optJSONArray("weather_code")
            Sky(parse(j), if (t == null || c == null) emptyList() else (hour until minOf(hour + 24, t.length())).filter { !t.isNull(it) }.map { Hour(it % 24, Math.round(t.getDouble(it)).toInt(), c.optInt(it)) }, minute("sunrise"), minute("sunset")) }.getOrNull()
        fun sky(c: Int) = when (c) { 0 -> "despejado"; 1, 2 -> "algo nublado"; 3 -> "nublado"; 45, 48 -> "con niebla"; in 51..57 -> "con llovizna"; in 61..67, in 80..82 -> "con lluvia"; in 71..77, 85, 86 -> "con nieve"; in 95..99 -> "con tormenta"; else -> "variable" }
        fun line(d: Day, day: Int) = (if (day == 0) (if (d.now != null) "Hace ${d.now} grados y el día viene ${sky(d.code)}" else "Hoy viene ${sky(d.code)}") else "Mañana viene ${sky(d.code)}") + ", con ${d.min} de mínima y ${d.max} de máxima." + if (d.rain >= 40) " Hay ${d.rain} por ciento de chance de lluvia." else ""
    }
}
