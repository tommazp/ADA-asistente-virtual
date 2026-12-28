package app.ada.movil.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Lo que se sabe del momento para saludar. Lo que falta queda vacío y no se nombra. */
class Moment(val now: LocalDateTime, val left: List<String> = emptyList(), val done: Int = 0, val streak: Pair<String, Int>? = null, /** Qué y a qué hora. */ val next: Pair<String, String>? = null, val tomorrow: String = "",
    /** Título y hace cuántos días, de la más nueva a la más vieja. */ val chats: List<Pair<String, Int>> = emptyList(), val memories: List<String> = emptyList(), /** Días sin aparecer. */ val away: Int = 0, val degrees: Int? = null, val rain: Boolean = false, val mood: Int = 0, val vacation: Boolean = false)

/** La frase de abajo del saludo: cambia sola, y tiene en cuenta el día, la hora y lo que venía pasando. */
object Hellos {
    private val MONTHS = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val DATE = Regex("\\b(\\d{1,2})(?:º|ro)? de (enero|febrero|marzo|abril|mayo|junio|julio|agosto|sep?tiembre|octubre|noviembre|diciembre)\\b", RegexOption.IGNORE_CASE)
    private val MINE = Regex("\\b(mi cumple(años)?|cumplo( años)?|cumple( años)? el|nac[ií]|su cumple(años)?|(el )?cumple(años)? (es|del usuario))\\b", RegexOption.IGNORE_CASE)
    private val OTHER = Regex("\\b(?i:cumple(?:años)? de(l| mi| la| el)?) ?([\\p{L}]+(?: [A-ZÁÉÍÓÚÑ][\\p{L}]+)?)")

    val ALWAYS = listOf("¿En qué te puedo ayudar?", "¿Qué querés hacer?", "¿Qué hacemos hoy?", "¿Por dónde arrancamos?", "¿Qué tenés en mente?", "¿Qué se te ocurre?", "Contame, ¿qué necesitás?", "¿Qué andás tramando?", "¿Una duda, una idea o un chisme?", "Soy toda oídos.", "¿Qué resolvemos primero?",
        "Tirame lo que sea, a ver qué sale.", "¿Qué te sacás de encima hoy?", "¿Charlamos un rato?", "¿Qué querés saber?", "¿Aprendemos algo nuevo?", "Preguntame algo raro.", "¿Qué te está dando vueltas en la cabeza?", "¿Lo pensamos juntos?", "Vos poné la idea, yo pongo las ganas.", "¿Qué te gustaría tener listo para hoy?",
        "Dale, sorprendeme.", "¿Alguna pregunta de esas que no le hacés a nadie?", "¿Qué hay para hacer?", "¿Te doy una mano con algo?", "¿En qué andás?", "¿Qué me contás?", "Acá estoy. ¿Qué precisás?", "¿Planeamos algo?", "¿Qué parte de tu día te hago más fácil?", "Empezá por donde quieras.", "¿Qué te da curiosidad hoy?",
        "Decime una palabra y vemos a dónde llegamos.", "¿Resolvemos eso que venís pateando?", "¿Qué idea merece cinco minutos?", "Una cosa a la vez. ¿Cuál va primero?", "¿Buscamos, escribimos o inventamos?", "Hoy me levanté con ganas de ayudar. Como siempre.", "¿Qué te gustaría entender mejor?", "¿Te ordeno las ideas?", "¿Jugamos a las preguntas?", "¿Qué cosa chiquita te alegraría el día?",
        "No hay pregunta tonta. Probame.", "¿Qué sería un buen día para vos?", "Tengo tiempo. Contame bien.", "¿Seguimos cambiando el mundo o arrancamos con algo más fácil?", "¿Qué hay de nuevo?", "Si no sabés por dónde empezar, empezamos por ahí.")
    private val EARLY = listOf("¿Ya arriba? Dale, que rinde.", "Madrugaste. ¿Qué hacemos con esa ventaja?", "Primero un mate, después el mundo.", "¿Cómo querés que sea hoy?", "El día está sin estrenar. ¿Qué hacemos?")
    private val MORNING = listOf("¿Qué tenemos para hoy?", "¿Ya desayunaste?", "¿Qué es lo más importante de hoy?", "¿Mate o café? ¿Y después?", "¿Te cuento cómo viene la jornada?", "Arranquemos por lo que más pesa y listo.")
    private val NOON = listOf("¿Qué se come hoy?", "¿Te tiro una idea para el almuerzo?", "Mitad del día. ¿Cómo venís?", "Pausa, comida y seguimos. ¿Te parece?")
    private val AFTERNOON = listOf("¿Qué falta para cerrar el día?", "¿Cómo viene la tarde?", "Hora de la merienda, o casi. ¿Qué necesitás?", "¿Le damos el último empujón al día?", "¿Unos mates y resolvemos eso?")
    private val EVENING = listOf("¿Cómo te fue hoy?", "¿Qué cenamos?", "¿Cerramos el día con algo lindo?", "¿Te recomiendo algo para ver?", "Contame lo mejor de hoy.", "¿Dejamos listo lo de mañana?")
    private val LATE = listOf("¿No podés dormir?", "A esta hora salen las mejores ideas. O las peores.", "Hablemos bajito, que es tarde.", "¿Qué te tiene despierto el cerebro?", "Una más y a dormir, ¿dale?", "La noche es larga. ¿Qué hacemos?")
    private val DAYS = mapOf(DayOfWeek.MONDAY to listOf("Lunes. Vamos de a poco.", "Arranca la semana. ¿Qué va primero?", "Los lunes también se puede. ¿Qué hacemos?"), DayOfWeek.TUESDAY to listOf("Martes: ya pasó lo peor.", "Es martes. ¿Qué dejamos resuelto?"), DayOfWeek.WEDNESDAY to listOf("Mitad de semana. ¿Cómo venís?", "Miércoles, ombligo de la semana. ¿Qué falta?"),
        DayOfWeek.THURSDAY to listOf("Jueves: casi viernes. ¿Qué cerramos?", "Es jueves. ¿Ya hay planes para el finde?"), DayOfWeek.FRIDAY to listOf("¡Es viernes! ¿Qué sale hoy?", "Viernes. ¿Terminamos eso y a otra cosa?", "¿Armamos un plan para esta noche?"), DayOfWeek.SATURDAY to listOf("Sábado. ¿Plan o sillón?", "Es sábado, hoy mandás vos.", "¿Salimos, cocinamos o no hacemos nada?"), DayOfWeek.SUNDAY to listOf("Domingo. ¿Descansamos o adelantamos algo?", "¿Asado, pastas o siesta?", "Domingo tranqui. ¿Miramos cómo viene la semana?"))

