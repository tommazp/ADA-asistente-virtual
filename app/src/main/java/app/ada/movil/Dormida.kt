package app.ada.movil

import android.app.Activity
import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log

/**
 * Espera a que la persona desbloquee el teléfono para despertar a ADA, sin escuchar nada mientras tanto. Hace falta
 * después de reiniciar o si Android la cerró: el micrófono solo se puede abrir con algo de ADA a la vista, salvo que
 * sea la asistente del teléfono. Solo corre si la persona la dejó prendida.
 */
class Sleeper : Service() {
    private val main = Handler(Looper.getMainLooper()); private var tries = 0
    private val ears = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { main.removeCallbacks(look); main.postDelayed(look, 600) } }
    private val look = Runnable { look() }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); registerReceiver(ears, IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_ON) }) }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val n = AdaService.quietNote(this, "Esperando que desbloquees")
        try { if (Build.VERSION.SDK_INT >= 34) startForeground(4, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(4, n) } catch (e: Exception) { Log.w("ADA", "dormida", e); AdaService.offerTap(this); stopSelf(); return START_NOT_STICKY }
        // Si es la asistente, Android la despierta sola: le da un momento.
        main.removeCallbacks(look); main.postDelayed(look, 4000); return START_NOT_STICKY
    }
    private fun look() {
        if (AdaService.instance != null || !Store(this).on) { stopSelf(); return }
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked || !getSystemService(PowerManager::class.java).isInteractive) return
        if (tries++ >= 3) { AdaService.offerTap(this); stopSelf(); return }
        runCatching { startActivity(Intent(this, WakeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }.onFailure { Log.w("ADA", "despertar", it) }
        main.removeCallbacks(look); main.postDelayed(look, 5000)
    }
    override fun onDestroy() { main.removeCallbacksAndMessages(null); runCatching { unregisterReceiver(ears) }; super.onDestroy() }

    companion object {
        private var last = 0L
        /** Falso si no se puede: sin «Aparecer encima» Android no la dejaría volver sola. */
        fun start(c: Context): Boolean { if (!Store(c).on || !Settings.canDrawOverlays(c)) return false
            val t = SystemClock.elapsedRealtime(); if (last > 0 && t - last < 60_000) return false; last = t
            return runCatching { c.startForegroundService(Intent(c, Sleeper::class.java)) }.onFailure { Log.w("ADA", "dormida", it) }.isSuccess }
    }
}

/** Un parpadeo transparente: con esto a la vista, Android deja abrir el micrófono. */
class WakeActivity : Activity() {
    private var done = false
    override fun onCreate(b: Bundle?) { super.onCreate(b); window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) }
    override fun onResume() { super.onResume(); if (done) return; done = true; if (Store(this).on && AdaService.instance == null) AdaService.send(this)
        Handler(Looper.getMainLooper()).postDelayed({ finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }, 500) }
}
