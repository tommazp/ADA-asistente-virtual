package app.ada.movil

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.ada.movil.core.To

/** Avisa cuando contesta Duet. De las demás apps solo junta los avisos de las que la persona eligió, en memoria: no quedan guardados. */
class Notices : NotificationListenerService() {
    override fun onListenerConnected() { instance = this }
    override fun onListenerDisconnected() { instance = null }

    override fun onNotificationPosted(s: StatusBarNotification) {
        if (s.packageName != To.DUET.pkg) { gather(s); return }
        val n = s.notification; if (n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val e = n.extras
        val text = (e.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle)?.getCharSequence("text")
            ?: e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT) ?: return
        answer = n.actions?.firstOrNull { it.remoteInputs?.any { r -> r.allowFreeFormInput } == true }
        AdaService.instance?.heard(To.DUET, text.toString().trim())
    }

    private fun gather(s: StatusBarNotification) {
        val n = s.notification; if (s.packageName !in Store(this).heardApps || n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val t = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty(); val x = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty(); if (t.isEmpty() && x.isEmpty()) return
        val name = runCatching { packageManager.run { getApplicationLabel(getApplicationInfo(s.packageName, 0)).toString() } }.getOrDefault(s.packageName)
        synchronized(kept) { kept.remove(s.key); kept[s.key] = Missed(name, t.take(80), x.take(300)); while (kept.size > 60) kept.remove(kept.keys.first()) }
    }
    /** Si ya lo sacó de la pantalla, no se lo perdió. */
    override fun onNotificationRemoved(s: StatusBarNotification) { synchronized(kept) { kept.remove(s.key) } }

    class Missed(val app: String, val title: String, val text: String)
    companion object {
        private val kept = LinkedHashMap<String, Missed>()
        fun missed(): List<Missed> = synchronized(kept) { kept.values.toList().reversed() }
        @Volatile var instance: Notices? = null; private set
        @Volatile private var answer: Notification.Action? = null

        fun canReply() = answer != null
        /** Contesta desde la misma notificación, sin abrir la app. false si no se puede. */
        fun reply(c: Context, text: String): Boolean {
            val a = answer ?: return false; answer = null
            val inputs = a.remoteInputs ?: return false
            return runCatching {
                val i = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                RemoteInput.addResultsToIntent(inputs, i, Bundle().apply { inputs.filter { it.allowFreeFormInput }.forEach { putCharSequence(it.resultKey, text) } })
                a.actionIntent.send(c, 0, i); true
            }.getOrDefault(false)
        }
        fun forget() { answer = null }
        fun enabled(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it) == ComponentName(c, Notices::class.java) }
    }
}
