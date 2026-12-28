package app.ada.movil

import android.app.assist.AssistStructure
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionSession
import android.text.InputType
import android.util.Log
import android.view.View
import app.ada.movil.core.Glance
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** No se pudo o no la dejaron mirar. El mensaje es para la persona; no es una falla. */
class NoLook(m: String) : IllegalArgumentException(m)

/**
 * Mira la pantalla una sola vez, a pedido. Android se la da únicamente a la asistente del teléfono,
 * y solo si la persona dejó prendido el permiso de ver texto e imágenes. Las apps protegidas no se ven.
 */
object Eyes {
    const val LOOK = "mirar"
    class Seen(val image: Bitmap?, val text: String, /** Android tiene apagado el permiso de la asistente. */ val off: Boolean = false, val late: Boolean = false)

    private class Wait(val id: Long) {
        val done = CountDownLatch(1); var image: Bitmap? = null; var text = ""; var off = false; var left = 0; var failed = false; var session: VoiceInteractionSession? = null
        @Synchronized fun got(n: Int) { left = left and n.inv(); if (left == 0) done.countDown() }
    }
    @Volatile internal var service: AssistantService? = null
    @Volatile private var wait: Wait? = null
    private val main = Handler(Looper.getMainLooper())

    /** Espera la captura. Va fuera del hilo de la pantalla. */
    @Synchronized fun look(limit: Long = 5000): Seen {
        val s = service ?: return Seen(null, "", off = true); val w = Wait(System.nanoTime()); wait = w
        main.post { try { s.showSession(Bundle().apply { putLong(LOOK, w.id) }, VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT) } catch (e: Exception) { Log.w("ADA", "mirar: ${e.javaClass.simpleName}"); w.failed = true; w.done.countDown() } }
        val ok = try { w.done.await(limit, TimeUnit.MILLISECONDS) } finally { wait = null; main.post { w.session?.let { runCatching { it.hide() } } } }
        return synchronized(w) { Seen(w.image, w.text, w.off, (!ok || w.failed) && w.image == null && w.text.isEmpty()) }
    }

    /** Se abrió la sesión. false si ya nadie la espera. */
    internal fun shown(s: VoiceInteractionSession, id: Long, flags: Int): Boolean {
        val w = wait?.takeIf { it.id == id } ?: return false
        synchronized(w) { w.session = s; w.left = flags and (VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT); w.off = flags and VoiceInteractionSession.SHOW_WITH_SCREENSHOT == 0 }
        w.got(0); return true
    }
    internal fun picture(b: Bitmap?) { val w = wait ?: return; synchronized(w) { w.image = b }; w.got(VoiceInteractionSession.SHOW_WITH_SCREENSHOT) }
    internal fun words(s: AssistStructure?) { val w = wait ?: return; val t = runCatching { read(s) }.getOrDefault(""); synchronized(w) { if (t.isNotEmpty()) w.text = t }; w.got(VoiceInteractionSession.SHOW_WITH_ASSIST) }

    private fun read(s: AssistStructure?): String {
        if (s == null) return ""
        val all = ArrayList<String>(); var left = 4000
        fun walk(n: AssistStructure.ViewNode, deep: Int) {
            if (left-- <= 0 || deep > 80 || n.visibility != View.VISIBLE || secret(n.inputType)) return
            (n.text?.toString()?.takeIf { it.isNotBlank() } ?: n.contentDescription?.toString())?.let { all += it }
            for (i in 0 until n.childCount) n.getChildAt(i)?.let { walk(it, deep + 1) }
        }
        for (i in 0 until s.windowNodeCount) s.getWindowNodeAt(i).rootViewNode?.let { walk(it, 0) }
        return Glance.gather(all)
    }
    /** Lo que se escribe en un campo de contraseña no se lee nunca. */
    internal fun secret(type: Int): Boolean {
        val v = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> v == InputType.TYPE_TEXT_VARIATION_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> v == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    /** ¿Llegó toda negra? Es lo que manda Android cuando la app no se deja ver. */
    internal fun blank(b: Bitmap): Boolean {
        val small = (if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b).let { Bitmap.createScaledBitmap(it, 32, 64, true) }
        // Las barras de arriba y de abajo se ven igual aunque la app esté tapada.
        val px = IntArray(32 * 54); small.getPixels(px, 0, 32, 0, 5, 32, 54)
        return Glance.blank(IntArray(px.size) { val c = px[it]; maxOf(c shr 16 and 255, c shr 8 and 255, c and 255) })
    }
}
