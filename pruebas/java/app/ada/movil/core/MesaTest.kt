package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MesaTest {
    /** Miércoles 24 de junio de 2026, 10:15. */
    private val now = LocalDateTime.of(2026, 6, 24, 10, 15)
    private fun ask(s: String) = DeskTalk.parse(s, now)
    private fun remind(s: String) = ask(s) as Ask.Remind

    @Test fun recordatoriosDeUnaVez() {
        for ((said, what, at) in listOf(
            Triple("Recordame en 20 minutos sacar la ropa", "Sacar la ropa", now.plusMinutes(20)),
            Triple("Recordame sacar la pizza en veinte minutos", "Sacar la pizza", now.plusMinutes(20)),
            Triple("Che ADA, recordame en media hora llamar a mamá", "Llamar a mamá", now.plusMinutes(30)),
            Triple("Recordame en una hora y media apagar el horno", "Apagar el horno", now.plusMinutes(90)),
            Triple("Recordame mañana a las 9 y media llamar al banco", "Llamar al banco", LocalDateTime.of(2026, 6, 25, 9, 30)),
            Triple("Recordame que mañana a la mañana tengo que ir al médico", "Tengo que ir al médico", LocalDateTime.of(2026, 6, 25, 9, 0)),
            Triple("Recordame pagar la luz el viernes a las 18:30", "Pagar la luz", LocalDateTime.of(2026, 6, 26, 18, 30)),
            Triple("Recordame a las 8 de la noche sacar la basura", "Sacar la basura", LocalDateTime.of(2026, 6, 24, 20, 0)),
            Triple("Recordame a las 8 tomar la pastilla", "Tomar la pastilla", LocalDateTime.of(2026, 6, 24, 20, 0)),
            Triple("Recordame el 15 de marzo el cumple de Juli", "El cumple de Juli", LocalDateTime.of(2027, 3, 15, 9, 0)),
            Triple("Haceme acordar pasado mañana a la tarde de comprar pan", "Comprar pan", LocalDateTime.of(2026, 6, 26, 17, 0)),
            Triple("Recordame el miércoles ir a yoga", "Ir a yoga", LocalDateTime.of(2026, 7, 1, 9, 0)))) {
            val r = remind(said); assertEquals(said, what, r.what); assertEquals(said, at, r.time!!.at) }
        assertNull(remind("Recordame comprar leche").time)
    }
    @Test fun recordatoriosRepetidos() {
        val a = remind("Recordame todos los días a las 8 de la mañana tomar la pastilla"); assertEquals(Habit.ALL, a.time!!.days); assertEquals(480, a.time!!.minute); assertEquals("Tomar la pastilla", a.what)
        val b = remind("Todos los días a las 8 de la noche recordame regar"); assertEquals(1200, b.time!!.minute); assertEquals("Regar", b.what)
        assertEquals(setOf(1, 3), remind("Recordame los lunes y miércoles a las 19 el gimnasio").time!!.days)
        assertEquals((1..5).toSet(), remind("Recordame de lunes a viernes a las 7 y cuarto salir").time!!.days)
        assertEquals("de lunes a viernes a las 7:15", When.said(remind("Recordame de lunes a viernes a las 7 y cuarto salir").time!!, now.toLocalDate().toEpochDay()))
    }
    @Test fun loQueNoEsUnRecordatorio() {
        for (s in listOf("¿Te acordás de lo que hablamos ayer?", "Recordame cómo se hace el bizcochuelo", "Avisame si llueve", "Recordame", "Contame algo de los lunes")) assertFalse(s, ask(s) is Ask.Remind)
    }
    @Test fun listasNotasYDemas() {
        (ask("Agregá leche, pan y huevos a la lista de compras") as Ask.Add).let { assertEquals("compras", it.list); assertEquals(listOf("leche", "pan", "huevos"), it.items) }
        (ask("Sumame café a la lista") as Ask.Add).let { assertEquals("Compras", it.list) }
        (ask("Tachá leche de la lista de compras") as Ask.Strike).let { assertEquals("leche", it.item); assertEquals("compras", it.list) }
        (ask("Ya compré pan") as Ask.Strike).let { assertEquals("pan", it.item); assertNull(it.list) }
        (ask("¿Qué hay en la lista de compras?") as Ask.ReadList).let { assertEquals("compras", it.list) }
        assertEquals("El código del portón es 4512", (ask("Anotá que el código del portón es 4512") as Ask.Jot).text)
        assertNull(ask("Anotá eso"))
        assertEquals("Estacioné en la calle Belgrano al 300", (ask("Estacioné en la calle Belgrano al 300") as Ask.Parked).where)
        assertTrue(ask("¿Dónde estacioné?") is Ask.WhereParked); assertTrue(ask("Buen día") is Ask.Morning); assertTrue(ask("¿Qué me perdí?") is Ask.Missed); assertTrue(ask("¿Qué hiciste hoy?") is Ask.History)
        assertEquals(1, (ask("¿Qué tengo mañana?") as Ask.Agenda).day); assertEquals(0, (ask("¿Qué tengo hoy?") as Ask.Agenda).day)
        assertEquals(Mode.CAR, (ask("Poné el modo auto") as Ask.Use).mode); assertEquals(Mode.NORMAL, (ask("Modo normal") as Ask.Use).mode); assertNull(ask("Modo avión"))
        assertEquals(Ask.How.SLOWER, (ask("Repetí más despacio") as Ask.Style).how); assertEquals(Ask.How.SHORTER, (ask("Resumilo") as Ask.Style).how); assertEquals(Ask.How.WRITTEN, (ask("Mandámelo escrito") as Ask.Style).how)
        assertTrue((ask("Estoy de vacaciones") as Ask.Away).on); assertFalse((ask("Volví de vacaciones") as Ask.Away).on)
        assertEquals("mañana tranquila", (ask("Hacé la rutina de mañana tranquila") as Ask.Run).name)
        for (s in listOf("Hola", "¿Qué tiempo hace en Tokio?", "Buen día, ¿me contás un chiste?", "Sacá una conclusión de eso", "¿Cómo se pone el modo oscuro?")) assertNull(s, ask(s))
    }
    @Test fun planesQueSuenan() {
        val z = ZoneId.of("America/Argentina/Buenos_Aires"); fun ms(t: LocalDateTime) = t.atZone(z).toInstant().toEpochMilli()
        val daily = Plan("a", "Pastilla", 480, Habit.ALL); assertEquals(ms(LocalDateTime.of(2026, 6, 25, 8, 0)), daily.next(ms(now), z))
        assertEquals(ms(now.plusMinutes(10)), daily.copy(later = ms(now.plusMinutes(10))).next(ms(now), z)); assertNull(daily.copy(on = false).next(ms(now), z))
        assertNull(Plan("b", "Rutina", -1, steps = listOf("x")).next(ms(now), z))
        val here = ZoneId.systemDefault(); fun m(t: LocalDateTime) = t.atZone(here).toInstant().toEpochMilli()
        val d = Desk(); d.put(Plan("", "Una vez", 620, date = now.toLocalDate().toEpochDay())); d.put(Plan("", "Siempre", 620, Habit.ALL)); d.put(Plan("", "Rutina", 620, Habit.ALL, steps = listOf("el clima")))
        assertEquals(m(now.withMinute(20)), d.next(m(now)))
        assertEquals(3, d.due(m(now), m(now.plusMinutes(6))).size); assertEquals(listOf("Siempre", "Rutina"), d.allPlans.map { it.name }); assertEquals(0, d.due(m(now.plusMinutes(6)), m(now.plusMinutes(9))).size)
    }
    @Test fun listasYGuardado() {
        val d = Desk(); assertEquals(3, d.add("compras", listOf("leche", "pan", "Leche", "yerba"))); assertEquals("Leche", d.strike(null, "la leche")); assertEquals("En compras quedan pan y yerba.", d.readList("compra"))
        assertEquals(1, d.add("Compras", listOf("leche"))); assertNull(d.strike("Compras", "arroz")); d.note("El portón es 4512"); d.note("En Belgrano", "auto"); d.note("En Mitre", "auto")
        d.put(Goal("", "Rendir el final", listOf(Item("Leer", true), Item("Practicar")), 20_600)); val b = d.draft("Hola", "x"); d.edit(b.id, "Chau"); d.did("Prendí la linterna"); d.put(Plan("", "Regar", 600, setOf(1)))
        val c = Desk(d.json()); assertEquals(d.json(), c.json()); assertEquals("Chau", c.allDrafts[0].text); assertEquals(1, c.allNotes.count { it.kind == "auto" }); assertEquals(1, c.findNotes("porton").size); assertTrue(c.brief(0).let { "Rendir el final, 1 de 2 pasos. Sigue: Practicar" in it && "Lista Compras: 3" in it })
    }

    // ---- Hábitos: pausas, dejar algo, notas y cruces ----

    @Test fun vacacionesNoTocanLaRacha() {
        var day = LocalDate.of(2026, 6, 1).toEpochDay(); val h = Habits { day }; h.put(Habit("a", "Leer", born = day)); repeat(5) { h.check("a", day); day++ }
        h.away(true); assertTrue(h.away); assertTrue(h.due().isEmpty()); day += 10; h.away(false); assertFalse(h.away); assertEquals(5, h.stats(h.get("a")!!).streak); h.check("a", day); assertEquals(6, h.stats(h.get("a")!!).streak); assertEquals(100, h.stats(h.get("a")!!).progress)
        assertTrue(Habits(h.json()) { day }.off(day - 3))
    }
    @Test fun dejarAlgoCuentaSolo() {
        var day = 20_000L; val h = Habits { day }; h.put(Habit("a", "Sin fumar", born = day, quit = true)); day += 9; val x = h.get("a")!!; assertTrue(h.done(x)); assertEquals(10, h.stats(x).streak); assertEquals(10, h.stats(x).total); assertTrue(h.left().isEmpty())
        h.undo("a"); assertFalse(h.done(x)); h.check("a"); assertTrue(h.done(x)); h.undo("a", day - 2); assertEquals(9, h.stats(x).total); assertEquals(9, Habits(h.json()) { day }.run { stats(get("a")!!).total })
    }
    @Test fun cruceConElAnimoSoloConDatos() {
        var day = 20_000L; val h = Habits { day }; h.put(Habit("a", "Caminar", born = day)); repeat(6) { h.check("a", day); h.feel(5, day = day); day++; h.feel(2, day = day); day++ }; day--; assertNull(h.insight())
        day++; repeat(2) { h.check("a", day); h.feel(5, day = day); day++; h.feel(2, day = day); day++ }; day--; assertTrue(h.insight()!!.let { "caminar" in it && "mejor" in it })
        h.word("a", day, "Me ayudó salir temprano"); assertEquals("Me ayudó salir temprano", Habits(h.json()) { day }.word("a", day)); assertEquals(8, h.month(LocalDate.ofEpochDay(20_000L)).first().second)
    }

    // ---- Duet ----

    private fun aviso(id: String, vararg f: Pair<String, Any?>) = Aviso.of(JSONObject(mapOf("id" to id, "titulo" to "Viaje", "texto" to "Falta el hotel.", *f)))!!
    @Test fun avisoTolerante() {
        val a = Aviso.of(JSONObject("""{"id":"1","texto":"Hola"}"""))!!; assertEquals("Hola", a.title); assertEquals(Aviso.Kind.PENDIENTE, a.kind); assertNull(a.status); assertTrue(a.alive(0)); assertFalse(a.told)
        assertNull(Aviso.of(JSONObject("""{"id":"1","titulo":null,"texto":null}"""))); assertEquals(1, Aviso.list(JSONArray("""[{"id":"1","titulo":"a"},{},"x"]""")).size)
        val b = aviso("2", "tipo" to "tarea", "estado" to "listo_responder", "opciones" to JSONArray(listOf("Sí", "No", "Después", "Otra")), "prioridad" to 9, "vence" to "2026-06-24T10:00:00+00:00", "pasos" to JSONArray("""[{"texto":"Buscar","estado":"hecho"},{"texto":"Elegir","estado":"en_curso"},{"texto":"Pagar"}]"""), "actualizado" to "2026-06-23T10:00:00.123456+00:00")
        assertEquals("Necesita tu respuesta", b.status!!.label); assertEquals(3, b.options.size); assertEquals(2, b.priority); assertEquals(listOf(2, 1, 0), b.steps.map { it.state }); assertFalse(b.alive(Long.MAX_VALUE)); assertEquals(b.copy(at = 0), Aviso.of(b.json())!!.copy(at = 0))
    }
    @Test fun ordenVencidosYRepetidos() {
        val l = listOf(aviso("1", "clave" to "a", "prioridad" to 0, "creado" to "2026-06-01T10:00:00Z"), aviso("2", "clave" to "b", "prioridad" to 2, "creado" to "2026-06-02T10:00:00Z"), aviso("3", "clave" to "c", "vence" to "2026-06-01T10:00:00Z"), aviso("4", "clave" to "a", "prioridad" to 1, "creado" to "2026-06-03T10:00:00Z"), aviso("5", "clave" to "d", "anunciado" to "2026-06-01T10:00:00Z"), aviso("6", "clave" to "e", "tipo" to "tarea", "estado" to "trabajando"))
        val now = 1_782_300_000_000L; assertEquals(listOf("2", "4"), Duet.news(l, now).map { it.id }); assertEquals(listOf("6"), Duet.tasks(l, now).map { it.id })
    }
    @Test fun loQueDice() {
        val a = aviso("1", "texto" to "Encontré tres hoteles, mirá https://x.com/abc. El teléfono es 11 4567 8901", "opciones" to JSONArray(listOf("El primero", "El segundo")))
        assertEquals("Encontré tres hoteles, mirá un enlace que te dejé escrito. El teléfono es un número que te dejé escrito. ¿El primero o el segundo?", Duet.spoken(a))
        assertTrue(Duet.tell(listOf(a, a, a)).let { "tres cosas" in it && "la otra" in it }); assertEquals("El segundo", Duet.option("la segunda", a)); assertEquals("El primero", Duet.option("El primero, dale", a)); assertNull(Duet.option("no sé", a))
        assertTrue(Duet.asksNews("¿Qué hay de Duet?")); assertTrue(Duet.asksNews("¿Hay algo nuevo de Duet?")); assertFalse(Duet.asksNews("Decile a Duet que hola")); assertTrue(Duet.asksTasks("¿Qué tareas tengo?")); assertTrue(Duet.asksTasks("¿Qué tengo pendiente?"))
        assertEquals("1", Duet.about("¿Cómo va lo del viaje?", listOf(a))!!.id); assertNull(Duet.about("¿Cómo va el partido?", listOf(a)))
    }
    @Test fun soloUnSiManda() {
        for (s in listOf("Sí", "Dale", "sí, mandalo", "Ok", "Perfecto")) assertEquals(s, Confirm.Said.YES, Confirm.hear(s))
        for (s in listOf("No", "Mejor no", "Cancelá", "No, gracias", "Dejalo")) assertEquals(s, Confirm.Said.NO, Confirm.hear(s))
        for (s in listOf("Si querés cambiá el final", "Sí, pero que diga el martes", "Agregale que es urgente", "Mejor decile que voy el jueves", "No, poné que son tres")) assertEquals(s, Confirm.Said.CHANGE, Confirm.hear(s))
        for (s in listOf("", "eh", "la tele")) assertEquals(s, Confirm.Said.UNCLEAR, Confirm.hear(s))
    }
}
