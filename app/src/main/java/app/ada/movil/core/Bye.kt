package app.ada.movil.core

/** Reconoce cuándo la persona se despide, lo diga como lo diga, y qué pidió antes de despedirse. */
object Bye {
    /** Solo pueden ser un saludo de despedida. */
    private const val STRONG = "b+a+[iy]+|b+y+e*s?|v+a+[iy]+|b+i+e+|baibai|baybay|byebye|vaivai|babai|b+y+e+b+y+e+|cha+[uo]+s?|ciao|adios|chaucito|chauch(?:au|ao|i|is|a)|chaochao|chau chi"
    /** Cómo escribe el oído un «chau» dicho rápido o pegado a otra palabra. Medido con voces de prueba. Vale solo si no dice nada más. */
    private const val MANGLED = "chavo|echao|echado|(?<!cha )cha|jow|yao|chauli|chau?sta manana|(?:chavo|chao|chau) (?:h?asta|esta) manana|chaunos vemos|chagua(?: ?de ?ar?| ?dear?| ?de)?|chavadas?|chaug[lr]as|tauchi|taichi"
    private const val DAY = "lunes|martes|miercoles|jueves|viernes|sabado|domingo"
    private const val WHEN = "luego|despues|manana|pronto|otro dia|otro rato|otro momento|en un rato|en un ratito|mas tarde|mas rato|a la noche|a la tarde|esta noche|esta tarde|el (?:$DAY)|la semana que viene|la proxima|cualquier cosa"
    private const val CALL = "(?: (?:la|el|esta|este|con la|con el))? (?:llamada|llamado|charla|conversacion|chat|comunicacion|sesion)"
    /** Frases que además pueden ser parte de un pedido: valen solas, o después de una pausa o un «gracias». */
    private const val SOFT = "(?:nos|ya nos) (?:vemos|estamos viendo|re vemos|hablamos|escuchamos|estamos hablando)(?: (?:$WHEN))?|hablamos(?: (?:$WHEN))?|hasta (?:$WHEN|la vista|siempre|nunca|aca|aca llegamos)" +
        "|(?:despues|luego|mas tarde|manana|en un rato|otro dia) (?:te hablo|te llamo|hablamos|charlamos|seguimos|la seguimos|nos vemos)|(?:la )?seguimos (?:$WHEN)|te (?:hablo|llamo|veo|busco) (?:$WHEN)" +
        "|(?:ya )?me (?:voy|estoy yendo|despido)(?: yendo| a dormir| a la cama| a descansar| a trabajar| a comer| a banar)?|(?:ya )?(?:me tengo que ir|tengo que irme|tengo que cortar|te tengo que dejar|te tengo que cortar)|te dejo(?: tranquila| descansar| en paz)?" +
        "|que (?:descanses|duermas bien|andes bien|estes bien|te vaya bien|la pases bien|suenes con los angelitos|tengas (?:un |una )?(?:buen|buena|linda|lindo|hermosa|hermoso|feliz) (?:dia|noche|tarde|finde|fin de semana|semana|descanso))|cuidate(?: mucho)?|descansa|dulces suenos" +
        "|(?:anda|ve|andate|vete) a (?:dormir|descansar)|andate|vete|dormite|a dormir|(?:ya )?(?:te )?podes (?:irte|ir|cerrarte|cerrar|cortar|colgar|dormir|descansar|apagarte)(?: a dormir| a descansar)?" +
        "|(?:cerra|cierra|cerrar|corta|cortar|colga|cuelga|colgar|termina|terminar|terminemos|finaliza|finalizar|cortemos|cerremos)$CALL|cerrate|cierrate|serrate|sierrate|cerate|cierate|cierrese|cerrarte|cerra|cierra|corta|cortame|colga|colgame|cuelga|apagate|desactivate|desconectate|retirate|terminamos" +
        "|(?:ya )?(?:me las (?:tomo|pico)|me rajo|me piro|me tomo el palo|nos fuimos|nos re vimos|te corto|la corto|corto aca|corto y fuera|cuelgo|te cuelgo|cortala ahi|corta nomas|corto nomas|besitos?|abrazos?)"
    /** Dan por terminada la charla solo si no dice nada más: «quiero una pizza, nada más» no se despide. */
    private const val DONE = "eso (?:es|era|seria|fue) todo|es todo|nada mas|no necesito (?:nada )?mas(?: nada)?|no hace falta nada mas|con eso (?:estoy|alcanza|es suficiente|ya esta)|listo por hoy|ya esta"
    private const val POLITE = "(?:muchas |muchisimas |mil |no )?gracias(?: por todo| por la ayuda| por ayudarme| por tu ayuda| de nuevo| otra vez)?|listo|bueno|buenisimo|dale|ok|okay|okey|genial|perfecto|joya|barbaro|excelente|che|ada|hada|adda|ahda|amiga|linda|genia|reina|querida|hermosa|y|entonces|ya|por (?:hoy|ahora|todo)|te quiero(?: mucho)?|sos (?:una )?(?:genia|lo mas)|un beso|un beso grande|besos|un abrazo|todo bien|buenas noches|buena noche|esta bien|vos tambien|igualmente|buena|no|nah|na|si|sisi|nono|ah|eh|oh|uh|mm+|ok ok|bien|joya|tranqui|tranquila|de una|obvio|claro|barbaro|todo|muy amable|un gusto|un placer|me alegro|sos una capa|capa|crack"
    private fun tail(p: String) = Regex("(?:^| )($p)$")
    private val strong = tail(STRONG); private val soft = tail(SOFT); private val done = tail(DONE); private val polite = tail(POLITE); private val mangled = tail(MANGLED)
    /** Cómo oye el reconocedor un «byeee» estirado: «vaei», «paí», «bi, by». Solo cuenta pegado a un «gracias». */
    private val HEARD = Regex("gracias((?: [bvp]+[aeiy]+)+)$")
    /** «Decile que bye bye», «¿qué significa hasta luego?»: hablan de despedirse, no se despiden. */
    private val ABOUT = Regex("\\b(?:dig\\w*|decil\\w*|deci|decir\\w*|dice\\w*|dile\\w*|mand\\w*|escrib\\w*|avisal\\w*|contestal\\w*|respond\\w*|signific\\w*|traduc\\w*|pronunci\\w*|mensaje|cancion|tema|pelicula)\\b")
    private val WORD = Regex("[\\p{L}\\p{N}]+")

