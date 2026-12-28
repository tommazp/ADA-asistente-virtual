package app.ada.movil.core

import kotlin.math.hypot
import kotlin.math.roundToInt

// Lo que la ventana flotante decide sin depender de Android: dónde va, qué estado muestra y qué se puede tocar.

/** Lo que se le va entendiendo a la persona: [steady] ya no cambió entre una vuelta y la otra; [loose] todavía puede cambiar. */
data class Hearing(val steady: String = "", val loose: String = "") {
    val text get() = (steady + " " + loose).trim()
    val empty get() = steady.isEmpty() && loose.isEmpty()

    /**
     * Llega el texto entero otra vez, corregido o más largo: reemplaza al anterior, nunca se suma.
     * Lo que coincide con la vuelta anterior desde el principio se da por firme.
     */
    fun next(whole: String, done: Boolean = false): Hearing {
        val now = words(whole); if (done || now.isEmpty()) return Hearing(now.joinToString(" "))
        val old = words(text); var n = 0
        while (n < now.size && n < old.size && plain(now[n]) == plain(old[n])) n++
        return Hearing(now.take(n).joinToString(" "), now.drop(n).joinToString(" "))
    }
    private companion object {
        fun words(t: String) = t.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        fun plain(w: String) = java.text.Normalizer.normalize(w.lowercase(), java.text.Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
    }
}

/** Lo que se muestra al lado del aro. Sale siempre de algo que está pasando de verdad. */
enum class Stage(val label: String) {
    IDLE("En reposo"), CONNECTING("Preparándome"), PAUSED("Micrófono en pausa"), LISTENING("Escuchando"), USER_SPEAKING("Te oigo"),
    PROCESSING("Procesando"), SPEAKING("Hablando"), INTERRUPTED("Me interrumpiste"), SHOWING_CONTENT("Listo"), ERROR("Algo falló");

    companion object {
        fun of(ready: Boolean, listening: Boolean, thinking: Boolean, speaking: Boolean, talking: Boolean, muted: Boolean, cut: Boolean, failed: Boolean, content: Boolean): Stage = when {
            speaking -> SPEAKING
            thinking -> PROCESSING
            muted -> PAUSED
            !ready -> CONNECTING
            listening && talking -> USER_SPEAKING
            listening && cut -> INTERRUPTED
            listening -> LISTENING
            failed -> ERROR
            content -> SHOWING_CONTENT
            else -> IDLE
        }
    }
}

/** Un rectángulo en píxeles; [right] y [bottom] quedan afuera. */
data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = (right - left).coerceAtLeast(0)
    val height get() = (bottom - top).coerceAtLeast(0)
}
data class Spot(val x: Int, val y: Int)

/**
 * Dónde va una ventana flotante.
 *
 * Los cálculos [axis], [move] y [dragged] están adaptados de JetOverlay (PositionClamp, OverlayPlacement y DragTracker),
 * Copyright de sus autores, licencia Apache 2.0, commit 74e9d9d. Cambios: reescritos en un solo objeto, sin Compose,
 * y guardando la posición como fracción. Ver THIRD_PARTY_NOTICES.md.
 */
object Place {
    /** Una ventana que entra queda entera adentro; una más grande que el lugar lo cubre entero, para poder agarrarla siempre. */
    fun axis(at: Int, size: Int, from: Int, to: Int): Int { val max = to - size.coerceAtLeast(0); return if (from <= max) at.coerceIn(from, max) else at.coerceIn(max, from) }
    fun clamp(x: Int, y: Int, w: Int, h: Int, a: Area) = Spot(axis(x, w, a.left, a.right), axis(y, h, a.top, a.bottom))

    /** Qué parte del recorrido posible lleva hecha, de 0 a 1: así se guarda, y vale igual al girar la pantalla o en otra. */
    fun part(at: Int, size: Int, from: Int, to: Int): Float { val room = to - from - size; return if (room > 0) ((at - from).toFloat() / room).coerceIn(0f, 1f) else 0.5f }
    fun whole(part: Float, size: Int, from: Int, to: Int): Int = (from + part.coerceIn(0f, 1f) * (to - from - size)).roundToInt()

    /** Al girar conserva la misma fracción: la que estaba pegada a un borde sigue pegada. */
    fun move(s: Spot, w: Int, h: Int, old: Area, new: Area) = clamp(whole(part(s.x, w, old.left, old.right), w, new.left, new.right), whole(part(s.y, h, old.top, old.bottom), h, new.top, new.bottom), w, h, new)

    /** Desde dónde se apoyó el dedo, y no sumando pasitos: el punto tocado queda siempre abajo del dedo. */
    fun dragged(start: Spot, dx: Float, dy: Float) = Spot(start.x + dx.roundToInt(), start.y + dy.roundToInt())

    /** El costado más cercano, para la burbuja chica. */
    fun side(x: Int, w: Int, a: Area) = if (x + w / 2 < a.left + a.width / 2) a.left else a.right - w
}

