package app.ada.movil

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import app.ada.movil.core.*
import app.ada.movil.core.llm.Weather
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Lo que resuelve sola en el teléfono: recordatorios, listas, notas, agenda, clima y modos. */
class Butler(private val app: Context, private val store: Store, private val post: Post, val weather: Weather, private val ask: () -> ((String) -> String?)) {
    private val shelf get() = Shelf.get(app); private val book get() = Book.get(app)
    private fun today() = LocalDate.now().toEpochDay()
    private fun low(s: String) = s.replaceFirstChar { it.lowercase() }
    private fun done(what: String, undo: (() -> Unit)? = null) { shelf.did(what); shelf.undo = undo?.let { what to it } }
    /** Abre una pantalla de la app, si Android la deja. */
    fun show(action: String, id: String = ""): Boolean = (MainActivity.visible || android.provider.Settings.canDrawOverlays(app)) && runCatching { app.startActivity(Intent(app, MainActivity::class.java).setAction(action).putExtra("id", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** Qué decir, o null para que lo conteste la IA. */
    fun answer(a: Ask): String? = when (a) {
        is Ask.Remind -> remind(a.what, a.time ?: When.find(ask()("¿Para cuándo te lo recuerdo?") ?: throw IllegalArgumentException("La persona no contestó, así que no lo anoté."), LocalDateTime.now()))
        is Ask.Routine -> { val h = a.time; val n = a.steps.first().let { if (it.length > 40) it.take(39).trimEnd() + "…" else it }; val p = shelf.change { put(Plan("", n, h.minute, h.days, steps = a.steps)) }; Reminders.schedule(app)
            done("Armé la rutina $n") { shelf.change { removePlan(p.id) } }; "Listo, ${When.said(h, today())}: ${Desk.join(a.steps.map(::low))}. La cambiás en Mi día." }
        is Ask.Jot -> { val n = shelf.change { note(a.text) }; done("Anoté: ${a.text}") { shelf.change { removeNote(n.id) } }; "Anotado." }
        is Ask.Diary -> { val n = shelf.change { note(a.text, "diario") }; done("Escribí en el diario") { shelf.change { removeNote(n.id) } }; "Quedó en tu diario." }
        is Ask.Add -> { val n = shelf.change { add(a.list, a.items) }; val name = shelf.desk.listName(a.list); done("Sumé a $name: ${a.items.joinToString(", ")}") { shelf.change { a.items.forEach { i -> allLists[name]?.firstOrNull { it.text.equals(i.trim(), true) }?.let { drop(name, it.text) } } } }
            if (n == 0) "Eso ya estaba en ${low(name)}." else "Listo, sumé ${Desk.join(a.items.map(::low))} a ${low(name)}." }
        is Ask.ReadList -> shelf.desk.readList(a.list)
        is Ask.Strike -> shelf.change { strike(a.list, a.item) }?.let { t -> done("Taché $t") { shelf.change { strike(null, t, false) } }; "Taché ${low(t)}." }
        is Ask.Parked -> { shelf.change { note(a.where, "auto") }; done("Anoté dónde quedó el auto"); "Me acuerdo. Cuando quieras preguntame dónde estacionaste." }
        Ask.WhereParked -> shelf.desk.allNotes.firstOrNull { it.kind == "auto" }?.let { "Me dijiste: «${it.text}», ${ago(it.at)}." } ?: "No me dijiste dónde lo dejaste. La próxima decime «estacioné en…» y me acuerdo."
        is Ask.Agenda -> day(a.day)
        is Ask.Weather -> if (weather.ready()) weather.said(a.day) else null
        Ask.Morning -> if (LocalTime.now().hour in 5..12) morning() else null
        Ask.History -> shelf.desk.log.filter { LocalDate.ofInstant(java.time.Instant.ofEpochMilli(it.at), java.time.ZoneId.systemDefault()).toEpochDay() == today() }.let { l -> if (l.isEmpty()) "Hoy todavía no hice nada fuera de charlar." else "Hoy hice ${if (l.size == 1) "una cosa" else "${l.size} cosas"}. ${if (l.size > 3) "Lo último: " else ""}${l.takeLast(3).joinToString(". ") { it.what }}." + if (l.size > 3) " El resto está en la pantalla Actividad." else "" }
        Ask.Missed -> missed()
        Ask.Reminders -> { val now = System.currentTimeMillis(); val l = shelf.desk.allPlans.filter { !it.routine }.mapNotNull { p -> p.next(now)?.let { it to p } }.sortedBy { it.first }
            if (l.isEmpty()) "No tenés ningún recordatorio puesto." else "Tenés ${if (l.size == 1) "uno" else "${l.size}"}. " + l.take(2).joinToString(". ") { (_, p) -> "${p.name}, ${low(p.rhythm())}" } + "." + if (l.size > 2) " El resto está en Mi día." else "" }
        Ask.Notes -> shelf.desk.allNotes.filter { it.kind.isEmpty() }.let { l -> if (l.isEmpty()) "No tenés notas. Decime «anotá que…» y la guardo." else "Tenés ${if (l.size == 1) "una" else "${l.size}"}. ${if (l.size > 1) "Las últimas: " else ""}${l.take(2).joinToString(". ") { it.text.trimEnd('.') }}." }
        Ask.Breathe -> if (show(MainActivity.BREATHE)) "Dale, seguí el anillo con la respiración." else "Inhalá por la nariz contando cuatro. Sostené cuatro. Soltá el aire despacio, contando seis. Repetilo cinco veces, tranquilo."
        Ask.Undo -> shelf.undo?.let { (what, f) -> f(); shelf.undo = null; shelf.did("Deshice: $what"); "Listo, lo deshice: ${low(what)}." } ?: "No tengo nada para deshacer."
        Ask.Camera -> if (show("app.ada.movil.CAMARA")) "Sacale una foto y te digo qué veo." else "Abrime, tocá el más y elegí Cámara."
        is Ask.Use -> use(a.mode)
        is Ask.Away -> { book.change { away(a.on) }; done(if (a.on) "Puse en pausa los hábitos" else "Retomé los hábitos") { book.change { away(!a.on) } }; if (a.on) "Dale, los hábitos quedan en pausa y las rachas no se tocan. Avisame cuando quieras retomar." else "Qué bueno. Los hábitos vuelven desde hoy, con las rachas como estaban." }
        is Ask.Run -> shelf.desk.routine(a.name)?.let { p -> AdaService.instance?.routine(p, true); "Dale, arranco con ${low(p.name)}." } ?: "No tengo una rutina que se llame así. La armás en Mi día."
        is Ask.Timer -> book.habits.find(a.name)?.takeIf { it.mins > 0 }?.let { h -> if (show(MainActivity.FOCUS, h.id)) "Dale, ${h.mins} minutos de ${low(h.name)}." else null }
        is Ask.Style -> null
    }

    fun remind(what: String, h: When.Hit?): String {
        if (h == null) return "No te entendí el momento. Decímelo de nuevo con el día y la hora."
        val date = h.at?.toLocalDate()?.toEpochDay() ?: -1; val p = shelf.change { put(Plan("", what, h.minute, h.days, date)) }
        done("Puse un recordatorio: $what") { shelf.change { removePlan(p.id) } }
        return "Listo, te lo recuerdo ${When.said(h, today())}: ${low(what)}." + if (h.guessed) " Si querés otra hora, decime." else ""
    }

    private fun ago(at: Long): String { val m = (System.currentTimeMillis() - at) / 60_000; return if (m < 2) "recién" else if (m < 60) "hace $m minutos" else if (m < 1440) "hace ${if (m < 120) "una hora" else "${m / 60} horas"}" else "hace ${if (m < 2880) "un día" else "${m / 1440} días"}" }

    /** Lo que hay ese día: calendario y recordatorios. null si no tiene de dónde saberlo. */
    fun day(d: Int): String? {
        val l = items(d); val name = if (d == 0) "Hoy" else "Mañana"
        if (l.isEmpty()) return if (Agenda.allowed(app)) "$name no tenés nada agendado." else null
        return "$name tenés ${if (l.size == 1) "una cosa: ${l[0]}" else "${l.size} cosas. ${if (l.size == 2) l.joinToString(" y ") else "Primero ${l[0]} y después ${l[1]}. Las otras son ${Desk.join(l.drop(2).take(4))}"}"}."
    }
    private fun items(d: Int): List<String> { val z = java.time.ZoneId.systemDefault(); val a = LocalDate.now().plusDays(d.toLong()); val from = maxOf(a.atStartOfDay(z).toInstant().toEpochMilli() - 1, System.currentTimeMillis()); val to = a.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
        val plans = shelf.desk.allPlans.filter { !it.routine }.mapNotNull { p -> p.next(from)?.takeIf { it < to }?.let { it to "${low(p.name)} a las ${Agenda.hour(it)}" } }
        return (Agenda.day(app, d).map { (if (it.whole) 0L else it.from) to Agenda.line(it) } + plans).sortedBy { it.first }.map { it.second } }

    /** El resumen de la mañana, corto: lo de hoy, lo que lo necesita, una sola sugerencia y el clima. */
    fun morning(): String = buildList {
        val fresh = post.fresh(); val need = post.tasks().filter { it.status?.needs == true }; val waits = post.tasks().filter { it.status == Aviso.Status.ESPERANDO }; val l = items(0); val left = book.habits.left()
        val sum = fresh.firstOrNull { it.kind == Aviso.Kind.RESUMEN }
        add("Buen día${if (store.name.isBlank()) "" else ", ${store.name}"}. " + if (l.isEmpty()) (if (need.isEmpty()) "Hoy lo tenés tranquilo." else if (need.size == 1) "Una cosa te necesita." else "${Duet.count(need.size).replaceFirstChar { it.uppercase() }} cosas te necesitan.") else if (l.size == 1) "Hoy tenés ${l[0]}." else "Hoy tenés ${Duet.count(l.size)} cosas: primero ${l[0]}, y después ${l[1]}.")
        if (sum != null) add(Duet.spoken(sum)) else if (need.isNotEmpty()) add("Lo primero de Duet es ${low(need[0].title)}: ${low(need[0].text).trimEnd('.')}.")
        if (waits.isNotEmpty()) add("${if (waits.size == 1) "Queda una cosa" else "Quedan ${Duet.count(waits.size)} cosas"} en manos de otros, como ${low(waits[0].title)}.")
        runCatching { if (weather.ready()) weather.said(0) else null }.getOrNull()?.let { add(it) }
        // Una sugerencia sola: de Duet si dejó alguna, y si no, el primer hábito.
        fresh.firstOrNull { it.kind == Aviso.Kind.SUGERENCIA }?.let { add("Te sugiero algo: ${low(Duet.spoken(it))}") } ?: left.firstOrNull()?.let { add("De tus hábitos, podés arrancar por ${low(it.name)}.") }
        post.told(listOfNotNull(sum, fresh.firstOrNull { it.kind == Aviso.Kind.SUGERENCIA }))
    }.joinToString(" ")

    fun use(m: Mode): String {
        val s = app.getSystemService(AudioManager::class.java); val max = s.getStreamMaxVolume(AudioManager.STREAM_MUSIC); val before = store.mode
        if (m == before && m != Mode.NORMAL) return "Ya estás en modo ${m.label.lowercase()}."
        fun set(p: Int) = runCatching { s.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * p / 100f).coerceIn(1, max), 0) }
        if (m.volume >= 0) { if (store.modeVolume < 0) store.modeVolume = 100 * s.getStreamVolume(AudioManager.STREAM_MUSIC) / max; set(m.volume) } else if (store.modeVolume >= 0) { set(store.modeVolume); store.modeVolume = -1 }
        store.mode = m; done("Pasé a modo ${m.label.lowercase()}") { use(before) }; State.update { copy(line = line) }
        return when (m) { Mode.NORMAL -> "Listo, vuelvo a lo normal."; Mode.CAR -> { show(MainActivity.CAR); "Modo auto. Pedime todo hablando y vos mirá el camino." }; Mode.STUDY -> "Modo estudio. Pasame el apunte o decime el tema y te tomo."; Mode.KITCHEN -> "Modo cocina. ¿Qué vamos a hacer?"; Mode.NIGHT -> "Modo noche. Hablo bajito y no te aviso nada en voz alta."; else -> "Modo ${m.label.lowercase()}." }
    }

    private fun missed(): String {
        if (!Notices.enabled(app)) return if (Hands.included(app)) "Para eso tengo que poder leer tus avisos. Se activa en Ajustes, en «Escuchar a Duet»." else "En esta versión no leo los avisos de otras apps."
        if (store.heardApps.isEmpty()) return "Todavía no elegiste de qué apps te cuento los avisos. Está en Ajustes, en «Qué me perdí»."
        val l = Notices.missed(); if (l.isEmpty()) return "No te perdiste nada de las apps que elegiste."
        val by = l.groupBy { it.app }; return "Tenés ${if (l.size == 1) "un aviso" else "${l.size} avisos"}. " + by.entries.take(3).joinToString(" ") { (n, x) -> "De $n: ${x.take(2).joinToString("; ") { "${it.title}, ${it.text.take(120).trimEnd('.')}" }}${if (x.size > 2) " y ${x.size - 2} más" else ""}." }
    }
}
