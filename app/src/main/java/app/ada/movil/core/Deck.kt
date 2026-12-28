package app.ada.movil.core

import java.text.Normalizer

/** Qué hace cada botón propio que un reproductor ofrece. Cada app los nombra a su manera, en su idioma. */
object Deck {
    enum class Does { LIKE, LIKED, SAVE, SAVED, OTHER }
    private val no = listOf("dislike", "thumbs_down", "thumb_down", "thumbs down", "no me gusta")
    private val undo = listOf("unlike", "unfavorite", "remove", "undo", "quitar", "sacar", "eliminar", "deshacer", "liked")
    private val like = listOf("like", "favorit", "thumbs_up", "thumb_up", "thumbs up", "heart", "me gusta", "collection")
    private val save = listOf("download", "descarg", "offline")
    fun of(id: String, name: String): Does { val t = Normalizer.normalize("$id $name".lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return when { save.any { it in t } -> if ("downloaded" in t || "descargad" in t || undo.any { it in t }) Does.SAVED else Does.SAVE
            no.any { it in t } -> Does.OTHER
            like.any { it in t } -> if (undo.any { it in t }) Does.LIKED else Does.LIKE
            else -> Does.OTHER } }
    /** Por dónde va, sin preguntarle a la app a cada rato. */
    fun at(position: Long, updated: Long, now: Long, speed: Float, playing: Boolean, whole: Long): Long = (if (playing) position + ((now - updated).coerceAtLeast(0) * speed).toLong() else position).coerceIn(0, whole.coerceAtLeast(0))
    fun clock(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
}