/** Diferencia un toque de un arrastre, y un arrastre de un gesto hacia arriba o hacia abajo. */
class Finger(private val slop: Float, private val far: Float) {
    enum class Kind { TAP, DRAG, UP, DOWN }
    private var x0 = 0f; private var y0 = 0f
    var moved = false; private set
    fun down(x: Float, y: Float) { x0 = x; y0 = y; moved = false }
    /** Devuelve true desde que deja de ser un toque. */
    fun move(x: Float, y: Float): Boolean { if (!moved && hypot(x - x0, y - y0) > slop) moved = true; return moved }
    fun up(x: Float, y: Float): Kind { move(x, y); val dx = x - x0; val dy = y - y0
        return if (!moved) Kind.TAP else if (dy < -far && -dy > kotlin.math.abs(dx)) Kind.UP else if (dy > far && dy > kotlin.math.abs(dx)) Kind.DOWN else Kind.DRAG }
}

/** Lo que se puede mostrar en la ventana. Cada tarjeta sale de datos con forma, nunca de texto suelto de la IA. */
sealed class Card {
    data class Picture(val name: String) : Card()
    data class Gallery(val names: List<String>) : Card()
    data class Document(val ref: String) : Card()
    data class Link(val title: String, val url: String) : Card()
    data class Tunes(val list: List<Song>) : Card()
    /** Un permiso o una pregunta que espera respuesta. [duet]: la hizo otra app y también se puede dejar para después. */
    data class Ask(val question: String, val answers: List<String>, val duet: Boolean) : Card()
    /** Se puede volver a pedir lo mismo. */
    data class Retry(val said: String) : Card()
    /** Para seguir la charla con un toque: lo que se lee y lo que se manda. */
    data class Options(val list: List<Pair<String, String>>) : Card()

    companion object {
        fun of(images: List<String>, links: List<Pair<String, String>>, asking: String?, duet: String, failed: Boolean, said: String, options: List<Pair<String, String>>): List<Card> = buildList {
            val pics = images.filterNot(Attach::isRef).distinct()
            if (pics.size == 1) add(Picture(pics[0])) else if (pics.isNotEmpty()) add(Gallery(pics))
            images.filter(Attach::isFile).distinct().forEach { add(Document(it)) }
            Song.all(images).distinctBy { it.key }.let { if (it.isNotEmpty()) add(Tunes(it)) }
            links.mapNotNull { (t, u) -> address(u)?.let { Link(t.trim().ifEmpty { host(it) }, it) } }.distinctBy { it.url }.take(8).forEach { add(it) }
            if (asking != null) add(Ask(asking.removePrefix(duet), if ("siempre" in asking) listOf("Sí", "Siempre", "No") else listOf("Sí", "No"), duet.isNotEmpty() && asking.startsWith(duet)))
            else if (failed && said.isNotBlank()) add(Retry(said))
            else if (options.isNotEmpty()) add(Options(options.take(4)))
        }

        /** Solo páginas web: nada de otros esquemas, ni direcciones con usuario y clave o caracteres raros que escondan a dónde van. */
        fun address(u: String): String? = u.trim().takeIf { it.length <= 2000 && it.none { c -> c.isWhitespace() || c.isISOControl() || c == '\\' } }?.let { s -> runCatching { java.net.URI(s) }.recoverCatching { java.net.URL(s).let { java.net.URI(it.protocol, null, it.host, it.port, null, null, null) } }.getOrNull()
            ?.takeIf { it.scheme?.lowercase() in listOf("http", "https") && !it.host.isNullOrBlank() && it.rawUserInfo == null && '@' !in s.substringAfter("://").substringBefore('/') }?.let { s } }
        fun host(u: String) = u.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")

        /** Respuestas rápidas según lo último que se dijo. */
        fun replies(text: String, from: String = "", images: List<String> = emptyList()): List<Pair<String, String>> = when {
            images.any(Song::isRef) -> listOf("Escuchá de nuevo" to "¿Qué canción es esta?", "No es ninguna" to "No es ninguna de esas. ")
            from.isNotEmpty() -> listOf("Contestarle" to "$from, ")
            text.trimEnd().endsWith("?") -> listOf("Sí" to "Sí", "No" to "No", "Explicame mejor" to "Explicame mejor eso")
            text.length > 90 -> listOf("Contame más" to "Contame más de eso", "Más corto" to "Decímelo más corto", "Pasárselo a Duet" to "Pasale eso a Duet")
            else -> emptyList()
        }
    }
}

/** Sigue en el texto escrito por dónde va la voz. */
class Follow {
    var at = 0; private set
    fun clear() { at = 0 }
    /** Dónde termina la frase [said] dentro de [shown]. Si no aparece tal cual, se queda donde estaba. */
    fun reach(shown: String, said: String): Int {
        if (at > shown.length) at = 0
        val s = said.trim(); if (s.isEmpty()) return at
        val i = shown.indexOf(s, (at - s.length).coerceAtLeast(0)); if (i >= 0) at = i + s.length
        return at
    }
}
