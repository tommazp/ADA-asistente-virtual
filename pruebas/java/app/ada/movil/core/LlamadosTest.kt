package app.ada.movil.core

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.DataOutputStream
import java.io.File

/** Los llamados: los de fábrica, los enseñados y cuáles no sirven. */
class LlamadosTest {
    @After fun down() { Wake.taught = emptyList() }

    @Test fun masFormasDeLlamarla() {
        for (s in listOf("Qué onda, Ada", "¿Qué onda Ada?", "¿Cómo andás, Ada?", "Che, qué onda, cómo andás, Ada", "Hola Ada", "Buenas tardes, Ada", "Ada, despertate", "Buen día, Ada", "Qué tal Ada", "Ey Ada", "Hola, buenas, ¿cómo estás, Ada?")) assertNotNull(s, Wake.detect(s))
        assertEquals("poné música", Wake.detect("¿Qué onda, Ada? poné música")!!.command); assertEquals("prendé la linterna", Wake.detect("Che qué onda Ada, prendé la linterna")!!.command)
        for (s in listOf("Qué onda Ada", "Che, ¿cómo andás, Ada?", "Qué tal, Ada")) assertTrue(s, Wake.summons(s))
        for (s in listOf("Qué onda con el partido", "Ayer me contaron un cuento largo de Ada", "El hada madrina vino", "¿Cómo andás?", "Mi prima se llama igual que Ada")) assertNull(s, Wake.called(s))
    }
    @Test fun losEnsenados() {
        assertNull(Wake.called("Computadora, atención")); Wake.taught = listOf(listOf("computadora", "atencion"), listOf("ey", "companera", "veni"))
        assertEquals("", Wake.called("¡Computadora! Atención.")!!.command); assertEquals("", Wake.called("Computadoras atención")!!.command); assertTrue(Wake.summons("Ey, compañera, vení"))
        assertEquals("poné música", Wake.called("Ey, compañera, vení, poné música")!!.command)
        for (s in listOf("La computadora anda mal", "Atención", "Computadora atención que se corta la luz", "Ey, vení")) assertNull(s, Wake.called(s))
        assertNull("en la charla no cuenta", Wake.detect("Computadora, atención"))
    }
    @Test fun cualesSirven() {
        for (s in listOf("Qué onda, Ada", "Ada", "Che Ada", "Computadora", "Ey, compañera, vení", "Despertate, vieja")) assertNull(s, Calls.problem(s))
        for (s in listOf("", "Hola", "Chau, Ada", "Callate", "Listo", "Bueno, dale", "Che", "No no", "Esto es una frase demasiado larga para llamar a alguien")) assertNotNull(s, Calls.problem(s))
        assertEquals("Qué onda, ADA", Calls.pretty("¿Qué onda, hada?")); assertTrue(Calls.same("Qué onda, ADA", "que onda hada")); assertFalse(Calls.same("Qué onda, ADA", "computadora atención"))
        assertEquals("lo mal oído no se aprende como texto", listOf(listOf("computadora", "atencion")), Calls.phrases(listOf("Computadora, atención" to "Computadora atención", "Computadora, atención" to "Bueno", "Computadora, atención" to "Mañana vamos al río")))
    }
    private fun sound(hz: Double) = FloatArray(17600) { i -> if (i in 1600..15000) (0.3 * Math.sin(i * hz * (1 + 0.4 * Math.sin(i / 2300.0)) * 6.283 / 16000)).toFloat() else 0f }
    @Test fun seGuardaDeQueLlamadoEs() {
        val f = File.createTempFile("llamados", ".bin"); val p = VoicePrint(); repeat(4) { assertTrue(p.add(sound(200.0 + it), "Qué onda, ADA", "que onda ada")) }; repeat(2) { assertTrue(p.add(sound(700.0 + it), "Compu, vení", "compu veni")) }; p.save(f)
        val q = VoicePrint.load(f); assertEquals(mapOf("Qué onda, ADA" to 4, "Compu, vení" to 2), q.calls); assertEquals(2, q.phrases.size); assertEquals(p.match(sound(202.0))!!.distance, q.match(sound(202.0))!!.distance, 1e-6)
        assertEquals(setOf("Compu, vení"), q.without("Qué onda, ADA").calls.keys); assertFalse(q.differs("Qué onda, ADA", sound(203.0)))
        // Las grabaciones de antes de esta versión siguen sirviendo.
        DataOutputStream(f.outputStream()).use { o -> o.writeInt(2); o.writeInt(3); repeat(3) { val e = VoicePrint.energies(sound(200.0 + it)); o.writeInt(e.size); for (r in e) for (v in r) o.writeFloat(v) } }
        val old = VoicePrint.load(f); assertEquals(mapOf("" to 3), old.calls); assertTrue(old.phrases.isEmpty()); assertTrue(old.match(sound(201.0))!!.distance < VoicePrint.MIN_LIMIT); f.delete()
    }
    @Test fun cuandoVanFotos() {
        val a = "Es un estadio famoso de Buenos Aires, conocido por sus tribunas empinadas."
        assertTrue(Examples.maybe("contame de la Bombonera", a)); assertFalse(Examples.maybe("¿cómo va a estar el clima mañana?", a)); assertFalse(Examples.maybe("contame de la Bombonera", "Sí."))
        assertEquals("estadio La Bombonera", Examples.read("«estadio La Bombonera».")); for (s in listOf(null, "", "NADA", "Nada.", "http://x.com foto", "palabra ".repeat(20))) assertNull(s, Examples.read(s))
    }
}
