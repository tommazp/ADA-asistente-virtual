package app.ada.movil.core

/**
 * El test de transcripción: la persona lee unas frases a su velocidad y se compara lo que se entendió con lo que decía.
 * De ahí salen dos cosas que quedan en el teléfono: a qué ritmo conviene pasarle el audio al oído y qué palabras le entiende siempre mal.
 * No vuelve a entrenar el reconocedor: corrige lo que escribe.
 */
object Ear {
    /** Una palabra o frase que se oye mal y lo que quiso decir. */
    data class Fix(val heard: String, val meant: String) {
        fun line() = "$heard\t$meant"
        companion object { fun read(s: String) = s.split('\t').takeIf { it.size == 2 && it.all(String::isNotBlank) }?.let { Fix(it[0], it[1]) } }
    }
    const val MAX = 150

    /** Cuánto se estira el audio antes de pasárselo al oído. Lo dicho rápido se entiende mejor un poco más lento. */
    val PACES = floatArrayOf(1f, 1.12f, 1.25f)
    /** Hay que ganar por esto, en puntos, para dejar de usar el audio tal cual: estirarlo lo hace un poco más lento. */
    private const val WORTH = 2

    val PHRASES = listOf("Che, ADA, fijate cuánto sale el pasaje a Rosario", "Recordame mañana a la tarde sacar la basura", "Poneme una canción tranquila en YouTube Music", "Decile a Duet que me ordene los correos de esta semana",
        "No me acuerdo dónde dejé las llaves del auto", "Agregá yerba, leche y pan rallado a la lista de compras", "Ya hice el hábito de leer diez minutos", "Bajá el volumen que está muy fuerte", "Explicame de nuevo eso que dijiste recién", "Abrí WhatsApp y buscá el grupo de la familia")

    private val ORDER = Regex("(ada )?(quiero |quisiera |necesito |vamos a |vamos con |dale |empeza |empezar |arranca |arrancar |inicia |iniciar |hace |hacer |hagamos |abri |abrir )*(el |un |con el )?(test|tes|text|testeo|prueba)( de)?( la| las| mi| mis)? (trans|tras|tran)\\s?(cript|crip|script|scrip)\\w*")
    private val BETTER = Regex("(ada )?(quiero |quisiera |necesito |vamos a |ayudame a )*mejor(ar|emos|a)( la| las| mi| mis| tus| tu)? (trans|tras)crip\\w*")
    /** «test_transcript», «empezá el test de transcripción», «quiero mejorar las transcripciones». */
    fun asks(text: String): Boolean = Wake.words(text.replace('_', ' ')).let { w -> w.size <= 9 && w.joinToString(" ").let { ORDER.matches(it) || BETTER.matches(it) } }

