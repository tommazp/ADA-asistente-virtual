package app.ada.movil.core

import app.ada.movil.core.llm.*
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress

class ChamigoTest {
    private fun p(s: String) = Orders.parse(s)?.let { "${it.to}: ${it.text}" }

    @Test fun encargos() {
        assertEquals("DUET: Agende una cita al oculista el 12 de marzo", p("has que Chamigo agende una cita al oculista el 12 de marzo"))
        assertEquals("DUET: Agende una cita al oculista el doce de marzo.", p("Hacé que cha amigo agende una cita al oculista el doce de marzo."))
        assertEquals("DUET: Pase la reunión al martes", p("Decile a Chamigo que pase la reunión al martes"))
        assertEquals("DUET: Tengo turno mañana", p("Preguntale a Chamigo si tengo turno mañana"))
        assertEquals("DUET: ¿Qué tengo hoy?", p("Chamigo, ¿qué tengo hoy?"))
        assertEquals("DUET: Decime qué tengo hoy en la agenda", p("Chamigo, decime qué tengo hoy en la agenda"))
        assertEquals("CLAUDE: Me explique los agujeros negros", p("Pedile a Claude que me explique los agujeros negros"))
        assertEquals("CODE: Arregle el error del login", p("Decile a Claude Code que arregle el error del login"))
        assertEquals("CODE: Arregle el error", p("De gi a Cloud Code que arregle el error")); assertEquals("CODE: Arregle el error", p("De sí la Cloud Code que arregle el error"))
        assertEquals("CODE: Arreglá el login", p("Claude Code, arreglá el login"))
    }
    @Test fun noSonEncargos() {
        for (s in listOf("Che amigo, cómo andás", "Mi amigo viene mañana", "Claude es mejor que ChatGPT", "¿Qué hora es?", "Contame de Chamigo", "Ayer le dije a Claude Code que arregle eso y anduvo", "Le dije a Chamigo que venga", "No le digas a Claude Code que siga", "Decile a Chamigo", "Que Chamigo lo agende", "Mandale eso a Chamigo", "Decile a Chamigo que haga eso", "La nube está gris", ""))
            assertNull(s, p(s))
    }
    @Test fun siONo() {
        for (s in listOf("Sí", "dale", "Sí, confirmá, dale", "decile que sí")) assertEquals(s, true, Orders.yes(s))
        for (s in listOf("No", "no, cancelalo", "sí, no, pará")) assertEquals(s, false, Orders.yes(s))
        assertNull(Orders.yes("a las cinco")); assertNull(Orders.yes("")); assertNull(Orders.plainYes("sí, pero a las cinco")); assertEquals(true, Orders.plainYes("dale, sí"))
        assertTrue(Orders.isQuestion("¿Confirmo la cita?")); assertFalse(Orders.isQuestion("Listo, quedó agendado."))
    }
    @Test fun despedidas() {
        for (s in listOf("Gracias, bye bye", "Gracias, byeee", "bai bai", "Listo, gracias, baibai", "chau", "Bueno, dale, nos vemos, chau chau", "Gracias ADA, bye", "vai vai", "Muchas gracias, bye bye.", "Listo. gracias. vaei.", "Listo Gracias paí.", "Gracias. by bi, by.", "Gracias by bye.")) assertTrue(s, Wake.isGoodbye(s))
        for (s in listOf("Gracias por avisar", "Decile que bye bye", "¿Qué significa bye?", "Voy a la bahía", "Andá a comprar pan", "Hay", "Va", "Vi", "Gracias a vos")) assertFalse(s, Wake.isGoodbye(s))
        assertEquals("Prendé la linterna", Wake.leaving("Prendé la linterna, gracias, bye bye")); assertNull(Wake.leaving("Prendé la linterna"))
    }
    @Test fun rapidas() {
        for (s in listOf("¿Qué hora es?", "Prendé la linterna", "Subí el volumen", "poné el volumen al cincuenta", "Pausá la música", "Poné un temporizador de diez minutos")) assertTrue(s, Offline.isQuick(s))
        for (s in listOf("¿Qué hora es en Japón?", "Qué tema tan lindo", "Prendé la linterna y abrí Spotify", "Bajá el volumen de la discusión")) assertFalse(s, Offline.isQuick(s))
    }

