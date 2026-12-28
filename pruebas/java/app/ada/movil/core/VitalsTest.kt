package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class VitalsTest {
    private val G = 1_073_741_824L
    private fun v(free: Long = 2 * G, low: Boolean = false, disk: Long = 40 * G, deg: Float? = 31f, heat: Int = 0, up: Long = 3_600_000) = Vitals(free, 4 * G, low, disk, 128 * G, 80, false, deg, heat, 300, listOf(0.5f, 1f), up)
    @Test fun que_le_pasa() { assertEquals("Anda bien", v().verdict().first); assertTrue("memoria" in v(free = G / 5).verdict().first); assertTrue("memoria" in v(low = true).verdict().first); assertTrue("espacio" in v(disk = 2 * G).verdict().first)
        assertEquals("Está caliente", v(deg = 45f, low = true).verdict().first); assertEquals("Está caliente", v(heat = 3).verdict().first); assertTrue("9 días" in v(up = 9 * Vitals.DAY).verdict().second); assertTrue("75 %" in v().said()); assertFalse("grados" in v(deg = null).said()) }
    @Test fun numeros() { assertEquals("1,5 GB", Vitals.size(G * 3 / 2)); assertEquals("4 GB", Vitals.size(4 * G)); assertEquals("300 MB", Vitals.size(300L * 1_048_576)); assertEquals("5 min", Vitals.since(300_000)); assertEquals("1 h 20 min", Vitals.since(4_800_000)); assertEquals("1 día", Vitals.since(Vitals.DAY)); assertEquals(320, Vitals.milli(-320)); assertEquals(320, Vitals.milli(320_000)); assertNull(Vitals.milli(Int.MIN_VALUE)) }
    /** Solo toca en la página de la app pedida, y solo acepta el cartel que también deja cancelar. */
    @Test fun botones() { val page = listOf(UiItem("Información de la aplicación"), UiItem("WhatsApp"), UiItem("Desinstalar", clickable = true), UiItem("Forzar detención", clickable = true)); val ask = listOf(UiItem("¿Desea forzar la detención?"), UiItem("Cancelar", clickable = true), UiItem("Aceptar", clickable = true))
        assertEquals(3, Vitals.stop(page, "WhatsApp")); assertEquals(-1, Vitals.stop(page, "Instagram")); assertEquals(-1, Vitals.stop(ask, "WhatsApp")); assertEquals(2, Vitals.sure(ask)); assertEquals(-1, Vitals.sure(page)); assertEquals(-1, Vitals.sure(listOf(UiItem("Aceptar", clickable = true)))) }
}
