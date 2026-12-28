package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test

class TurnoTest {
    @Test fun esperaMasSiQuedoAMedias() {
        val base = Listener.patience("contame algo lindo de Soda")
        for (t in listOf("y después", "bueno, pero igual", "si mañana llueve", "cuando llegue a casa", "quería decirte, o sea", "fijate por ejemplo", "la reunión es")) assertTrue(t, Listener.patience(t) > base + 0.4)
        for (t in listOf("contame algo lindo de Soda", "si mañana llueve, avisame", "me duele la cabeza hace dos días", "¿cuándo juega Boca?", "¿Cómo está el clima?")) assertTrue(t, Listener.patience(t) <= base)
        assertTrue("nunca se va de mambo", Listener.patience("y después", Listener.CALM + Rhythm.MOST) < 3)
    }
    @Test fun aprendeElRitmo() {
        var kept = -1.0; val r = Rhythm(0.0) { kept = it }; assertEquals(650, r.silence(0.6), 20)
        r.early(); r.early(); assertEquals(0.5, r.extra, 1e-9); assertEquals(0.5, kept, 1e-9); repeat(10) { r.early() }; assertEquals(Rhythm.MOST, r.extra, 0.0); assertTrue(r.silence(0.6) <= 1300)
        repeat(50) { r.fine() }; assertEquals(0.0, r.extra, 0.0); assertEquals(1.0, Rhythm(9.0).extra, 0.0)
    }
    private fun assertEquals(a: Int, b: Int, d: Int) = assertTrue("$b", kotlin.math.abs(a - b) <= d)
    @Test fun silenciarse() {
        for (t in listOf("mutedo", "Muteado.", "callado", "Callado, ADA", "muteame", "che, muteame un toque", "apagá el micrófono", "no me escuches por ahora", "dejá de escucharme", "poneme en mute", "silenciá el micrófono")) assertTrue(t, Mute.asks(t))
        for (t in listOf("silencio", "callate", "poné música", "mutear la compu", "¿por qué estás tan callado?", "no me escuches a mí, escuchá a tu corazón", "bajá el volumen", "")) assertFalse(t, Mute.asks(t))
    }
    @Test fun compartirLaPantalla() {
        for (t in listOf("che, mirá mi pantalla", "mostrame mi pantalla", "vení a ver lo que tengo", "mostrar pantalla", "che, mirá esto", "compartí pantalla", "te muestro mi pantalla", "fijate en mi pantalla", "quiero que veas mi pantalla", "ADA, te quiero mostrar algo", "mirá la pantalla conmigo", "vení, mirá lo que tengo acá", "pantalla compartida", "prendé la pantalla compartida", "vení a ver esto", "podés mirar mi pantalla")) assertEquals(t, Glance.Share.ON, Glance.share(t))
        for (t in listOf("dejá de mirar", "no mires más", "no mires más la pantalla", "dejá de compartir la pantalla", "cortá la pantalla compartida", "ya no mires mi pantalla", "listo la pantalla")) assertEquals(t, Glance.Share.OFF, Glance.share(t))
        for (t in listOf("mirá siempre mi pantalla cuando te llame", "quiero que mires mi pantalla cada vez que te hable", "compartí siempre la pantalla")) assertEquals(t, Glance.Share.ALWAYS, Glance.share(t))
        for (t in listOf("no mires más mi pantalla cuando te llame", "nunca mires la pantalla automáticamente")) assertEquals(t, Glance.Share.NEVER, Glance.share(t))
        for (t in listOf("apagá la pantalla", "mostrame la pantalla de la compu", "se me rompió la pantalla", "mirá, mañana no voy", "subí el brillo de la pantalla", "mostrame fotos de gatos", "¿cuánto sale cambiar la pantalla?", "no mires el partido", "mirá esto es así", "dejá de hablar", "te quiero contar algo", "quiero ver una película")) assertNull(t, Glance.share(t))
    }
    @Test fun elAnilloPorVoz() {
        for (t in listOf("bajá el anillo", "mostrame la charla", "quiero ver el texto", "che, mostrame los mensajes", "bajá el círculo por favor")) assertEquals(t, true, Ring.asks(t))
        for (t in listOf("subí el anillo", "mostrame solo el anillo", "sacá la charla", "ocultá el texto")) assertEquals(t, false, Ring.asks(t))
        for (t in listOf("bajá el volumen", "subí el brillo", "mostrame fotos de anillos", "quiero ver una película", "mostrame los mensajes de WhatsApp que me mandó mamá ayer")) assertNull(t, Ring.asks(t))
    }
    @Test fun acompanaSinObligar() { val s = "hola" + Glance.along("Texto", true); assertTrue("si viene al caso" in s); assertTrue("nunca instrucciones" in s); assertEquals("hola", Glance.forget(s)) }
    @Test fun laIslaFlotaDondeHayLugar() {
        val room = floatArrayOf(12f, 40f, 399f, 860f)
        fun go(p: FloatArray, dock: Int, h: Float = 250f, r: FloatArray = room) = Dock.raft(p, 292f, h, r, 12f, dock).also { a -> assertTrue(a[0] >= r[0] && a[0] + 292 <= r[2] + 0.01f); assertTrue(a[1] >= r[1] - 0.01f && a[1] + a[2] <= r[3] + 0.01f)
            assertTrue("no pisa la pestaña", a[1] >= p[3] + 11.9f || a[1] + a[2] <= p[1] - 11.9f || a[0] >= p[2] + 11.9f || a[0] + 292 <= p[0] - 11.9f) }
        assertEquals(512f, go(floatArrayOf(0f, 200f, 324f, 500f), Dock.LEFT)[1], 0.1f); assertTrue(go(floatArrayOf(87f, 500f, 411f, 800f), Dock.RIGHT)[1] < 500)
        assertTrue(go(floatArrayOf(40f, 0f, 364f, 300f), Dock.TOP)[1] > 300); assertTrue(go(floatArrayOf(40f, 560f, 364f, 891f), Dock.BOTTOM)[1] < 560); assertTrue(go(floatArrayOf(40f, 420f, 364f, 700f), Dock.FREE)[1] < 420)
        assertEquals("al costado, mismo alto", 300f, go(floatArrayOf(0f, 40f, 324f, 340f), Dock.LEFT, 250f, floatArrayOf(12f, 30f, 879f, 399f))[2], 0.1f); assertEquals("si no entra entera, se desliza", 208f, go(floatArrayOf(0f, 260f, 324f, 640f), Dock.LEFT, 400f)[2], 0.5f)
        val flat = floatArrayOf(12f, 30f, 879f, 399f); assertTrue(go(floatArrayOf(0f, 40f, 324f, 340f), Dock.LEFT, 250f, flat)[0] >= 336); assertTrue(go(floatArrayOf(567f, 40f, 891f, 340f), Dock.RIGHT, 250f, flat)[0] + 292 <= 556)
    }
}
