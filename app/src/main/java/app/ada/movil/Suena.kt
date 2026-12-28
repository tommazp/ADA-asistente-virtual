package app.ada.movil

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Para saber qué canción suena, Android exige el acceso a notificaciones. ADA no lee ninguna por acá: en el manifiesto
 * pide no recibir ningún tipo, y esta clase no mira nada. Solo sirve para que Android le muestre el reproductor.
 */
class Tunes : NotificationListenerService() {
    override fun onListenerConnected() = Island.tune()
    companion object {
        /** Esta versión puede pedir el acceso. */
        fun included(c: Context) = listOf(Tunes::class.java, Notices::class.java).any { runCatching { c.packageManager.getServiceInfo(ComponentName(c, it), 0) }.isSuccess }
        /** Con cuál de los dos accesos puede ver el reproductor, si tiene alguno. */
        fun door(c: Context): ComponentName? { val on = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty().split(':').mapNotNull { ComponentName.unflattenFromString(it) }
            return listOf(ComponentName(c, Tunes::class.java), ComponentName(c, Notices::class.java)).firstOrNull { it in on } }
        /** El reproductor que suena, o el último que sonó. */
        fun player(c: Context): MediaController? { val d = door(c) ?: return null
            return runCatching { c.getSystemService(MediaSessionManager::class.java).getActiveSessions(d).let { l -> l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull() } }.getOrNull() }
    }
}

/** Explica el permiso y abre la pantalla justa. */
internal fun MainActivity.askTunes() {
    Popup(this).setTitle("Ver canción y tapa").setMessage("Android solo dice qué suena a las apps con acceso a notificaciones. Por eso te va a avisar que ADA podría leerlas, pero le pedí que no me pase ninguna: solo miro el reproductor.\n\nEn la pantalla que se abre, prendé «ADA, qué suena»." + if (Build.VERSION.SDK_INT >= 33) "\n\nSi aparece «Ajuste restringido», tocá «Info de la app», después ⋮ arriba a la derecha y «Permitir ajustes restringidos». Volvé acá y probá otra vez." else "")
        .setPositiveButton("Abrir") { _, _ -> val all = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            if (Build.VERSION.SDK_INT >= 30) try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(this, Tunes::class.java).flattenToString())) } catch (e: Exception) { go(all) } else go(all) }
        .setNeutralButton("Info de la app") { _, _ -> go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }.setNegativeButton("Ahora no", null).show()
}