    /** El saludo grande. Con «%» va el nombre. */
    private val HI = listOf("Hola", "¡Buenas!", "¿Todo bien?", "¡Qué bueno verte!", "Acá estoy", "¿Qué tal?", "¿Cómo va?", "¡Volviste!", "Te escucho", "¿Arrancamos?", "Dale, contame", "¿Qué hay de nuevo?", "Justo pensaba en vos", "¿En qué andamos?")
    private val HI_YOU = listOf("Hola, %", "¡Buenas, %!", "¿Todo bien, %?", "¿Cómo va, %?", "¡%, volviste!", "Qué bueno verte, %", "¿Qué tal, %?", "¿Qué contás, %?", "Acá estoy, %", "A tus órdenes, %")
    private fun part(h: Int) = when (h) { in 5..12 -> listOf("Buen día", "¡Buen día!", "¿Cómo amaneciste?") to listOf("Buen día, %", "¡Arriba, %!"); in 13..19 -> listOf("Buenas tardes", "¿Cómo va la tarde?", "Linda tarde") to listOf("Buenas tardes, %"); in 20..23 -> listOf("Buenas noches", "¿Cómo estuvo el día?", "Linda noche") to listOf("Buenas noches, %"); else -> listOf("Trasnochando, ¿eh?", "Hola, noche") to listOf("¿Sin sueño, %?") }
    /** Un saludo distinto cada vez: a veces con el nombre y a veces no, y ninguno de [seen]. */
    fun title(h: Int, name: String, seen: List<String> = emptyList(), dice: Random = Random): String { val (plain, you) = part(h); val called = name.isNotBlank() && dice.nextInt(100) < 45
        fun bag(own: List<String>, all: List<String>) = (own + own + all).filter { it !in seen }
        val l = (if (called) bag(you, HI_YOU) else bag(plain, HI)).ifEmpty { bag(plain, HI) }.ifEmpty { HI }; return l.random(dice) }

    /** Pascua, por la cuenta de siempre: de ahí salen el carnaval y el Viernes Santo. */
    fun easter(y: Int): LocalDate { val a = y % 19; val b = y / 100; val c = y % 100; val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30; val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7; val m = (a + 11 * h + 22 * l) / 451; val n = h + l - 7 * m + 114; return LocalDate.of(y, n / 31, n % 31 + 1) }
    private fun sunday(d: LocalDate, month: Int, nth: Int) = d.monthValue == month && d.dayOfWeek == DayOfWeek.SUNDAY && (d.dayOfMonth - 1) / 7 + 1 == nth

