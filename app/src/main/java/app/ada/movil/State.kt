package app.ada.movil

import android.os.Handler
import android.os.Looper
import app.ada.movil.core.Hearing

enum class Phase { OFF, LOADING, WAITING, LISTENING, THINKING, SPEAKING }
class Message(val mine: Boolean, val text: String, val links: List<Pair<String, String>> = emptyList(), val error: Boolean = false, /** Quién habla, si no es ADA. */ val from: String = "", /** Nombres de imágenes guardadas. */ val images: List<String> = emptyList(), /** La interrumpieron antes de terminar de decirlo. */ val cut: Boolean = false, /** Respuestas para tocar. */ val options: List<String> = emptyList(), /** Un mensaje para Duet: 1 sin mandar, 2 mandado. */ val draft: Int = 0, /** Cómo reaccionó la persona, y si lo guardó. */ val mark: String = "") {
    fun with(text: String = this.text, cut: Boolean = this.cut, images: List<String> = this.images) = Message(mine, text, links, error, from, images, cut, options, draft, mark)
}

/** Lo que la pantalla necesita saber del servicio. */
data class State(val phase: Phase = Phase.OFF, val line: String = "", val messages: List<Message> = emptyList(), val problem: String? = null, val voiceProblem: String? = null,
    /** La respuesta mientras se va escribiendo. */ val partial: String = "", /** Una pregunta de sí o no que espera respuesta. */ val asking: String? = null, /** El mensaje para Duet que espera un sí. */ val draft: String? = null, val errands: List<Errand> = emptyList(),
    /** Están hablando, y no escribiendo. */ val aloud: Boolean = false, /** La charla abierta. */ val chat: String = "",
    // ---- El intercambio de ahora, para la ventana flotante ----
    /** Lo que se le va entendiendo a la persona. */ val hearing: Hearing = Hearing(), /** Se oye a la persona en este instante. */ val talking: Boolean = false,
    /** Lo último que pidió, ya entero. */ val said: String = "", /** Lo que se le contestó a eso. */ val reply: Message? = null, /** La frase que está sonando. */ val saying: String = "",
    /** El micrófono está apagado a pedido de la persona. */ val muted: Boolean = false,
    /** El anillo está abajo, sobre el micrófono, y se ve la charla. */ val low: Boolean = false, /** La persona está compartiendo la pantalla: la mira cada vez que le habla. */ val sharing: Boolean = false) {
    companion object {
        @Volatile var now = State(); private set
        @Volatile var level = 0f
        @Volatile var voiceLevel = 0f
        var watcher: ((State) -> Unit)? = null
        /** La ventana flotante mira lo mismo que la pantalla de la app. */
        var floating: ((State) -> Unit)? = null
        private val main = Handler(Looper.getMainLooper())

        @Synchronized fun update(f: State.() -> State) { now = now.f(); main.post { watcher?.invoke(now); floating?.invoke(now) } }
        fun restore(old: List<Message>) = update { if (messages.isEmpty()) copy(messages = old) else this }
        fun add(m: Message) = update { copy(messages = (messages + m).takeLast(60)) }
    }
}
