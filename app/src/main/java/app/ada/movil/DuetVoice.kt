package app.ada.movil

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import app.ada.movil.core.To
import app.ada.movil.core.Wake

/**
 * Entra a la charla de voz de Duet por las puertas que su app deja abiertas para otras. Nunca toca nada adentro.
 * Si no hay una puerta directa a la voz, abre Duet y lo dice.
 */
object DuetVoice {
    /** [direct]: entra derecho a la voz. [sure]: se sabe que es así, no se supone. */
    class Door(val direct: Boolean, val go: (Activity) -> Unit)
    private val PKG = To.DUET.pkg; private const val NS = "http://schemas.android.com/apk/res/android"
    private val VOICE = Regex("\\b(voice|voz|speak|hablar|talk|call|llamada|llamar)\\b")
    internal fun spoken(s: String) = VOICE.containsMatchIn(Wake.plain(s.replace(Regex("([a-z])([A-Z])"), "$1 $2").replace('_', ' ').replace('-', ' ').replace('.', ' ')))

    fun installed(c: Context) = c.packageManager.getLaunchIntentForPackage(PKG) != null
    fun door(c: Context): Door? {
        val pm = c.packageManager; val home = pm.getLaunchIntentForPackage(PKG) ?: return null
        // Con ADA elegida como asistente, Android deja ver y usar los atajos de las otras apps.
        runCatching { val l = c.getSystemService(LauncherApps::class.java); if (l.hasShortcutHostPermission()) l.getShortcuts(LauncherApps.ShortcutQuery().setPackage(PKG).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED), Process.myUserHandle())
            ?.firstOrNull { it.isEnabled && spoken("${it.id} ${it.shortLabel ?: ""} ${it.longLabel ?: ""}") }?.let { s: ShortcutInfo -> return Door(true) { l.startShortcut(s, null, null) } } }
        runCatching { listed(c, home) }.getOrNull()?.let { i -> return Door(true) { it.startActivity(i) } }
        open(pm, Intent(Intent.ACTION_VOICE_COMMAND).setPackage(PKG))?.let { i -> return Door(true) { it.startActivity(i) } }
        open(pm, Intent(Intent.ACTION_ASSIST).setPackage(PKG))?.let { i -> return Door(false) { it.startActivity(i) } }
        return Door(false) { it.startActivity(home) }
    }
    /** Solo pantallas que la app abre para otras. */
    private fun open(pm: PackageManager, i: Intent): Intent? = pm.queryIntentActivities(i, 0).firstOrNull { it.activityInfo.exported && it.activityInfo.permission == null }?.let { Intent(i).setComponent(ComponentName(it.activityInfo.packageName, it.activityInfo.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    /** Los atajos fijos que la app publica en su ficha, los mismos que se ven al mantener apretado su ícono. */
    private fun listed(c: Context, home: Intent): Intent? {
        val pm = c.packageManager; val x = pm.getActivityInfo(home.component!!, PackageManager.GET_META_DATA).loadXmlMetaData(pm, "android.app.shortcuts") ?: return null; val r = pm.getResourcesForApplication(PKG)
        x.use { p -> var fits = false; var last: Intent? = null
            while (true) { when (p.next()) { org.xmlpull.v1.XmlPullParser.END_DOCUMENT -> return null
                org.xmlpull.v1.XmlPullParser.START_TAG -> if (p.name == "shortcut") {
                        fun t(k: String) = p.getAttributeResourceValue(NS, k, 0).let { if (it != 0) runCatching { r.getString(it) }.getOrDefault("") else p.getAttributeValue(NS, k).orEmpty() }
                        last = null; fits = p.getAttributeBooleanValue(NS, "enabled", true) && spoken("${t("shortcutId")} ${t("shortcutShortLabel")} ${t("shortcutLongLabel")}") }
                    else if (p.name == "intent" && fits) last = Intent.parseIntent(r, p, p)
                org.xmlpull.v1.XmlPullParser.END_TAG -> if (p.name == "shortcut" && fits) last?.let { i -> val a = pm.resolveActivity(i, 0)?.activityInfo; if (a != null && a.packageName == PKG && a.exported && a.permission == null) return i.setComponent(ComponentName(a.packageName, a.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } } } }
    }

    /** Qué va a pasar al tocarlo, dicho de antemano. */
    fun about(c: Context) = door(c).let { if (it == null) "Falta instalar la app de Duet" else if (it.direct) "Un toque y se abre su charla de voz" else "Abre Duet. Su app no deja que otra entre derecho a la voz, así que ahí falta un toque tuyo" }
    internal fun tap(c: Context) = PendingIntent.getActivity(c, 104, Intent(c, DuetActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    /** El ícono de la propia app, tal cual. Sin la app, el de Claude. */
    fun face(c: Context, side: Int): Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also { b -> val k = Canvas(b); val own = runCatching { c.packageManager.getApplicationIcon(PKG) }.getOrNull(); val d = own ?: c.getDrawable(R.drawable.mk_claude)!!; val m = if (own == null) side / 5 else 0
        if (own == null) k.drawRoundRect(0f, 0f, side.toFloat(), side.toFloat(), side * 0.28f, side * 0.28f, android.graphics.Paint(1).apply { color = -1 }); d.setBounds(m, m, side - m, side - m); d.draw(k) }
}

/** No muestra nada: abre la voz de Duet y se va. Con el teléfono bloqueado, Android pide desbloquear antes. */
class DuetActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val d = DuetVoice.door(this)
        // ADA suelta el micrófono, para que lo use Duet.
        AdaService.instance?.interrupt()
        if (d == null) startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.CONNECT).putExtra("id", "chamigo"))
        else { val ok = runCatching { d.go(this) }.isSuccess; if (!ok) packageManager.getLaunchIntentForPackage(To.DUET.pkg)?.let { startActivity(it) }; if (!ok || !d.direct) Toast.makeText(this, "Tocá el botón de voz de Duet", Toast.LENGTH_LONG).show() }
        finish()
    }
}