    /** Lo que tiene de especial el día, acá en Argentina. */
    fun special(d: LocalDate): List<String> { val e = ChronoUnit.DAYS.between(easter(d.year), d).toInt(); val xmas = 25 - d.dayOfMonth
        return when {
            d.monthValue == 12 && d.dayOfMonth == 24 -> listOf("Es Nochebuena. ¿Falta algo para la mesa?", "¿Ya están los regalos? Todavía hay tiempo.", "Nochebuena. ¿Escribimos un lindo mensaje para alguien?")
            d.monthValue == 12 && d.dayOfMonth == 25 -> listOf("¡Feliz Navidad!", "Feliz Navidad. ¿Quedó vitel toné?", "Navidad. Hoy el plan es no tener plan.")
            d.monthValue == 12 && d.dayOfMonth == 31 -> listOf("Último día del año. ¿Qué te llevás de este?", "¿Qué le pedís al que viene?", "¿Repasamos lo bueno de ${d.year}?")
            d.monthValue == 12 && d.dayOfMonth in 26..30 -> { val n = 31 - d.dayOfMonth; listOf("Quedan $n días de ${d.year}. ¿Qué te falta hacer?".replace("Quedan 1 días", "Queda 1 día"), "Entre fiestas el tiempo es raro. ¿Qué hacemos?", "¿Pensamos algo para arrancar ${d.year + 1}?", "¿Todavía hay sobras? Te tiro una receta.", "¿Qué fue lo mejor de tu año?") }
            d.monthValue == 12 && d.dayOfMonth == 8 -> listOf("Día de armar el arbolito. ¿Ya está?")
            d.monthValue == 12 && d.dayOfMonth in 10..23 -> listOf(if (xmas == 1) "Mañana es Navidad." else "Faltan $xmas días para Navidad. ¿Pensamos los regalos?", "¿Armamos el menú de las fiestas?")
            d.monthValue == 1 && d.dayOfMonth == 1 -> listOf("¡Feliz ${d.year}! ¿Qué hacemos con este año?", "Año nuevo, página en blanco.", "Primer día del año. ¿Un deseo o una meta?")
            d.monthValue == 1 && d.dayOfMonth in 2..5 -> listOf("Recién empieza ${d.year}. ¿Qué te gustaría probar?", "¿Elegimos un hábito chiquito para este año?")
            d.monthValue == 1 && d.dayOfMonth == 6 -> listOf("Llegaron los Reyes. ¿Dejaste los zapatos?")
            d.monthValue == 2 && d.dayOfMonth == 14 -> listOf("Es San Valentín. ¿Escribimos algo lindo para alguien?")
            e == -48 || e == -47 -> listOf("¡Es carnaval! ¿Hay corso o hay siesta?")
            e == -2 -> listOf("Viernes Santo. ¿Buscamos una receta de empanadas de vigilia?")
            e == 0 -> listOf("¡Felices Pascuas! ¿Cuántos huevos van?")
            d.monthValue == 3 && d.dayOfMonth == 8 -> listOf("Hoy es el Día de la Mujer.")
            d.monthValue == 3 && d.dayOfMonth == 24 -> listOf("Hoy es el Día de la Memoria.")
            d.monthValue == 4 && d.dayOfMonth == 2 -> listOf("Hoy es el Día del Veterano y de los Caídos en Malvinas.")
            d.monthValue == 5 && d.dayOfMonth == 1 -> listOf("Feliz día del trabajador. Hoy trabajo yo.")
            d.monthValue == 5 && d.dayOfMonth == 25 -> listOf("25 de Mayo. ¿Sale un locro?", "Día patrio. ¿Pastelitos de membrillo o de batata?")
            d.monthValue == 6 && d.dayOfMonth == 20 -> listOf("Hoy es el Día de la Bandera.")
            d.monthValue == 7 && d.dayOfMonth == 9 -> listOf("9 de Julio. ¿Empanadas o locro?")
            d.monthValue == 7 && d.dayOfMonth == 20 -> listOf("¡Feliz día del amigo! ¿A quién le escribimos?", "Día del amigo. Me anoto en la lista.")
            d.monthValue == 9 && d.dayOfMonth == 11 -> listOf("Hoy es el Día del Maestro. ¿A quién le darías las gracias?")
            d.monthValue == 9 && d.dayOfMonth == 21 -> listOf("¡Llegó la primavera! ¿Picnic?", "Día de la primavera y del estudiante. Hoy se festeja.")
            d.monthValue == 10 && d.dayOfMonth == 31 -> listOf("Es Halloween. ¿Te cuento algo de miedo?")
            sunday(d, 6, 3) -> listOf("Hoy es el Día del Padre.")
            sunday(d, 8, 3) -> listOf("Hoy es el Día de la Niñez. ¿A qué jugabas vos?")
            sunday(d, 10, 3) -> listOf("Hoy es el Día de la Madre.")
            d.dayOfWeek == DayOfWeek.FRIDAY && d.dayOfMonth == 13 -> listOf("Viernes 13. Yo no toco nada raro.")
            else -> emptyList() } }

