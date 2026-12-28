package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class AuraTest {
    @Test fun entraYSaleDeAPoco() {
        val f = Fade(); f.shown = true; var last = 0f
        repeat(120) { f.step(1 / 60f); assertTrue(f.value - last < 0.05f); last = f.value }
        assertEquals(1f, f.value); f.shown = false; f.step(1 / 60f); assertTrue(f.value > 0.9f); repeat(60) { f.step(1 / 60f) }; assertTrue(f.gone)
    }
    @Test fun laLuzLlegaHastaLaMitad() {
        val g = Glow(120, 260); fun a(x: Int, y: Int) = g.pixels[y * 120 + x] ushr 24
        g.render(1f, 1f, 1f); assertTrue(a(0, 220) > 200 && a(60, 259) > 120); assertTrue((0 until 115).all { y -> (0 until 120).all { a(it, y) == 0 } }); assertTrue(a(60, 140) < 12); assertTrue(a(0, 140) < a(0, 170) && a(0, 170) < a(0, 200))
        g.render(1f, 1f, 0f); assertTrue(g.pixels.all { it ushr 24 == 0 })
    }
    @Test fun losPuntosReaccionanYTitilan() {
        val d = Dots(); assertTrue("${d.x.size}", d.x.size in 800..1500); d.step(1f, 0f, 1f); val quiet = d.v.sum(); val one = d.v.copyOf(); d.step(1f, 1f, 1f); assertTrue(d.v.sum() > quiet * 1.3)
        d.step(1.4f, 0f, 1f); assertFalse(one.contentEquals(d.v)); d.step(1f, 1f, 0f); assertTrue(d.v.all { it == 0f })
    }
}
