package app.ada.movil

import android.app.Activity
import android.app.KeyguardManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/** Prende la pantalla y acompaña la llamada encima del bloqueo, con el mismo reborde. El desbloqueo lo pide recién cuando el pedido lo necesita. */
class UnlockActivity : Activity() {
    private lateinit var halo: HaloView
    private lateinit var note: TextView
    private val locked get() = getSystemService(KeyguardManager::class.java).isKeyguardLocked
    private var asked = false
    private var leaving = false
    private var again = false
    private val needed get() = AdaService.instance?.needsUnlock == true

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        current = this
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val d = resources.displayMetrics.density
        halo = HaloView(this) { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }
        note = TextView(this).apply {
            text = if (needed) UNLOCK else LISTENING; textSize = 18f; setTextColor(0xFFFBF0FF.toInt()); gravity = Gravity.CENTER
            setShadowLayer(8 * d, 0f, 0f, Color.BLACK); alpha = 0f
        }
        setContentView(FrameLayout(this).apply {
            addView(halo, FrameLayout.LayoutParams(-1, -1))
            addView(note, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            addView(backButton(context) { AdaService.instance?.interrupt(); leave() }, FrameLayout.LayoutParams((56 * d).toInt(), (56 * d).toInt(), Gravity.BOTTOM or Gravity.LEFT).apply { leftMargin = (24 * d).toInt(); bottomMargin = (72 * d).toInt() })
            // Si cerró el pedido del PIN sin querer, con un toque vuelve.
            setOnClickListener { ask() }
        })
        if (!locked) { AdaService.instance?.unlocked(); leave(); return }
        halo.show(true); note.animate().alpha(1f).setDuration(500).start()
    }

    /** Recién con la pantalla prendida y esta ventana al frente: antes, Android cancela el pedido. */
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has && needed && !asked) waitForScreen(0) }

    /** Ya hay un pedido esperando. false si esta pantalla se está yendo y hace falta otra. */
    fun need(): Boolean {
        if (leaving || isDestroyed) return false
        note.text = UNLOCK; asked = false; again = false; waitForScreen(0); return true
    }

    private fun waitForScreen(tries: Int) {
        if (leaving || asked || isDestroyed) return
        if (!getSystemService(PowerManager::class.java).isInteractive && tries < 40) { halo.postDelayed({ waitForScreen(tries + 1) }, 100); return }
        asked = true
        halo.postDelayed({ ask() }, 900)
    }

    private fun ask() {
        if (leaving || isDestroyed) return
        if (!locked) { AdaService.instance?.unlocked(); leave(); return }
        val since = SystemClock.uptimeMillis()
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { AdaService.instance?.unlocked(); leave() }
            // Si se cancela enseguida no fue la persona: se pide una vez más.
            override fun onDismissCancelled() { if (!again && SystemClock.uptimeMillis() - since < 1500) { again = true; halo.postDelayed({ ask() }, 500) } }
        })
    }

    fun leave() {
        if (leaving) return
        leaving = true
        note.animate().alpha(0f).setDuration(200).start()
        if (halo.presence == 0f) { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) } else halo.show(false)
    }

    override fun onDestroy() { if (current === this) current = null; super.onDestroy() }

    companion object { @Volatile var current: UnlockActivity? = null; private const val LISTENING = "Te escucho"; private const val UNLOCK = "Desbloqueá el celular\npara seguir" }
}
