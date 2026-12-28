package app.ada.movil.core

/**
 * El ritmo de cada uno: si le contestó y la persona seguía hablando, la próxima espera un poco más;
 * si las charlas vienen bien, de a poco vuelve a apurarse. Se guarda como un número y nada más.
 */
class Rhythm(from: Double = 0.0, private val keep: (Double) -> Unit = {}) {
    @Volatile var extra = from.coerceIn(0.0, MOST); private set
    /** Contestó antes de tiempo. */
    @Synchronized fun early() { extra = (extra + 0.25).coerceAtMost(MOST); keep(extra) }
    /** Esta vez esperó bien. */
    @Synchronized fun fine() { if (extra <= 0) return; extra = (extra - 0.03).coerceAtLeast(0.0); keep(extra) }
    /** Cuánto silencio tiene que haber para la charla en vivo, en milisegundos. */
    fun silence(calm: Double) = (400 + calm * 400 + extra * 500).toInt().coerceIn(500, 1300)
    companion object { const val MOST = 1.0 }
}

/** «Muteame», «callado», «no me escuches»: apaga el micrófono sin cortar la charla. Para volver se toca el botón, porque ya no oye. */
object Ring {
    private val DOWN = Regex("(baj[aá]|achic[aá]|corr[eé]|sac[aá]|esconde|escond[eé])(me|lo)? (el|ese) (anillo|circulo|aro)( .{0,20})?|(mostrame|mostra|quiero ver|dejame ver|abri|pone|poneme) (la charla|la conversacion|los globos|el globo|el texto|los mensajes|lo que hablamos|lo que decis|lo que dijiste)( .{0,20})?")
    private val UP = Regex("(subi|agranda|mostrame|volve a mostrar|pone|trae) (el|ese) (anillo|circulo|aro)( .{0,20})?|(solo|dejame solo|mostrame solo|quiero ver solo) el (anillo|circulo|aro)|(sac[aá]|escond[eé]|oculta|cerra) (la charla|la conversacion|los globos|el globo|el texto|los mensajes)( de la pantalla)?")
    /** true: bajarlo y ver la charla. false: solo el anillo. */
    fun asks(text: String): Boolean? { val t = Wake.words(text).joinToString(" ").removePrefix("che ").removePrefix("ada ").removeSuffix(" por favor").removeSuffix(" ada"); return if (UP.matches(t)) false else if (DOWN.matches(t)) true else null }
}

/** Silenciarse. */
object Mute {
    private const val WHILE = "(?: (?:un (?:rato|ratito|toque|momento|segundo|cachito|minuto)|por ahora|ahora|mas|ada|por favor|dale|ya))*"
    private val ASKS = Regex("(?:(?:che|ada|bueno|dale|a ver|por favor|ahora|podes) )*(?:" +
        "mute|mutedo|muteado|muted|mutear|mutea|muteame|mutearme|(?:ponme|poneme|ponete|quedate|modo) (?:en )?(?:mute|callado|silencio)|callado|" +
        "silenciame|silenciarme|silencio de microfono|(?:mutea|mutear|silencia|silenciar|apaga|apagar|apagame|corta|cortar|cortame|pausa|pausar|pausame|cerra|cerrar|desactiva|desactivar) (?:el |mi )?(?:microfono|micro|mic)|" +
        "(?:microfono|micro|mic) (?:apagado|callado|en mute|en pausa|silenciado)|no me (?:escuches|oigas)|(?:deja|dejes) de (?:escucharme|escuchar|oirme)" +
        ")$WHILE")
    fun asks(text: String) = Wake.words(text).let { w -> w.size in 1..10 && ASKS.matches(w.joinToString(" ")) }
}
