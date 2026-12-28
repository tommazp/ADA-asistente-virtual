package app.ada.movil.core
import org.junit.Assert.*
import org.junit.Test
class DeckTest {
    @Test fun botones() { fun d(i: String, n: String = "") = Deck.of(i, n)
        for (x in listOf("Like", "Me gusta", "THUMBS_UP", "ADD_TO_COLLECTION", "favorite")) assertEquals(x, Deck.Does.LIKE, d(x))
        for (x in listOf("Unlike", "Undo like", "Quitar me gusta", "REMOVE_FROM_COLLECTION")) assertEquals(x, Deck.Does.LIKED, d(x))
        for (x in listOf("Dislike", "No me gusta", "thumbs_down", "Shuffle", "Repetir")) assertEquals(x, Deck.Does.OTHER, d(x))
        assertEquals(Deck.Does.SAVE, d("x", "Descargar")); assertEquals(Deck.Does.SAVED, d("x", "Quitar descarga")) }
    @Test fun tiempo() { assertEquals(12_000, Deck.at(10_000, 1000, 3000, 1f, true, 60_000)); assertEquals(10_000, Deck.at(10_000, 1000, 3000, 1f, false, 60_000)); assertEquals(60_000, Deck.at(59_000, 0, 9000, 1f, true, 60_000)); assertEquals("3:14", Deck.clock(194_000)); assertEquals("1:02:03", Deck.clock(3_723_000)) }
}