    /** De 0 a 100, cuántas palabras salieron bien. */
    fun score(meant: String, heard: String): Int { val a = words(meant); val b = words(heard); if (a.isEmpty()) return 0; return (100 - 100 * cost(a, b).last().last() / a.size).coerceIn(0, 100) }
    /** «Ada» y «hada» suenan igual: no cuenta como error. */
    private fun words(s: String) = Wake.words(s).map { if (Wake.isName(it)) "ada" else it }
    private fun cost(a: List<String>, b: List<String>): Array<IntArray> { val d = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in 0..a.size) for (j in 0..b.size) d[i][j] = if (i == 0) j else if (j == 0) i else minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d }

    /** Palabras de todos los días: cambiarlas solas arruinaría otras frases. */
    private val COMMON = ("a al ante algo alguien algun alguna ahi ahora alla antes aqui asi aun aunque ayer bajo bien buen bueno buena cada casa casi cerca como con contra cosa cosas cual cuando cuanto da dale dar de decir del desde despues dia dias dice dijo donde dos durante e el ella ellos en entonces entre era eran es esa ese eso esta estaba estan estar estas este esto estoy fue fuera gente gracias gran grande ha haber habia hace hacer hacia hasta hay hola hoy ir la las le les lo los luego lugar mal manana mas me mejor menos mi mientras mio mira mis mismo momento mucho mucha muy nada nadie ni no noche nos nosotros nuestro nuevo nunca o otra otro para parte pasa pero poco poder podes por porque primero puede puedo pues que quien quiere quiero sabe se sea semana ser si sido siempre sin sobre solo son soy su sus tal tambien tan tanto tarde te tenemos tener tengo tenes ti tiempo tiene tienen toda todavia todo todos trabajo tres tu tus un una uno unos vamos van vas ve veces ver vez vida viene vos voy va y ya yo che eh ah mano perro gato mesa agua calle auto llave leche pan hora horas ano mes hombre mujer hijo madre padre amigo verdad razon idea caso nombre problema").split(" ").toSet()
    /** Nombres que el oído no conoce: si los escribe mal, lo que haya escrito no quería decir otra cosa. */
    private val NAMES = setOf("ada", "duet", "youtube", "music", "whatsapp", "spotify", "claude", "gemini", "instagram", "tiktok", "chamigo")

    /** Lo que se puede corregir de una frase: lo oído distinto, siempre que cambiarlo no toque palabras comunes sueltas. */
    fun fixes(meant: String, heard: String, own: Set<String> = emptySet()): List<Fix> {
        val a = words(meant); val b = words(heard); if (a.isEmpty() || b.isEmpty() || score(meant, heard) < 40) return emptyList()
        val shown = Regex("[\\p{L}\\p{N}]+").findAll(meant).map { it.value }.toList(); val d = cost(a, b); val out = ArrayList<Fix>()
        // De atrás para adelante, juntando los tramos distintos entre dos palabras que coinciden.
        val same = ArrayList<Pair<Int, Int>>(); var i = a.size; var j = b.size
        while (i > 0 || j > 0) { if (i > 0 && j > 0 && a[i - 1] == b[j - 1] && d[i][j] == d[i - 1][j - 1]) { same += i - 1 to j - 1; i--; j-- } else if (i > 0 && j > 0 && d[i][j] == d[i - 1][j - 1] + 1) { i--; j-- } else if (i > 0 && d[i][j] == d[i - 1][j] + 1) i-- else j-- }
        same.reverse(); val stops = listOf(-1 to -1) + same + (a.size to b.size)
        for (k in 1 until stops.size) {
            var m0 = stops[k - 1].first + 1; var m1 = stops[k].first; var h0 = stops[k - 1].second + 1; var h1 = stops[k].second
            if (m0 >= m1 || h0 >= h1 || m1 - m0 > 4 || h1 - h0 > 4) continue
            val special = a.subList(m0, m1).any { it in NAMES || it in own }; val said = b.subList(h0, h1)
            // Sin un nombre propio de por medio se corrige solo junto a la palabra de al lado: así no cambia nada en otra frase.
            if (!special || said.all { it in COMMON } || said.joinToString("").length < 4) { if (k - 1 > 0) { m0--; h0-- } else if (k < stops.size - 1) { m1++; h1++ } else continue }
            val w = b.subList(h0, h1); if (w.all { it in COMMON } && w.size < 3) continue
            // Si se comió media frase, lo que quedó suele ser algo que también se dice: «qué arte» no es siempre «Che, ADA, fijate».
            if (w.sumOf { it.length } < 0.65 * a.subList(m0, m1).sumOf { it.length }) continue
            out += Fix(w.joinToString(" "), shown.subList(m0, m1).joinToString(" "))
        }
        return out.filter { usable(it) }
    }
    /** Lo que se oyó al decir una palabra suya, sola. */
    fun own(meant: String, heard: String): Fix? { val w = Wake.words(heard); if (w.isEmpty() || w.size > 5 || w.all { it in COMMON } || w.joinToString("").length < 3) return null
        return Fix(w.joinToString(" "), meant.trim().take(60)).takeIf(::usable) }
    private fun usable(f: Fix) = Wake.words(f.heard) != Wake.words(f.meant) && f.heard.length in 3..80
    /** Suma los nuevos: lo último que se aprendió de una misma escucha es lo que vale. */
    fun merge(old: List<Fix>, new: List<Fix>) = (old.filter { o -> new.none { it.heard == o.heard } } + new.distinctBy { it.heard }).takeLast(MAX)

    private val WORD = Regex("[\\p{L}\\p{N}]+")
    /** Corrige lo que se sabe que se oye mal. */
    fun mend(text: String, fixes: List<Fix>): String {
        if (fixes.isEmpty() || text.isBlank()) return text
        val found = WORD.findAll(text).toList(); val w = found.map { Wake.plain(it.value) }; val all = fixes.map { Wake.words(it.heard) to it }.sortedByDescending { it.first.size }
        val out = StringBuilder(); var at = 0; var i = 0
        while (i < w.size) {
            val hit = all.firstOrNull { (h, _) -> h.isNotEmpty() && i + h.size <= w.size && w.subList(i, i + h.size) == h }
            if (hit == null) { i++; continue }
            val from = found[i].range.first; out.append(text, at, from)
            // La mayúscula se mantiene si arrancaba la frase.
            out.append(hit.second.meant.let { m -> if (text[from].isUpperCase() || out.isEmpty()) m else if (Wake.words(m).first() in NAMES || m.drop(1).any(Char::isUpperCase)) m else m.replaceFirstChar(Char::lowercase) })
            i += hit.first.size; at = found[i - 1].range.last + 1
        }
        return out.append(text, at, text.length).toString()
    }

    /** El mismo audio, [k] veces más largo. */
    fun stretch(x: FloatArray, k: Float): FloatArray { if (k <= 1.001f || x.size < 2) return x
        return FloatArray((x.size * k).toInt()) { i -> val p = i / k; val n = p.toInt().coerceAtMost(x.size - 1); val f = p - n; val b = x[minOf(n + 1, x.size - 1)]; x[n] + (b - x[n]) * f } }

    /** Lo que se midió en una frase: qué se entendió a cada ritmo. */
    class Take(val meant: String, val heard: List<String>)
    /** El ritmo que mejor entendió en todas las frases. */
    fun best(takes: List<Take>): Float { if (takes.isEmpty()) return 1f; val s = PACES.indices.map { i -> takes.sumOf { score(it.meant, it.heard[i]) } / takes.size.toDouble() }
        val top = s.indices.maxByOrNull { s[it] }!!; return if (s[top] >= s[0] + WORTH) PACES[top] else 1f }
    fun percent(takes: List<Take>, pace: Float, fixes: List<Fix> = emptyList()): Int { val i = PACES.indexOfFirst { it == pace }.coerceAtLeast(0); return if (takes.isEmpty()) 0 else takes.sumOf { score(it.meant, mend(it.heard[i], fixes)) } / takes.size }
}