    private class Cut(val left: Int, val bye: Boolean, val thanks: Boolean, /** Hubo un «chau» bien oído. */ val sure: Boolean)

    /** Va sacando despedidas y cortesías desde el final, y dice cuántas palabras quedan. */
    private fun cut(words: List<String>): Cut {
        var s = words.joinToString(" "); var bye = false; var closed = false; var thanks = false; var sure = false
        HEARD.find(s)?.let { s = s.removeSuffix(it.groupValues[1]); bye = true; sure = true }
        while (s.isNotEmpty()) {
            val m = listOf(strong, soft, done, polite, mangled).mapNotNull { r -> r.find(s)?.let { r to it } }.maxByOrNull { it.second.groupValues[1].length } ?: break
            when (m.first) { strong, soft -> { bye = true; sure = true }; mangled -> bye = true; done -> closed = true; else -> if ("gracias" in m.second.groupValues[1]) thanks = true }
            s = s.substring(0, m.second.range.first)
        }
        return Cut(if (s.isEmpty()) 0 else s.count { it == ' ' } + 1, if (s.isEmpty()) bye || closed else sure, thanks, sure)
    }

    /** null si no se despide; vacío si solo se despide; si no, lo que pidió antes. */
    fun leaving(text: String): String? {
        val found = WORD.findAll(text).toList(); if (found.isEmpty()) return null
        val c = cut(found.map { Wake.plain(it.value) }); if (!c.bye) return null
        if (c.left == 0) return ""
        val said = found.take(c.left).joinToString(" ") { Wake.plain(it.value) }
        val paused = text.substring(found[c.left - 1].range.last + 1, found[c.left].range.first).any { it in ",.;:!?…" }
        if (ABOUT.containsMatchIn(said) || !paused && !c.thanks) return null
        return text.substring(0, found[c.left - 1].range.last + 1).trim()
    }

    /** «Muchas gracias, ADA»: si no pide nada más, también cierra. */
    fun thanks(text: String): Boolean = Wake.words(text).let { it.isNotEmpty() && cut(it).run { left == 0 && thanks } }
    private val NIGHT = Regex("(?:bueno |listo |dale )*(?:muy )?buenas noches(?: ada| hada)?")
    /** Al llegar es un saludo; en medio de la charla, una despedida. */
    fun night(text: String) = NIGHT.matches(Wake.words(text).joinToString(" "))

    private val PARTING = Regex("\\b(?:$STRONG|nos vemos|hasta (?:luego|manana|pronto|la proxima)|que descanses|cuidate|que tengas (?:una? )?(?:buen|buena|linda|lindo|hermosa|hermoso))\\b")
    /** Ella misma contestó despidiéndose a alguien que se iba: aunque el oído no haya reconocido la despedida, la charla terminó. */
    fun mutual(said: String, reply: String): Boolean {
        val mine = Wake.words(said); val hers = Wake.words(reply).joinToString(" ")
        if (mine.isEmpty() || mine.size > 9 || '?' in reply || hers.count { it == ' ' } > 18 || ABOUT.containsMatchIn(mine.joinToString(" "))) return false
        return PARTING.containsMatchIn(hers)
    }
}