    /** De lo que contó la persona, lo que cae justo hoy. */
    fun dates(memories: List<String>, d: LocalDate): List<String> = memories.filter { m -> DATE.find(m)?.let { it.groupValues[1].toInt() == d.dayOfMonth && MONTHS.indexOf(it.groupValues[2].lowercase().replace("setiembre", "septiembre")) == d.monthValue - 1 } == true }.flatMap { m ->
        val o = OTHER.find(m)?.value?.replaceFirst(Regex("^cumple(años)?", RegexOption.IGNORE_CASE), "")?.trim()
        if (o != null && !o.equals("del usuario", true)) listOf("Hoy es el cumple $o. ¿Le mandamos un saludo?") else if (MINE.containsMatchIn(m)) listOf("¡Feliz cumple! Hoy se hace lo que vos digas.", "¡Hoy es tu día! ¿Cómo lo festejamos?", "Una vuelta más al sol. ¡Felicidades!") else if (m.length <= 90) listOf("De hoy me habías contado esto: «${m.trim().trimEnd('.')}».") else emptyList() }

    private fun ago(n: Int) = when { n == 1 -> "Ayer"; n < 7 -> "Hace $n días"; n < 14 -> "Hace una semana"; n < 28 -> "Hace unas semanas"; n < 45 -> "Hace un mes"; else -> "Hace un tiempo" }

    fun situation(m: Moment): List<String> { val l = ArrayList<String>(); val h = m.now.hour
        if (m.away >= 3) l += listOf("¡Tanto tiempo! ¿Cómo andás?", "${m.away} días sin verte. ¿Qué me perdí?")
        m.next?.let { (t, at) -> l += "Hoy tenés «$t» a ${if (at.startsWith("1:") || at.startsWith("13:")) "la" else "las"} $at. ¿Preparamos algo?" }
        if (h >= 18 && m.tomorrow.isNotEmpty()) l += "Mañana tenés «${m.tomorrow}». ¿Lo dejamos listo?"
        if (!m.vacation) { if (m.left.size == 1) l += if (m.done > 0) "Te falta solo «${m.left[0]}» para cerrar el día." else "Hoy te espera «${m.left[0]}»." else if (m.left.size > 1 && h >= 12) l += listOf("Te quedan ${m.left.size} hábitos. ¿Arrancamos por el más fácil?", "¿Y si hacés «${m.left[0]}» ahora y te lo sacás?")
            if (m.left.isEmpty() && m.done > 0) l += listOf("Hiciste todos tus hábitos. Crack.", "Todo marcado por hoy. ¿Y ahora qué?") }
        m.streak?.let { (t, n) -> if (n >= 3) l += "Venís con $n días seguidos de «$t». No aflojes." }
        if (m.mood in 1..2) l += listOf("¿Cómo estás ahora? Te escucho.", "Hoy venía cuesta arriba. ¿Hablamos?") else if (m.mood == 5) l += "Te veo de buen humor. ¿Qué hacemos con eso?"
        m.degrees?.let { if (it >= 30) l += "Hoy llega a $it grados. ¿Pileta, ventilador o heladera abierta?" else if (it <= 10) l += "Hoy no pasa de $it grados. Día de manta y algo caliente." }
        if (m.rain) l += listOf("Hoy puede llover. Día de tortas fritas.", "Va a llover: ¿peli o paraguas?")
        return l }

    fun recall(m: Moment): List<String> = m.chats.filter { it.second >= 1 && it.first != Titles.EMPTY && it.first.length in 4..60 }.let { c -> c.take(3).map { (t, n) -> "${ago(n)} hablamos de «$t». ¿Seguimos?" } + c.filter { it.second in 25..400 }.take(5).map { (t, n) -> "¿Te acordás? ${ago(n)} me preguntabas por «$t»." } }

    fun hour(t: LocalDateTime) = when (t.hour) { in 0..4 -> LATE; in 5..7 -> EARLY; in 8..11 -> MORNING; in 12..13 -> NOON; in 14..19 -> AFTERNOON; else -> EVENING } + DAYS[t.dayOfWeek].orEmpty()

    /** Elige una que no esté en [seen], las últimas que salieron. Lo que pasa hoy tiene más chances, pero no sale siempre. */
    fun pick(m: Moment, seen: List<String> = emptyList(), dice: Random = Random): String {
        val d = m.now.toLocalDate(); val own = dates(m.memories, d)
        val bags = listOf(12 to own, 5 to special(d), 4 to situation(m), 2 to recall(m), 3 to hour(m.now), 4 to ALWAYS).map { (w, l) -> w to l.filter { it !in seen } }.filter { it.second.isNotEmpty() }
        if (bags.isEmpty()) return ALWAYS.random(dice)
        var n = dice.nextInt(bags.sumOf { it.first }); for ((w, l) in bags) { if (n < w) return l.random(dice); n -= w }; return ALWAYS.random(dice) }
}
