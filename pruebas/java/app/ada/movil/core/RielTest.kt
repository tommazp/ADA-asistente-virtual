package app.ada.movil.core
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot
class RielTest {
    private val cam = Rail.Hole(Dock.TOP, 470f, 610f, 90f); private val rail = Rail(20f, 20f, 1060f, 2320f, FloatArray(4) { 90f }, listOf(cam), 24f)
    private fun bar(s: Float, bend: Float = 1f) = FloatArray(98).also { rail.line(it, s, 270f, bend, 540f, 1000f) }.let { a -> List(49) { a[2 * it] to a[2 * it + 1] } }
    @Test fun lados() { assertEquals(Dock.LEFT, rail.dock(rail.near(0f, 1000f))); assertEquals(Dock.RIGHT, rail.dock(rail.near(1080f, 1000f))); assertEquals(Dock.TOP, rail.dock(rail.near(250f, 0f))); assertEquals(Dock.BOTTOM, rail.dock(rail.near(540f, 2400f)))
        assertEquals(Dock.LEFT or Dock.TOP, rail.dock(rail.near(0f, 0f))); assertEquals(Dock.RIGHT or Dock.BOTTOM, rail.dock(rail.near(1080f, 2340f))) }
    @Test fun esquinaEnL() { val p = bar(rail.near(0f, 0f)); val a = p.first(); val z = p.last(); assertEquals("un brazo por el costado", 20f, a.first, 0.5f); assertEquals("y otro por arriba", 20f, z.second, 0.5f); assertTrue(a.second > 100 && z.first > 100) }
    @Test fun camaraEnU() { val s = rail.near(540f, 0f); val p = bar(s); val mid = p[24]; assertEquals(540f, mid.first, 1f); assertEquals("pasa por debajo", 110f, mid.second, 1f)
        assertTrue("sube a los dos lados", p.first().second < 60 && p.last().second < 60); assertTrue("no la toca", p.none { it.first in 472f..608f && it.second < 60 }) }
    /** Nunca salta: cada punto queda pegado al anterior en toda la vuelta, y arrastrarla de a poco la mueve de a poco. */
    @Test fun continuo() { var s = 0f; var last = bar(0f); while (s < rail.length + 20) { val p = bar(s); for (i in 1 until p.size) assertTrue(hypot(p[i].first - p[i - 1].first, p[i].second - p[i - 1].second) < 6.5f); for (i in p.indices) assertTrue("$s", hypot(p[i].first - last[i].first, p[i].second - last[i].second) < 5.1f); assertTrue(p.all { it.first in 19.9f..1060.1f && it.second in 19.9f..2320.1f }); last = p; s += 5 } }
    /** El dedo va derecho por arriba y la barrita rodea la cámara sin saltos; y lo guardado vuelve al mismo lugar. */
    @Test fun rodeoParejo() { var last = rail.near(300f, 5f); for (x in 301..780) { val s = rail.near(x.toFloat(), 5f); assertTrue("$x", s - last in 0f..4f); last = s }; var s = 0f; while (s < rail.length) { assertEquals(0f, rail.way(s, rail.near(rail.flatX(s), rail.flatY(s))), 0.6f); s += 7 } }
    @Test fun suelta() { val p = bar(rail.near(0f, 0f), 0f); assertTrue(p.all { it.second == 1000f }); assertEquals(270f, p.last().first - p.first().first, 1f); val b = bar(rail.near(540f, 2400f), 0.5f); assertTrue("no se da vuelta", hypot(b.last().first - b.first().first, b.last().second - b.first().second) > 200) }
    @Test fun masCorto() { assertEquals(-10f, rail.way(5f, rail.length - 5), 0.1f); assertEquals(10f, rail.way(rail.length - 5, 5f), 0.1f) }
    @Test fun sinLugar() { assertEquals(2320f, Rail(20f, 20f, 1060f, 2320f, FloatArray(4) { 90f }, listOf(Rail.Hole(Dock.TOP, 30f, 90f, 90f)), 24f).let { it.y(it.near(540f, 2400f)) }, 0.1f) }
}