    private val field = UiItem("Mensaje", editable = true, hint = true, left = 100, top = 2000, right = 800, bottom = 2100)
    @Test fun botonDeEnviar() {
        val plus = UiItem("Agregar", clickable = true, left = 20, top = 2000, right = 90, bottom = 2100); val mic = UiItem("Micrófono", clickable = true, left = 810, top = 2000, right = 900, bottom = 2100)
        assertEquals(3, Screens.send(listOf(field, plus, mic, UiItem("Enviar mensaje", clickable = true, left = 910, top = 2000, right = 1000, bottom = 2100)), field))
        assertEquals(3, Screens.send(listOf(field, plus, mic, UiItem("", "x:id/send_button", clickable = true, left = 910, top = 2000, right = 1000, bottom = 2100)), field))
        assertEquals(3, Screens.send(listOf(field, plus, mic, UiItem("", clickable = true, left = 910, top = 2000, right = 1000, bottom = 2100)), field))
        assertNull("sin botón no toca otra cosa", Screens.send(listOf(field, plus, mic), field))
        assertNull(Screens.input(listOf(field.copy(password = true))))
    }
    @Test fun respuestaDeLaPantalla() {
        val now = listOf(UiItem("Hola de antes"), UiItem("Agendá el oculista"), UiItem("Pensando…"), UiItem("14:11"), UiItem("¿Confirmo la cita del 12 de marzo?"), UiItem("Copiar", clickable = true), field)
        assertEquals(listOf("¿Confirmo la cita del 12 de marzo?"), Screens.fresh(setOf("Hola de antes"), now, "Agendá el oculista")); assertTrue(Screens.busy(now)); assertFalse(Screens.busy(now - now[2]))
        val two = listOf(UiItem("Permitir", clickable = true), UiItem("Rechazar", clickable = true))
        assertEquals(0, Screens.decision(two, true)); assertEquals(1, Screens.decision(two, false)); assertNull(Screens.decision(two.take(1), true)); assertNull("dos de aprobar: no se adivina", Screens.decision(two + two[0], true))
    }
    @Test fun loDelicado() {
        for (s in listOf("Enviar", "Pagar $ 500", "Eliminar chat", "Publicar", "")) assertTrue(s, Screens.risky(UiItem(s, clickable = true)))
        for (s in listOf("Buscar", "Chats", "Ana")) assertFalse(s, Screens.risky(UiItem(s, clickable = true)))
        for ((k, n) in listOf("com.mercadopago.wallet" to "Mercado Pago", "ar.com.x" to "Banco Nación", "com.android.settings" to "Ajustes", "com.x8bit.bitwarden" to "Bitwarden", "app.ada.movil" to "ADA")) assertTrue(n, Screens.closed(k, n))
        for ((k, n) in listOf("com.whatsapp" to "WhatsApp", "com.spotify.music" to "Spotify", "com.anthropic.aibo" to "Duet", "com.google.android.youtube" to "YouTube", "com.google.android.apps.maps" to "Maps")) assertFalse(n, Screens.closed(k, n))
        assertFalse("secreto" in Screens.describe("X", listOf(UiItem("secreto", editable = true, password = true), UiItem("Buscar", clickable = true))))
    }

    @Test fun rutina() {
        val seen = ArrayList<String>(); var code = 200
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { x -> seen += x.requestURI.path + "|" + x.requestHeaders.getFirst("Authorization") + "|" + x.requestHeaders.getFirst("anthropic-version") + "|" + x.requestBody.readBytes().decodeToString()
            val b = "{\"type\":\"routine_fire\",\"claude_code_session_url\":\"https://claude.ai/code/session_1\"}".toByteArray(); x.sendResponseHeaders(code, b.size.toLong()); x.responseBody.use { it.write(b) } }; start() }
        val u = "https://api.anthropic.com/v1/claude_code/routines/trig_abc/fire"; val base = "http://127.0.0.1:${s.address.port}"
        assertEquals("https://claude.ai/code/session_1", Routine.fire(u, "k", "hola", base)); assertEquals("/v1/claude_code/routines/trig_abc/fire|Bearer k|2026-10-21|{\"text\":\"hola\"}", seen[0])
        code = 401; val e = assertThrows(IllegalArgumentException::class.java) { Routine.fire(u, "secreta", "x", base) }; assertFalse("secreta" in e.message!!); assertEquals("no reintenta", 2, seen.size)
        for (bad in listOf("https://otro.com/v1/claude_code/routines/trig_a/fire", "http://api.anthropic.com/v1/claude_code/routines/trig_a/fire", "https://api.anthropic.com.x.com/v1/claude_code/routines/trig_a/fire")) assertFalse(bad, Routine.valid(bad))
        s.stop(0)
    }

    @Test fun laMasRapida() {
        var mem = emptyList<String>(); var now = 0L; val sp = Speed({ mem }, { mem = it }, { now }); val ids = listOf("a", "b", "c", "paga"); val order = { sp.order(ids) { it == "paga" } }
        assertEquals(ids, order()); sp.note("a", 600); assertEquals("rápida: se respeta el orden", ids, order())
        sp.note("a", 5000); assertEquals("b", order()[0]); sp.note("b", 2600); assertEquals("c", order()[0]); sp.note("c", 400); assertEquals(listOf("c", "a", "b", "paga"), order())
        now += 7 * 3_600_000L; assertEquals("después se vuelve a probar la elegida", ids, order())
    }
}
