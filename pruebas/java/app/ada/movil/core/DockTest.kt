package app.ada.movil.core
import org.junit.Assert.*
import org.junit.Test
class DockTest {
    @Test fun pega() { val n = 40f
        assertEquals(Dock.LEFT, Dock.snap(5f, 300f, 300f, 300f, n)); assertEquals(Dock.RIGHT or Dock.BOTTOM, Dock.snap(300f, 300f, 0f, 10f, n)); assertEquals(Dock.FREE, Dock.snap(90f, 90f, 90f, 90f, n)); assertEquals("de dos enfrentados, el más cerca", Dock.RIGHT, Dock.snap(30f, 90f, 10f, 90f, n))
        assertEquals(Dock.LEFT, Dock.valid(5)); assertEquals(Dock.LEFT, Dock.valid(99)); assertEquals(Dock.LEFT, Dock.valid(-1)); assertEquals(0, Dock.valid(0)); assertEquals(6, Dock.valid(6)) }
    @Test fun luz() { assertEquals(1f to 0f, Dock.light(Dock.LEFT)); assertEquals(0f to 0f, Dock.light(Dock.RIGHT)); assertEquals(1f to 1f, Dock.light(Dock.TOP)); assertEquals(1f to 0f, Dock.light(Dock.BOTTOM)); assertEquals(0f to 1f, Dock.light(Dock.TOP or Dock.RIGHT)); assertEquals(1f to 1f, Dock.light(Dock.TOP or Dock.LEFT)); assertEquals(1f to 0f, Dock.light(Dock.FREE)) }
    @Test fun iman() { fun m(now: Int, l: Float) = Dock.magnet(now, l, 300f, 300f, 300f, 34f, 64f)
        assertEquals(Dock.LEFT, m(0, 30f)); assertEquals(0, m(0, 40f)); assertEquals("ya pegada, aguanta más", Dock.LEFT, m(Dock.LEFT, 60f)); assertEquals(0, m(Dock.LEFT, 70f)) }
    @Test fun gesto() { assertEquals(1, Dock.flick(Dock.LEFT, 60f, 4f, 120, 130f)); assertEquals(-1, Dock.flick(Dock.LEFT, -60f, 4f, 120, 130f)); assertEquals(1, Dock.flick(Dock.RIGHT, -60f, 4f, 120, 130f)); assertEquals(1, Dock.flick(Dock.TOP, 0f, 60f, 120, 130f)); assertEquals(0, Dock.flick(Dock.LEFT, 4f, 60f, 120, 130f)); assertEquals("lento es mover", 0, Dock.flick(Dock.LEFT, 60f, 0f, 500, 130f)); assertEquals("lejos es mover", 0, Dock.flick(Dock.LEFT, 300f, 0f, 120, 130f)); assertEquals(0, Dock.flick(Dock.FREE, 60f, 0f, 120, 130f)) }
    @Test fun colores() {
        fun px(vararg c: Pair<Long, Int>) = c.flatMap { (k, n) -> List(n) { k.toInt() } }.toIntArray()
        assertNull("en blanco y negro no hay", Tint.from(px(0xFF000000 to 300, 0xFFFFFFFF to 200, 0xFF808080 to 76)))
        val t = Tint.from(px(0xFF401008 to 300, 0xFFE2552B to 200, 0xFF1F6FB2 to 76))!!; 
        fun r(c: Int) = c ushr 16 and 255
        fun b(c: Int) = c and 255
        assertTrue("naranja", r(t.main) > b(t.main)); assertTrue("azul", b(t.deep) > r(t.deep)); assertTrue(Tint.contrast(t.main) < 2.3)
        val dark = Tint.from(px(0xFF1A0A3A to 576)); if (dark != null) assertTrue("oscura, se aclara", Tint.contrast(dark.main) < 2.3) }
}
