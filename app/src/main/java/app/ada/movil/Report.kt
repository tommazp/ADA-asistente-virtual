package app.ada.movil

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import app.ada.movil.core.Faults
import app.ada.movil.core.Gauge
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Anota lo que sale mal aunque la persona no lo note, para bajarlo en un documento. */
object Report {
    private var file: File? = null
    private var since = 0

    @Synchronized fun start(c: Context) {
        if (file != null) return
        file = File(c.filesDir, "errores.txt")
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> runCatching { note(Faults.CRASH, name(e)) }; before?.uncaughtException(t, e) }
    }

    private fun name(e: Throwable): String { val r = generateSequence(e) { it.cause }.last(); val at = r.stackTrace.firstOrNull { "app.ada" in it.className } ?: r.stackTrace.firstOrNull(); return r.javaClass.simpleName + (at?.let { " en ${it.fileName}:${it.lineNumber}" } ?: "") }
    /** De una excepción se guarda el tipo y el lugar, no el mensaje: ahí puede haber algo de la charla. */
    fun note(kind: String, what: String, e: Throwable) = note(kind, "$what (${name(e)})")

    @Synchronized fun note(kind: String, what: String) {
        val f = file ?: return
        runCatching {
            f.appendText(Faults.line(Faults.Fault(System.currentTimeMillis(), kind, what)) + "\n")
            if (++since > 50 || f.length() > 200_000) { since = 0; f.writeText(Faults.parse(f.readText()).joinToString("") { Faults.line(it) + "\n" }) }
        }
    }

    /** Una línea de tiempos de la voz, solo con el diagnóstico prendido. Son números: nunca lo que se dijo. */
    @Synchronized fun trace(line: String) { val f = file?.resolveSibling("voz.txt") ?: return; runCatching { if (f.length() > 60_000) f.writeText(f.readLines().takeLast(200).joinToString("\n", postfix = "\n")); f.appendText(SimpleDateFormat("d/M HH:mm:ss", Locale("es", "AR")).format(Date()) + ": $line\n") } }
    @Synchronized fun traces(): List<String> = file?.resolveSibling("voz.txt")?.takeIf { it.exists() }?.readLines().orEmpty()

    @Synchronized fun all(): List<Faults.Fault> = file?.takeIf { it.exists() }?.let { Faults.parse(it.readText()) }.orEmpty()
    @Synchronized fun clear() { file?.delete(); file?.resolveSibling("voz.txt")?.delete(); Gauge.clear() }

    /** Cómo viene andando la voz desde que se prendió la app. */
    fun voice(): List<Pair<String, String>> = Gauge.lines() + (AdaService.instance?.echo?.let { e -> listOf("Mi propia voz que saco del micrófono" to if (e.delay < 0) "todavía no la oí volver" else (if (e.removed >= 1) "${e.removed.toInt()} dB" else "nada, no hizo falta: el teléfono ya la saca o suena bajo") + ", vuelve a los ${e.delay / 16} ms") } ?: emptyList())

    fun document(c: Context, mind: Mind): String {
        val s = Store(c)
        fun yes(b: Boolean) = if (b) "sí" else "no"
        val v = c.packageManager.getPackageInfo(c.packageName, 0)
        val facts = listOf(
            "Versión de la app" to v.versionName.orEmpty() + if (Hands.included(c)) ", completa" else ", liviana",
            "Teléfono" to "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
            "Micrófono permitido" to yes(c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0),
            "Aparecer encima" to yes(Settings.canDrawOverlays(c)), "Batería sin restricciones" to yes(c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)),
            "Grabaciones del llamado" to s.loadPrint().size.toString(),
            "Inteligencias conectadas" to s.order.filter { mind.has(it) }.joinToString(", ").ifEmpty { "ninguna" }, "Modelo elegido" to (mind.chosen()?.name ?: "Automático"), "Esfuerzo" to s.effort.label,
            "Voz" to s.voice.let { if (it.isEmpty()) "automática" else if (it.startsWith("local:")) it.removePrefix("local:") else if (it.startsWith("tel:")) "del teléfono" else "de ElevenLabs" },
            "Última demora en empezar a hablar" to "%.1f segundos".format(Locale("es", "AR"), s.lastDelay / 1000f),
            "Espera antes de contestar" to "%.1f segundos".format(Locale("es", "AR"), s.calm), "Se puede interrumpir hablando" to yes(s.barge), "Alcance del micrófono" to if (s.near == 0f) "todo" else "${Math.round(s.near)} dB", "Copia en la nube" to yes(mind.sync.signedIn()), "Filtro de llamadas del teléfono" to yes(s.phoneFilter),
            "Pausar la música al charlar" to yes(s.quiet), "Solo mi voz" to yes(s.onlyMe), "Voces que reconozco" to (AdaService.instance?.who?.let { "${it.known}, y descarté ${it.dropped} tramos de otras" } ?: "apagada"), "Me busca charla" to s.initiative.label, "Manera de escuchar" to (AdaService.instance?.tuner?.about() ?: "apagada"),
        ) + voice()
        return Faults.report(all(), facts) { SimpleDateFormat("d/M/yyyy HH:mm", Locale("es", "AR")).format(Date(it)) } + traces().takeLast(200).let { if (it.isEmpty()) "" else "\n\n## Diagnóstico de voz\n\n" + it.joinToString("\n") { l -> "- $l" } }
    }
}
