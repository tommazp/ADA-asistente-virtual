package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class PausesTest {
    private fun tone(ms: Int) = ByteArray(ms * 48) { if (it % 2 == 1) 20 else 0 }
    private fun ms(vararg p: ByteArray, step: Int = 777): Int { val x = Pauses(24000); return p.reduce { a, b -> a + b }.toList().chunked(step).sumOf { x.push(it.toByteArray()).size } / 48 }
    @Test fun lasCortasQuedanIgual() = assertEquals(280, ms(tone(100), ByteArray(80 * 48), tone(100)))
    @Test fun lasLargasSeAchican() {
        val comma = ms(tone(100), ByteArray(200 * 48), tone(100)) - 200; val stop = ms(tone(100), ByteArray(600 * 48), tone(100)) - 200
        assertTrue("$comma $stop", comma in 100..160 && stop in 200..250)
    }
    @Test fun arrancaSinSilencio() = assertTrue(ms(ByteArray(500 * 48), tone(100)) <= 130)
    @Test fun noCortaLaVoz() = assertEquals(1000, ms(tone(1000), step = 1234))
    /** Se pueden pasar grabaciones reales: PCMS=a.pcm,b.pcm */
    @Test fun reales() = System.getenv("PCMS").orEmpty().split(",").filter { it.isNotEmpty() }.forEach { f ->
        val b = java.io.File(f).readBytes(); val x = Pauses(24000); val o = b.toList().chunked(4800).map { x.push(it.toByteArray()) }.reduce { a, c -> a + c }
        java.io.File("$f.out.pcm").writeBytes(o)
    }
}
