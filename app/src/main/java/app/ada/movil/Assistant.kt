package app.ada.movil

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * ADA como asistente del teléfono. Android solo deja abrir el micrófono sin tocar
 * nada, por ejemplo después de reiniciar, a la app elegida como asistente.
 */
class AssistantService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Eyes.service = this
        if (Store(this).on) AdaService.send(this)
    }
    override fun onShutdown() { Eyes.service = null; super.onShutdown() }
}

/** Al actualizar la app Android la cierra; esto la vuelve a despertar aunque nadie la abra. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (!Store(c).on || AdaService.instance != null) return
        // Recién puesta la versión nueva, o reiniciado el teléfono: el micrófono no se puede abrir desde acá.
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED || i.action == Intent.ACTION_BOOT_COMPLETED) { if (!Sleeper.start(c)) AdaService.send(c) } }
}

class AssistantSessionService : VoiceInteractionSessionService() {
    /** Botón o gesto de asistente: ADA contesta sin abrir nada. */
    override fun onNewSession(args: Bundle?) = object : VoiceInteractionSession(this) {
        // Para mirar no se abre ninguna ventana: taparía justo lo que hay que ver.
        override fun onPrepareShow(args: Bundle?, showFlags: Int) { super.onPrepareShow(args, showFlags); setUiEnabled(args?.containsKey(Eyes.LOOK) != true) }
        override fun onShow(args: Bundle?, showFlags: Int) {
            super.onShow(args, showFlags)
            if (args?.containsKey(Eyes.LOOK) == true) { if (!Eyes.shown(this, args.getLong(Eyes.LOOK), showFlags and userDisabledShowContext.inv())) hide(); return }
            Store(context).on = true
            AdaService.send(context, AdaService.LISTEN)
            hide()
        }
        override fun onHandleScreenshot(b: Bitmap?) = Eyes.picture(b)
        @Deprecated("La forma nueva termina llamando a esta") override fun onHandleAssist(d: Bundle?, s: AssistStructure?, c: AssistContent?) = Eyes.words(s)
    }
}

/** El asistente del teléfono también atiende el dictado de otras apps; se resuelve acá mismo, sin internet. */
class DictationService : RecognitionService() {
    private val main = Handler(Looper.getMainLooper())
    private var current: Callback? = null

    override fun onStartListening(i: Intent?, cb: Callback) {
        current = cb
        val ok = AdaService.instance?.dictate { t ->
            main.post {
                if (current !== cb) return@post
                current = null
                runCatching {
                    cb.endOfSpeech()
                    if (t.isBlank()) cb.error(SpeechRecognizer.ERROR_NO_MATCH)
                    else cb.results(Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(t)) })
                }
            }
        } ?: false
        if (!ok) { current = null; cb.error(SpeechRecognizer.ERROR_CLIENT); return }
        cb.readyForSpeech(Bundle())
        main.postDelayed({ if (current === cb) { onCancel(cb); runCatching { cb.error(SpeechRecognizer.ERROR_SPEECH_TIMEOUT) } } }, 10_000)
    }

    override fun onStopListening(cb: Callback) {}
    override fun onCancel(cb: Callback?) { current = null; AdaService.instance?.stopTeaching() }
}
