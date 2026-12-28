package app.ada.movil

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.*
import android.content.pm.ApplicationInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.*
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.*
import app.ada.movil.core.Tint
import app.ada.movil.core.Vitals
import java.io.File

/** Lo que se puede saber del teléfono sin permisos especiales, y las apps que quedaron abiertas. */
object Pulse {
    fun now(c: Context): Vitals {
        val m = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }; val s = StatFs(Environment.getDataDirectory().path)
        val all = runCatching { c.getSystemService(StorageStatsManager::class.java).getTotalBytes(StorageManager.UUID_DEFAULT) }.getOrDefault(s.totalBytes).coerceAtLeast(s.totalBytes)
        val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)); val bm = c.getSystemService(BatteryManager::class.java)
        return Vitals(m.availMem, m.totalMem, m.lowMemory, s.availableBytes, all, bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100), bm.isCharging, b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it > 0 }?.let { it / 10f },
            if (Build.VERSION.SDK_INT >= 29) runCatching { c.getSystemService(PowerManager::class.java).currentThermalStatus }.getOrDefault(0) else 0, Vitals.milli(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)), cores(), SystemClock.elapsedRealtime())
    }
    /** El uso del procesador Android lo esconde desde la versión 8; la velocidad de cada núcleo, muchos teléfonos la muestran. */
    private fun cores(): List<Float> = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { i -> runCatching { val d = "/sys/devices/system/cpu/cpu$i/cpufreq/"; File(d + "scaling_cur_freq").readText().trim().toFloat() / File(d + "cpuinfo_max_freq").readText().trim().toFloat() }.getOrNull()?.takeIf { it in 0f..1.2f } }
    /** Memoria que usa la propia ADA. */
    fun mine(): Long = runCatching { Debug.getPss() * 1024 }.getOrDefault(0L)

    class Open(val pkg: String, val name: String, val icon: Drawable?, /** Cuándo se usó por última vez, o 0. */ val used: Long, /** Milisegundos a la vista hoy. */ val today: Long, val cache: Long)
    fun allowed(c: Context) = c.getSystemService(AppOpsManager::class.java).let { @Suppress("DEPRECATION") it.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) } == AppOpsManager.MODE_ALLOWED
    fun stopped(c: Context, pkg: String) = runCatching { c.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_STOPPED != 0 }.getOrDefault(true)

    /** Lo que no conviene cerrar: ADA, la pantalla de inicio, el teclado, el teléfono, los mensajes, el reloj y los ajustes. */
    private fun kept(c: Context): Set<String> { val pm = c.packageManager; fun who(i: Intent) = pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }
        return (listOf(c.packageName, "com.android.vending", "com.google.android.gms", "com.samsung.android.lool") + listOfNotNull(Settings.Secure.getString(c.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/'), android.provider.Telephony.Sms.getDefaultSmsPackage(c), c.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage) +
            who(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) + who(Intent(Settings.ACTION_SETTINGS)) + who(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))).toSet() }

    /** Las que no están detenidas, la más reciente primero. Tarda: va fuera del hilo de la pantalla. */
    fun open(c: Context): List<Open> { val pm = c.packageManager; val keep = kept(c); val now = System.currentTimeMillis(); val can = allowed(c); val zero = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val u = c.getSystemService(UsageStatsManager::class.java); val week = if (can) runCatching { u.queryAndAggregateUsageStats(now - 7 * Vitals.DAY, now) }.getOrNull().orEmpty() else emptyMap(); val day = if (can) runCatching { u.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, zero, now) }.getOrNull().orEmpty().filter { it.lastTimeUsed >= zero }.groupBy { it.packageName } else emptyMap(); val disk = c.getSystemService(StorageStatsManager::class.java)
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }.filter { it.packageName !in keep && it.flags and ApplicationInfo.FLAG_STOPPED == 0 && (it.flags and ApplicationInfo.FLAG_SYSTEM == 0 || it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0) }
            .map { a -> Open(a.packageName, a.loadLabel(pm).toString(), runCatching { a.loadIcon(pm) }.getOrNull(), week[a.packageName]?.lastTimeUsed ?: 0, day[a.packageName].orEmpty().sumOf { it.totalTimeInForeground }, if (can) runCatching { disk.queryStatsForPackage(StorageManager.UUID_DEFAULT, a.packageName, Process.myUserHandle()).cacheBytes }.getOrDefault(0L) else 0) }
            .sortedWith(compareByDescending<Open> { it.used }.thenBy { it.name.lowercase() }) }

    fun details(pkg: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    /** Con las manos de ADA: abre la página de la app y toca «Forzar detención». Null si quedó cerrada, o el motivo. Bloquea. */
    fun close(c: Context, pkg: String, name: String): String? { val h = Hands.instance ?: return "no tengo el permiso de Accesibilidad"; if (stopped(c, pkg)) return null
        h.startActivity(details(pkg)); val end = System.currentTimeMillis() + 9000; var asked = false
        while (System.currentTimeMillis() < end) { Thread.sleep(200); if (stopped(c, pkg)) { h.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); return null }
            val v = h.look() ?: continue; if (!v.pkg.contains("settings")) continue
            val yes = if (asked) Vitals.sure(v.items) else -1; if (yes >= 0) { h.tap(v.nodes[yes]); Thread.sleep(500); continue }
            val at = Vitals.stop(v.items, name); if (at < 0) continue; if (!v.items[at].enabled) return if (asked) null else "Android no deja cerrarla"; if (!asked) { asked = h.tap(v.nodes[at]); Thread.sleep(350) } }
        return "no encontré el botón" }
}

