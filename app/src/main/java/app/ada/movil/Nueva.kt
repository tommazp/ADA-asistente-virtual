package app.ada.movil

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.ada.movil.core.Faults
import app.ada.movil.core.Mini
import java.io.File

/**
 * Las actualizaciones chicas. Rearma el instalador nuevo con el que está puesto y se lo pasa a Android, que pregunta
 * antes de instalar y comprueba que tenga la misma firma. ADA nunca baja nada ni instala sola.
 */
internal object Fresh {
    private const val DONE = "app.ada.movil.INSTALADA"
    /** La que espera el permiso para instalar. */ private var waiting: Mini? = null
    @Volatile private var busy = false

    /** Si lo que llegó es una actualización, se ocupa; si no, sigue [other]. */
    fun take(a: MainActivity, from: List<Uri?>, other: () -> Unit) { val u = from.singleOrNull()?.takeIf { it.scheme == "content" } ?: return other(); Thread {
        val b = runCatching { a.contentResolver.openInputStream(u)!!.use { i -> val h = ByteArray(8); var n = 0; while (n < 8) { val r = i.read(h, n, 8 - n); if (r < 0) break; n += r }
            if (n < 8 || !Mini.isOne(h)) null else { val o = java.io.ByteArrayOutputStream(); o.write(h); val p = ByteArray(1 shl 16); while (o.size() <= Mini.MAX) { val r = i.read(p); if (r < 0) break; o.write(p, 0, r) }; o.toByteArray() } } }.getOrNull()
        val m = b?.let { runCatching { Mini.read(it) }.getOrNull() }
        a.runOnUiThread { if (b == null) other() else if (m == null) tell(a, "Ese archivo está roto o quedó a medio bajar. Bajalo de nuevo.") else ask(a, m) } }.start() }

    fun choose(a: MainActivity, u: Uri) = take(a, listOf(u)) { tell(a, "Ese archivo no es una actualización mía. Las mías terminan en «.adamini».") }
    /** Un problema se dice en un cartel que queda hasta que lo cierren. */
    private fun tell(a: MainActivity, t: String) { if (!a.isFinishing) Popup(a).setMessage(t).setPositiveButton("Entendido", null).show() }
    /** Lo que contestó Android mientras su pantalla nos tapaba. */ private var answer: String? = null

    private fun version(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0)
    private fun ask(a: MainActivity, m: Mini) {
        @Suppress("DEPRECATION") val now = version(a).versionCode
        if (now >= m.code) { tell(a, "Ya tengo la ${version(a).versionName}: no hace falta instalar nada."); return }
        if (!a.packageManager.canRequestPackageInstalls()) { waiting = m
            a.sure("Para actualizarme desde acá, Android pide un permiso una sola vez: prendé «Permitir de esta fuente» y volvé.", "Ir") { a.go(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))) }; return }
        a.sure("Paso de la ${version(a).versionName} a la ${m.to}. Tus charlas y ajustes quedan como están.", "Actualizar") { start(a, m) }
    }
    /** Volvió de dar el permiso. */
    fun back(a: MainActivity) { answer?.let { answer = null; tell(a, it) }; val m = waiting ?: return; if (a.packageManager.canRequestPackageInstalls()) { waiting = null; ask(a, m) } }

    private fun start(a: MainActivity, m: Mini) { if (busy) return; busy = true; a.toast("Preparando la ${m.to}…"); val app = a.applicationContext
        Thread { val e = runCatching { val old = File(app.applicationInfo.sourceDir); require(m.fits(old)) { if (m.from == version(app).versionName) "Este archivo es para la ${m.from} de la otra variante de ADA. Con el instalador completo anda igual." else "Este archivo es para la ${m.from} y acá está la ${version(app).versionName}. Hace falta el que va de la ${version(app).versionName} a la ${m.to}, o el instalador completo." }; send(app, m, old) }.exceptionOrNull()
            busy = false; if (e != null) { Report.note(Faults.OTHER, "No pude preparar la actualización", e); a.runOnUiThread { tell(a, (e as? IllegalArgumentException)?.message ?: "No pude preparar la actualización. Fijate si queda medio giga libre en el teléfono.") } } }.start() }

    private fun send(c: Context, m: Mini, old: File) {
        val p = c.packageManager.packageInstaller; p.mySessions.forEach { runCatching { p.abandonSession(it.sessionId) } }
        val id = p.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(m.size); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED) })
        try { p.openSession(id).use { s -> s.openWrite("ada", 0, m.size).use { o -> m.build(old, o); s.fsync(o) }; listen(c)
            s.commit(PendingIntent.getBroadcast(c, 9, Intent(DONE).setPackage(c.packageName), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0).intentSender) }
        } catch (e: Exception) { runCatching { p.abandonSession(id) }; throw e }
    }

    private var ears: BroadcastReceiver? = null
    /** Lo que contesta Android. Si sale bien no llega a leerse: la app se cierra y vuelve ya cambiada. */
    private fun listen(c: Context) { ears?.let { runCatching { c.unregisterReceiver(it) } }
        val r = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { when (val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> { @Suppress("DEPRECATION") val q = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT); if (q != null) runCatching { c.startActivity(q.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            PackageInstaller.STATUS_SUCCESS -> {}
            else -> { val why = when (s) { PackageInstaller.STATUS_FAILURE_ABORTED -> "No se instaló. Sigo en la de antes"; PackageInstaller.STATUS_FAILURE_BLOCKED -> "El teléfono la bloqueó. Apagá un momento el Bloqueador automático"; PackageInstaller.STATUS_FAILURE_STORAGE -> "Falta lugar en el teléfono"; else -> "Android no la aceptó. Con el instalador completo se arregla" }; Report.note(Faults.OTHER, "Actualización: ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.take(160) ?: s}"); answer = why; say(c, why) } } } }
        ears = r; val f = IntentFilter(DONE); if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else @Suppress("UnspecifiedRegisterReceiverFlag") c.registerReceiver(r, f, null, null) }
    private fun say(c: Context, t: String) = android.widget.Toast.makeText(c, t, android.widget.Toast.LENGTH_LONG).show()

    fun section(a: MainActivity, body: android.widget.LinearLayout) = a.run {
        body.section("Actualizarme"); body.addView(label("Tengo la ${version(this).versionName}. Con un archivo chico, terminado en «.adamini», me pongo al día sin bajar todo de nuevo. También podés compartírmelo desde otra app.", 14f, soft), params())
        body.addView(button("Elegir la actualización", false) { runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 26) }.onFailure { toast("No encontré con qué elegir archivos") } }, params(v = 8))
    }
}
