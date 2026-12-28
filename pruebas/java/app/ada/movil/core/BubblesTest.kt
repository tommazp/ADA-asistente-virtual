package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class BubblesTest {
    @Test fun loQueVaEntendiendoNoSeRepite() {
        var h = Hearing(); assertTrue(h.empty)
        h = h.next("Poné"); assertEquals(Hearing("", "Poné"), h)
        h = h.next("Poné música de"); assertEquals(Hearing("Poné", "música de"), h)
        h = h.next("Pone música de los Redondos"); assertEquals(Hearing("Pone música de", "los Redondos"), h)
        // Se corrige: reemplaza, no suma.
        h = h.next("Poné música de los Piojos"); assertEquals("Poné música de los Piojos", h.text); assertEquals("Piojos", h.loose)
        assertEquals(Hearing("Poné música de Los Piojos."), h.next("Poné  música de Los Piojos.", true)); assertTrue(h.next("  ").empty)
    }
    @Test fun estados() {
        fun s(ready: Boolean = true, l: Boolean = false, t: Boolean = false, sp: Boolean = false, talk: Boolean = false, m: Boolean = false, cut: Boolean = false, f: Boolean = false, c: Boolean = false) = Stage.of(ready, l, t, sp, talk, m, cut, f, c)
        assertEquals(Stage.IDLE, s()); assertEquals(Stage.CONNECTING, s(ready = false)); assertEquals(Stage.LISTENING, s(l = true)); assertEquals(Stage.USER_SPEAKING, s(l = true, talk = true, cut = true)); assertEquals(Stage.PROCESSING, s(t = true, m = true))
        assertEquals(Stage.SPEAKING, s(sp = true, talk = true)); assertEquals(Stage.INTERRUPTED, s(l = true, cut = true)); assertEquals(Stage.PAUSED, s(l = true, m = true)); assertEquals(Stage.ERROR, s(f = true, c = true)); assertEquals(Stage.SHOWING_CONTENT, s(c = true))
    }
    @Test fun lugar() {
        val a = Area(8, 50, 1088, 2300)
        assertEquals(Spot(8, 50), Place.clamp(-400, -9, 200, 200, a)); assertEquals(Spot(888, 2100), Place.clamp(5000, 9999, 200, 200, a)); assertEquals(Spot(300, 700), Place.clamp(300, 700, 200, 200, a))
        assertTrue(Place.axis(0, 3000, 8, 1088).let { it <= 8 && it + 3000 >= 1088 })
        // Pegada a la derecha y abajo, sigue pegada al girar; y vuelve al mismo lugar.
        val b = Area(100, 8, 2300, 1000); val s = Place.move(Spot(888, 50), 200, 200, a, b); assertEquals(Spot(2100, 8), s); assertEquals(Spot(888, 50), Place.move(s, 200, 200, b, a))
        assertEquals(8, Place.side(300, 200, a)); assertEquals(888, Place.side(700, 200, a)); assertEquals(Spot(15, 7), Place.dragged(Spot(10, 10), 5.4f, -3.2f)); assertEquals(.5f, Place.part(3, 5000, 0, 10), 0f)
    }
    @Test fun toqueOArrastre() {
        val f = Finger(10f, 60f)
        fun go(dx: Float, dy: Float): Finger.Kind { f.down(100f, 100f); f.move(100 + dx / 2, 100 + dy / 2); return f.up(100 + dx, 100 + dy) }
        assertEquals(Finger.Kind.TAP, go(4f, -5f)); assertEquals(Finger.Kind.UP, go(20f, -90f)); assertEquals(Finger.Kind.DOWN, go(-20f, 90f)); assertEquals(Finger.Kind.DRAG, go(200f, 90f)); assertEquals(Finger.Kind.DRAG, go(0f, 30f))
        // Fue y volvió: no es un toque.
        f.down(0f, 0f); f.move(50f, 0f); assertEquals(Finger.Kind.DRAG, f.up(0f, 0f))
    }
    @Test fun direcciones() {
        for (u in listOf("https://ole.com.ar/nota?id=1", "http://a.b", "HTTPS://A.b/x")) assertEquals(u, Card.address(u))
        for (u in listOf("javascript:alert(1)", "file:///sdcard/x", "content://a/b", "intent://x#Intent;end", "https://", "https://banco.com@malo.com/", "https://a.b/ c", "https://a\\b", "", "tel:123", "data:text/html,x")) assertNull(u, Card.address(u))
        assertNotNull("con acentos o barras raras en la ruta", Card.address("https://a.com/ñandú|x")); assertEquals("ole.com.ar", Card.host("https://www.ole.com.ar/x"))
    }
    @Test fun tarjetas() {
        val f = "archivo:12:lista.pdf".let { r -> if (Attach.isRef(r)) r else Attach.ref("12", "lista.pdf") }
        fun of(i: List<String> = emptyList(), l: List<Pair<String, String>> = emptyList(), ask: String? = null, bad: Boolean = false, o: List<Pair<String, String>> = emptyList()) = Card.of(i, l, ask, "Chamigo: ", bad, "lo que dije", o)
        assertEquals(listOf(Card.Picture("a"), Card.Document(f)), of(listOf("a", f, "a"))); assertEquals(listOf(Card.Gallery(listOf("a", "b"))), of(listOf("a", "b")))
        assertEquals(listOf(Card.Link("Olé", "https://ole.com.ar"), Card.Link("x.com", "https://x.com/a")), of(l = listOf("Olé" to "https://ole.com.ar", "malo" to "javascript:x", " " to "https://x.com/a", "otra vez" to "https://x.com/a")))
        assertEquals(listOf(Card.Ask("¿Lo mando?", listOf("Sí", "No"), false)), of(ask = "¿Lo mando?", bad = true, o = listOf("Más" to "más"))); assertEquals(listOf(Card.Ask("¿Dejo que lo haga siempre?", listOf("Sí", "Siempre", "No"), true)), of(ask = "Chamigo: ¿Dejo que lo haga siempre?"))
        assertEquals(listOf(Card.Retry("lo que dije")), of(bad = true, o = listOf("a" to "b"))); assertEquals(4, (of(o = List(9) { "$it" to "x" }).single() as Card.Options).list.size); assertTrue(of().isEmpty())
    }
    @Test fun seguirLaVoz() {
        val f = Follow(); val t = "Hola. Son las tres. Hola. Chau."
        assertEquals(5, f.reach(t, "Hola.")); assertEquals(19, f.reach(t, "Son las tres.")); assertEquals(25, f.reach(t, "Hola.")); assertEquals(25, f.reach(t, "no está")); assertEquals(31, f.reach(t, "Chau.")); f.clear(); assertEquals(5, f.reach(t, "Hola.")); assertEquals(0, Follow().reach("", "x"))
    }

    // ---- El oído cuenta lo que va entendiendo ----

    /** Habla de verdad (con sonido) entre [from] y [to]; lo transcripto crece con lo que duró. */
    private class Heard(val on: Boolean, cost: Long = 0) {
        val log = ArrayList<Pair<String, Boolean>>(); val said = ArrayList<String>(); var n = 0L; var calls = 0; var at = 0L
        private val words = "quiero que me busques un lugar para comer cerca".split(" ")
        private var sent = false
        private val seg = object : Segmenter { override fun accept(chunk: FloatArray) { n += chunk.size }; override fun speaking() = n in 32000..104000; override fun next() = if (n > 104000 && !sent) { sent = true; 32000L to 64000 } else null }
        val l = Listener(seg, { a -> calls++; Thread.sleep(cost); if (Near.level(a) < -60) "" else words.take((a.count { it != 0f } / 8000 + 1).coerceAtMost(words.size)).joinToString(" ") }, { VoicePrint() }, object : Listener.Out {
            override fun onCalled() {}; override fun onHearing() {}; override fun onCommand(text: String, audio: FloatArray) { said += text; at = n }; override fun onSilence() {}; override fun onStop() {}
            override fun onHeard(text: String, talking: Boolean) { log += text to talking }
        }, watched = { on })
        fun go(from: Long = 32000, to: Long = 96000, mode: () -> Unit = { l.listen(8.0) }): Heard { mode(); repeat(260) { val t = n; l.feed(FloatArray(512) { i -> if (t in from..to) (if (i % 2 == 0) .1f else -.1f) else 0f }) }; return this }
    }
    @Test fun muestraMientrasHabla() {
        val h = Heard(true).go(); println(h.log); val live = h.log.filter { it.second && it.first.isNotEmpty() }.map { it.first }
        assertTrue("se ve crecer: $live", live.size >= 4 && live.zipWithNext().all { (a, b) -> b.startsWith(a) || a == b }); assertEquals("" to true, h.log.first()); assertEquals(1, h.said.size)
        // Con la muestra apagada entiende lo mismo, igual de rápido, y transcribe menos.
        val off = Heard(false).go(); assertEquals(off.said, h.said); assertEquals(off.at, h.at); assertTrue(off.calls < h.calls)
        assertTrue(off.log.none { it.second && it.first.isNotEmpty() && it.first.split(" ").size < 8 })
    }
    @Test fun enUnTelefonoLentoMuestraMenos() { val slow = Heard(true, 300).go().log.count { it.second && it.first.isNotEmpty() }; val fast = Heard(true).go().log.count { it.second && it.first.isNotEmpty() }; assertTrue("$slow < $fast", slow < fast) }
    /** Sin haberla llamado no muestra nada de lo que se habla alrededor. */
    @Test fun esperandoNoMuestraNada() { val h = Heard(true).go { h -> h; Unit }; assertTrue("${h.log}", h.log.isEmpty()) }
    private fun Heard.go(f: (Heard) -> Unit) = go(mode = { f(this) })
}