/** Cómo anda el teléfono, en vivo, y las apps abiertas para cerrar las que sobran. */
internal fun MainActivity.vitals(): View = page("Estado del celular", "") {
    val a = this@vitals; val app = applicationContext; val d = resources.displayMetrics.density; val u = d * resources.configuration.fontScale.coerceIn(1f, 1.2f); var v = Pulse.now(app); val past = ArrayDeque<Float>(); var ram = v.ram; var cores = v.cores; var tick = 0
    val head = label("", 20f, cream, bold = true); val tip = label("", 15f, soft); addView(card().apply { addView(head); addView(tip, params().apply { topMargin = dp(2) }) }, params())
    val box = Bento(a, dp(10), (88 * u).toInt()); addView(box, params().apply { topMargin = dp(10) }); val tiles = ArrayList<Pair<View, () -> String>>()
    fun tile(w: Int, h: Int, said: () -> String, go: (() -> Unit)? = null, f: (Canvas, Float, Float, Float) -> Unit) { val t = Drawn(a) { k, x, y -> f(k, x, y, u) }.apply { background = round(panel, 24, edge); clipToOutline = true; contentDescription = said(); if (go != null) { foreground = ripple(round(0, 24)); setOnClickListener { go() } } }; box.put(t, w, h); tiles += t to said }
    fun title(k: Canvas, t: String, w: Float, x: Float) = Charts.text(k, t, 14 * x, 26 * x, 14 * x, Charts.SOFT, w - 28 * x, true)
    tile(4, 2, { "Memoria RAM. Usado el ${(v.ram * 100).toInt()} por ciento. Libres ${Vitals.size(v.ramFree)} de ${Vitals.size(v.ramAll)}" }) { k, w, h, x -> title(k, "Memoria RAM", w, x); Charts.digits(k, "${(ram * 100).toInt()}%", 14 * x, 38 * x, 4.6f * x, Tint.now.main)
        Charts.text(k, "Libres ${Vitals.size(v.ramFree)}", w - 14 * x, 50 * x, 16 * x, Charts.INK, w * 0.5f, true, Paint.Align.RIGHT); Charts.text(k, "de ${Vitals.size(v.ramAll)}", w - 14 * x, 70 * x, 14 * x, Charts.SOFT, w * 0.5f, align = Paint.Align.RIGHT)
        Charts.curve(k, 14 * x, 92 * x, w - 28 * x, h - 108 * x, List(40 - past.size) { null } + past.toList(), 0f, 1f) }
    fun strain() = when (v.heat) { 0 -> "Tranquilo"; 1, 2 -> "Exigido"; else -> "Muy exigido" }
    tile(2, 2, { v.speed?.let { "Procesador al ${(it * 100).toInt()} por ciento de su velocidad" } ?: "Procesador. ${strain()}, por su temperatura" }) { k, w, h, x -> title(k, "Procesador", w, x)
        if (cores.isEmpty()) { Charts.text(k, strain(), 14 * x, h / 2, 20 * x, Charts.INK, w - 28 * x, true); Charts.text(k, "Por su temperatura", 14 * x, h / 2 + 20 * x, 13 * x, Charts.SOFT, w - 28 * x) }
        else { Charts.capsules(k, 12 * x, 40 * x, w - 24 * x, h - 80 * x, cores, -1); Charts.text(k, "Velocidad: ${(cores.average() * 100).toInt()} %", 14 * x, h - 16 * x, 14 * x, Charts.INK, w - 28 * x, true) } }
    tile(2, 2, { "Batería ${v.battery} por ciento" + (v.degrees?.let { ", a ${it.toInt()} grados" } ?: "") + if (v.charging) ", cargando" else "" }, { go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }) { k, w, h, x -> title(k, "Batería", w, x); val r = minOf(w, h) * 0.25f; Charts.ring(k, w / 2, h * 0.5f, r, v.battery / 100f, 0.2f); Charts.text(k, "${v.battery}%", w / 2, h * 0.5f + 6 * x, 16 * x, bold = true, align = Paint.Align.CENTER)
        Charts.text(k, listOfNotNull(v.degrees?.let { "${it.toInt()}°" }, v.draw?.let { (if (v.charging) "+" else "−") + "$it mA" }).joinToString("  ").ifEmpty { if (v.charging) "Cargando" else "En uso" }, w / 2, h - 16 * x, 14 * x, Charts.INK, w - 20 * x, align = Paint.Align.CENTER) }
    tile(4, 1, { "Almacenamiento. Libres ${Vitals.size(v.diskFree)} de ${Vitals.size(v.diskAll)}" }, { go(Intent(StorageManager.ACTION_MANAGE_STORAGE)) }) { k, w, h, x -> title(k, "Almacenamiento", w * 0.55f, x); Charts.text(k, "Libres ${Vitals.size(v.diskFree)} de ${Vitals.size(v.diskAll)}", w - 14 * x, 26 * x, 14 * x, Charts.INK, w * 0.5f, true, Paint.Align.RIGHT)
        val y = h * 0.6f; val t = 12 * x; val p = Charts.paint(Charts.OFF); k.drawRoundRect(14 * x, y, w - 14 * x, y + t, t, t, p); p.color = -1; p.shader = android.graphics.LinearGradient(14 * x, 0f, w - 14 * x, 0f, Tint.now.glow, Tint.now.deep, android.graphics.Shader.TileMode.CLAMP); k.drawRoundRect(14 * x, y, 14 * x + maxOf(t, (w - 28 * x) * v.disk), y + t, t, t, p) }

    section("Apps abiertas"); val list = column(); addView(list, params()); var apps: List<Pulse.Open>? = null; var every = false; val picked = LinkedHashSet<String>(); var again: () -> Unit = {}
    fun load() { kotlin.concurrent.thread(isDaemon = true, name = "ada-apps") { val l = runCatching { Pulse.open(app) }.getOrDefault(emptyList()); runOnUiThread { apps = l; picked.retainAll(l.map { it.pkg }.toSet()); again() } } }
    fun shut(l: List<Pulse.Open>) { val names = l.joinToString(", ") { it.name }; val hands = Hands.instance != null
        if (!hands) { sure("Te llevo a la página de $names. Tocá «Forzar detención» y volvé. No te van a llegar sus avisos hasta que la abras de nuevo.", "Ir") { go(Pulse.details(l[0].pkg)) }; return }
        sure("Cierro $names. Vas a ver pasar sus páginas de Ajustes. No te van a llegar sus avisos hasta que ${if (l.size == 1) "la abras" else "las abras"} de nuevo.", "Cerrar") { toast("Un segundo, ya las cierro"); kotlin.concurrent.thread(isDaemon = true, name = "ada-cerrar") { val bad = l.mapNotNull { x -> Pulse.close(app, x.pkg, x.name)?.let { x.name to it } }
            runCatching { Hands.instance?.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; runOnUiThread { picked.clear(); toast(if (bad.isEmpty()) "Listo, ${if (l.size == 1) "cerrada" else "cerradas"}" else "No pude con ${bad.joinToString { it.first + ": " + it.second }}"); load() } } } }
    fun draw() { list.removeAllViews(); val l = apps ?: run { list.addView(label("Buscando…", 15f, soft)); return }; val now = System.currentTimeMillis()
        if (!Pulse.allowed(app)) list.addView(card().apply { addView(label("Para ordenarlas por uso y ver cuánta caché guardan necesito el «Acceso al uso». No sale del teléfono.", 15f, soft)); addView(button("Dar acceso", true) { runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))) }.onFailure { go(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }, params().apply { topMargin = dp(10) }) }, params().apply { bottomMargin = dp(10) })
        if (l.isEmpty()) { list.addView(label("No hay ninguna para cerrar.", 15f, soft)); return }
        list.addView(column().apply { background = round(panel, 24); setPadding(dp(6), dp(6), dp(6), dp(6)); (if (every) l else l.take(8)).forEach { x ->
            val about = listOfNotNull(if (x.used > 0) "Hace " + Vitals.since(now - x.used) else null, if (x.today >= 60_000) Vitals.since(x.today) + " hoy" else null, if (x.cache > 20_000_000) "caché " + Vitals.size(x.cache) else null).joinToString(" · ")
            addView(row().apply { setPadding(dp(8), dp(6), dp(4), dp(6)); minimumHeight = dp(60); addView(ImageView(a).apply { setImageDrawable(x.icon); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, square(38))
                addView(column().apply { addView(label(x.name, 16f, cream).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }); if (about.isNotEmpty()) addView(label(about, 13f, soft).apply { maxLines = 2 }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) })
                if (Hands.instance != null) addView(CheckBox(a).apply { contentDescription = "Elegir ${x.name}"; buttonTintList = tint(); isChecked = x.pkg in picked; minWidth = dp(48); minHeight = dp(48); setOnCheckedChangeListener { _, on -> if (on) picked += x.pkg else picked -= x.pkg; again() } })
                addView(label("Cerrar", 15f, sky).apply { gravity = android.view.Gravity.CENTER; minHeight = dp(48); setPadding(dp(12), 0, dp(12), 0); contentDescription = "Cerrar ${x.name}"; background = ripple(round(0, 20)); setOnClickListener { shut(listOf(x)) } }) }, params()) } }, params())
        if (picked.isNotEmpty()) list.addView(button(if (picked.size == 1) "Cerrar la elegida" else "Cerrar las ${picked.size} elegidas", true) { shut(l.filter { it.pkg in picked }) }, params().apply { topMargin = dp(10) })
        if (l.size > 8) list.addView(button(if (every) "Ver menos" else "Ver las ${l.size}", false) { every = !every; again() }, params().apply { topMargin = dp(10) })
        list.addView(label("Android ya cierra solo lo que no usás. Cerrar a mano sirve con una app trabada o muy pesada; cerrar todo a cada rato gasta más batería.", 14f, soft), params().apply { topMargin = dp(12) }) }
    again = { draw() }; draw(); load()

    // Lo que consume ADA y lo que ya trae el teléfono.
    val own = label("", 15f, soft); section("ADA"); addView(card().apply { addView(own); addView(button("Apagar ADA", false) { sure("Dejo de escucharte y suelto la memoria. Me volvés a prender desde acá o abriendo el chat.", "Apagar") { store.on = false; stopService(Intent(a, AdaService::class.java)) } }, params().apply { topMargin = dp(10) }) }, params())
    addView(button("Limpieza del teléfono", false) { care() }, params().apply { topMargin = dp(10) })

    fun write() { val (t, s) = v.verdict(); if (head.text.toString() != t) head.text = t; val more = "$s Prendido hace ${Vitals.since(v.up)}."; if (tip.text.toString() != more) tip.text = more; if (tick % 5 == 0) { val m = "Ahora uso ${Vitals.size(Pulse.mine())} de memoria."; if (own.text.toString() != m) own.text = m }; tiles.forEach { (x, f) -> x.contentDescription = f() } }
    past += v.ram; write(); refresh = {}; var seen = true
    // Una lectura por segundo mientras se mira, y las formas se acomodan de a poco.
    box.postDelayed(object : Runnable { override fun run() { if (screen != "celular" || !box.isAttachedToWindow) return; box.postDelayed(this, 1000); if (!MainActivity.visible) { seen = false; return }; if (!seen) { seen = true; load() }
        tick++; val r0 = ram; val c0 = cores; v = Pulse.now(app); past += v.ram; if (past.size > 40) past.removeFirst(); write()
        fun put(x: Float) { ram = r0 + (v.ram - r0) * x; cores = if (c0.size == v.cores.size) c0.zip(v.cores) { p, q -> p + (q - p) * x } else v.cores; tiles.forEach { it.first.invalidate() } }
        if (ValueAnimator.areAnimatorsEnabled()) ValueAnimator.ofFloat(0f, 1f).apply { duration = 600; addUpdateListener { put(it.animatedValue as Float) }; start() } else put(1f) } }, 1000)
}

/** La limpieza que trae Samsung sí puede cerrar procesos de otras apps. En otro teléfono, los ajustes. */
private fun MainActivity.care() { for (i in listOf(Intent("com.samsung.android.sm.ACTION_DASHBOARD").setPackage("com.samsung.android.lool"), Intent().setClassName("com.samsung.android.lool", "com.samsung.android.sm.score.ui.ScoreBoardActivity"))) if (runCatching { startActivity(i) }.isSuccess) return
    toast("Buscá «Mantenimiento del dispositivo»"); go(Intent(Settings.ACTION_SETTINGS)) }
