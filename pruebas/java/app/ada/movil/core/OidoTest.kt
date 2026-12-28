package app.ada.movil.core

import org.junit.Assert.*
import org.junit.After
import org.junit.Test

/** El test de transcripción, los llamados mal oídos y el pixel art. */
class OidoTest {
    @After fun down() { Wake.taught = emptyList(); Wake.misheard = emptySet() }

    @Test fun cuandoLoPide() {
        for (s in listOf("test_transcript", "test transcript", "Test_transcript.", "ADA, test transcript", "empezá el test de transcripción", "Quiero hacer un test de transcripción", "mejorar las transcripciones", "Quiero mejorar mis transcripciones", "tes trans cript")) assertTrue(s, Ear.asks(s))
        for (s in listOf("", "hacé un test de historia", "transcribime este audio", "qué es una transcripción", "test", "mejorá este texto", "buscá un test de transcripción para el laburo de la facultad en internet")) assertFalse(s, Ear.asks(s))
    }
    @Test fun puntaje() {
        assertEquals(100, Ear.score("Che, ADA, fijate", "che hada fijate")); assertEquals(0, Ear.score("Hola", "")); assertEquals(50, Ear.score("uno dos", "uno tres")); assertEquals(0, Ear.score("uno", "tres cuatro cinco"))
    }
    @Test fun aprende() {
        val f = Ear.fixes("Poneme una canción tranquila en YouTube Music", "Poneme una canción tranquila en yutú miusi"); assertEquals(listOf(Ear.Fix("yutu miusi", "YouTube Music")), f)
        assertEquals("Abrí YouTube Music, dale", Ear.mend("Abrí yutú miusi, dale", f)); assertEquals("nada que ver", Ear.mend("nada que ver", f))
        // Una palabra común no se cambia sola: va con la de al lado.
        val g = Ear.fixes("Recordame mañana a la tarde sacar la basura", "Recordame mañana a la tarde sacar la vaca"); assertEquals(1, g.size); assertTrue(g[0].heard, g[0].heard.contains(' ')); assertEquals("La vaca come pasto", Ear.mend("La vaca come pasto", listOf(Ear.Fix("sacar la vaca", "sacar la basura"))))
        assertTrue("no se parece en nada", Ear.fixes("Bajá el volumen que está muy fuerte", "mañana tengo turno").isEmpty()); assertTrue(Ear.fixes("Hola ADA", "Hola hada").isEmpty())
        assertTrue("lo que quedó es una frase común", Ear.fixes("Che, ADA, fijate cuánto sale el pasaje a Rosario", "Qué arte cuánto sale el pasaje a Rosario").isEmpty())
        assertEquals(Ear.Fix("con mus", "Chascomús"), Ear.own("Chascomús", "con mus")); assertNull(Ear.own("Joaco", "casa")); assertNull(Ear.own("Joaco", "joaco"))
        assertEquals(Ear.Fix("a b", "C d"), Ear.Fix.read(Ear.Fix("a b", "C d").line())); assertNull(Ear.Fix.read("roto"))
        assertEquals(listOf(Ear.Fix("yutu", "YouTube")), Ear.merge(listOf(Ear.Fix("yutu", "otra")), listOf(Ear.Fix("yutu", "YouTube"))))
        for (p in Ear.PHRASES) assertTrue(p, Ear.fixes(p, p).isEmpty())
    }
    @Test fun ritmo() {
        val x = FloatArray(1000) { it.toFloat() }
        assertSame(x, Ear.stretch(x, 1f)); val y = Ear.stretch(x, 1.25f); assertEquals(1250, y.size); assertEquals(500f, y[625], 0.01f); assertTrue(y.last() <= 999f)
        fun t(a: String, b: String, c: String) = Ear.Take("uno dos tres cuatro", listOf(a, b, c))
        assertEquals(1.25f, Ear.best(listOf(t("uno", "uno dos", "uno dos tres"))), 0f); assertEquals(1f, Ear.best(listOf(t("uno dos", "uno dos", "uno dos"))), 0f); assertEquals(1f, Ear.best(emptyList()), 0f)
        assertEquals(100, Ear.percent(listOf(t("uno dos tres cuarto", "", "")), 1f, listOf(Ear.Fix("tres cuarto", "tres cuatro"))))
    }
    @Test fun llamadosMalOidos() {
        val takes = listOf("Qué onda, ADA" to "Qué anata|Que hornada", "Qué onda, ADA" to "Que anata", "Qué onda, ADA" to "bueno dale", "Qué onda, ADA" to "Que onda hada"); val m = Calls.mishearings(takes)
        assertTrue("$m", listOf("que", "anata") in m); assertFalse(listOf("que", "hornada") in m); assertFalse(listOf("bueno", "dale") in m)
        Wake.misheard = m; assertNotNull(Wake.called("Qué anata")); assertNull(Wake.called("Qué hornada")); assertNull(Wake.called("Qué anata más rara"))
        assertEquals(listOf(listOf("que", "onda", "hada")), Calls.phrases(listOf("Qué onda, ADA" to "Que onda hada|Bueno")))
    }
    @Test fun dibujos() {
        val a = Pixel.parse("Cara", "a=#FFD23F, n: negro", ".aaaa.\nanaana\naaaaaa\n.annn."); assertEquals(6, a.w); assertEquals(4, a.h); assertEquals(0, a.cells[0]); assertEquals(0xFFFFD23F.toInt(), a.cells[1]); assertEquals(0xFF000000.toInt(), a.cells[7])
        val b = Art.read(a.json()); assertEquals("Cara", b.name); assertArrayEquals(a.cells, b.cells)
        for ((p, r) in listOf("" to "aaaa\naaaa\naaaa\naaaa", "a=rojo" to "aa", "a=rojo" to "abab\nabab\nabab\nabab", "a=rojo" to "....\n....\n....\n....", "a=rojo" to List(70) { "aaaa" }.joinToString("\n"))) assertThrows("$p $r", IllegalArgumentException::class.java) { Pixel.parse("x", p, r) }
        assertEquals(listOf("lun" to 3.0, "mar" to 5.5), Pixel.data("lun=3, mar=5,5")); assertEquals(listOf("Lunes" to 3.0, "Martes" to 0.0), Pixel.data("Lunes: 3; Martes: 0"))
        val g = Pixel.chart("G", listOf("lun" to 3.0, "mar" to 6.0, "mié" to 0.0), 0xFFFF0000.toInt(), 0xFF00FF00.toInt()); fun high(i: Int) = (0 until g.h - 1).count { y -> g.cells[y * g.w + 1 + i * 5] != 0 }
        assertEquals(0, high(2)); assertEquals(15, high(1)); assertTrue(high(0) in 7..8); assertEquals("mar\n6", g.labels[1])
        assertThrows(IllegalArgumentException::class.java) { Pixel.chart("G", listOf("a" to 1.0), 0, 0) }
        for (r in Pixel.READY) { val x = Pixel.ready(r.id, 20000)!!; assertTrue(r.id, x.frames.all { it.size == x.w * x.h && it.any { c -> c != 0 } }) }; assertNull(Pixel.ready("nada", 0))
        assertEquals("o\n -", Art.ascii("x", "\n   o\n    -   \n\n").text); assertThrows(IllegalArgumentException::class.java) { Art.ascii("x", " \n ") }
        // Luna llena del 13 de enero de 2025 y nueva del 29.
        assertEquals(0.5, Pixel.moon(java.time.LocalDate.of(2025, 1, 13).toEpochDay()), 0.05); assertTrue(Pixel.moon(java.time.LocalDate.of(2025, 1, 29).toEpochDay()).let { it < 0.05 || it > 0.95 })
    }
    @Test fun loDibujadoNoSeLee() {
        val said = ArrayList<String>(); val c = SentenceCutter { said += it }; for (p in listOf("Mirá qué lindo. ``", "`\n /\\_/\\ \n( o.o )\n`", "`` Es un gato.")) c.push(p); c.end()
        val all = said.joinToString(" "); assertTrue(all, "gato" in all && "lindo" in all && "o.o" !in all); assertEquals("Hola chau", SentenceCutter.clean("Hola ```\nx x\n``` chau"))
    }
}
