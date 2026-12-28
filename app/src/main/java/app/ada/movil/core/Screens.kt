package app.ada.movil.core

/** Un elemento de la pantalla, sin nada de Android para poder probarlo. */
data class UiItem(
    val label: String, val id: String = "", val editable: Boolean = false, val clickable: Boolean = false, val password: Boolean = false,
    val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0, val hint: Boolean = false, val enabled: Boolean = true,
) {
    val midY get() = (top + bottom) / 2
}

/** Lee una pantalla: dónde se escribe, qué botón manda y qué no se toca sin preguntar. */
object Screens {
    private val SEND = Regex("^(enviar|envia|mandar|send|submit)( (mensaje|message|prompt|al chat|ahora|now))?$")
    private val SEND_ID = Regex("(^|[^a-z])(send|submit|enviar)([^a-z]|$)")
    private val NOT_SEND = Regex("mic|voz|voice|voi|dict|audio|adjunt|attach|agreg|add|mas opciones|more|camara|camera|foto|photo|cerrar|close|atras|back|emoji|sticker|modelo|model|stop|deten|parar|cancel")

    /** Dónde se escribe el mensaje: el campo más bajo que no sea una contraseña. */
    fun input(items: List<UiItem>): Int? = items.indices.filter { items[it].editable && !items[it].password }.maxByOrNull { items[it].bottom }

    fun send(items: List<UiItem>, input: UiItem): Int? {
        val able = items.indices.filter { items[it].clickable && items[it].enabled && !items[it].editable }
        able.filter { SEND.matches(plain(items[it].label)) }.minByOrNull { kotlin.math.abs(items[it].midY - input.midY) }?.let { return it }
        able.filter { SEND_ID.containsMatchIn(items[it].id.lowercase()) }.minByOrNull { kotlin.math.abs(items[it].midY - input.midY) }?.let { return it }
        // Un ícono sin nombre a la derecha del texto, si es el único que no parece otra cosa.
        val tall = (input.bottom - input.top).coerceAtLeast(80)
        return able.filter { val i = items[it]; i.label.isBlank() && i.left > input.left && i.right > (input.left + input.right) / 2 && kotlin.math.abs(i.midY - input.bottom) < tall * 2 && !NOT_SEND.containsMatchIn(plain(i.label + " " + i.id)) }
            .maxByOrNull { items[it].right }
    }

    private val WORKING = Regex("^(pensando|thinking|trabajando|working|buscando|searching|escribiendo|typing|cargando|loading|enviando|sending|leyendo|reading|entregado|enviado|delivered|sent|visto|read|ahora|now|hoy|today)\\b.{0,40}$|^\\d{1,2}:\\d{2}.{0,6}$")
    /** Lo que apareció desde que se mandó el mensaje, sin botones ni avisos de «pensando». */
    fun fresh(before: Set<String>, now: List<UiItem>, sent: String): List<String> {
        val mine = plain(sent)
        return now.filter { !it.editable && !it.clickable && it.label.length > 1 }.map { it.label.trim() }
            .filter { t -> val p = plain(t); t !in before && p != mine && !(p.length > 12 && (p in mine || mine in p)) && !WORKING.containsMatchIn(p) && p.any { it.isLetter() } }.distinct()
    }
    fun busy(now: List<UiItem>) = now.any { val p = plain(it.label); Regex("^(pensando|thinking|trabajando|working|escribiendo|typing|buscando|searching)").containsMatchIn(p) || it.clickable && Regex("^(detener|stop|parar)( |$)").containsMatchIn(p) }

    private val APPROVE = Regex("^(aprobar|aprobado|permitir|permitir una vez|confirmar|si|si, .*|aceptar|enviar|approve|allow|allow once|confirm|yes|yes, .*|accept)$")
    private val REJECT = Regex("^(rechazar|no permitir|denegar|cancelar|no|no, .*|reject|deny|don'?t allow|cancel|decline)$")
    /** El botón de aprobar o rechazar, solo si hay uno de cada uno: así se sabe que es una pregunta. */
    fun decision(items: List<UiItem>, yes: Boolean): Int? {
        val able = items.indices.filter { items[it].clickable && items[it].enabled }
        val a = able.filter { APPROVE.matches(plain(items[it].label)) }; val r = able.filter { REJECT.matches(plain(items[it].label)) }
        return if (a.size == 1 && r.size == 1) (if (yes) a else r)[0] else null
    }

    private val RISKY = Regex("\\b(enviar|envia|mandar|send|publicar|publica|post|compartir|share|pagar|paga|pay|comprar|compra|buy|checkout|transferir|transfer|donar|eliminar|borrar|delete|remove|quitar|vaciar|confirmar|confirm|aceptar|accept|llamar|videollamada|call|pedir|order|reservar|book|suscribir\\w*|subscribe|instalar|install|desinstalar|uninstall|permitir|allow|aprobar|approve|bloquear|block|reportar|report|cerrar sesion|sign out|log out|salir del grupo|seguir|follow|unirse|join|responder|reply|guardar|save|cancelar (viaje|pedido|reserva|suscripcion))\\b")
    /** Tocar esto manda, paga, borra o publica algo: se pregunta siempre. Un botón sin nombre, también. */
    fun risky(i: UiItem) = i.label.isBlank() || RISKY.containsMatchIn(plain(i.label)) || SEND_ID.containsMatchIn(i.id.lowercase())

    private val CLOSED = Regex("bank|banco|banc[oa]|bbva|santander|galicia|macro|brubank|uala|mercadopago|naranja|personalpay|cuentadni|modo\\.|paypal|wallet|billetera|binance|lemon|ripio|belo|coinbase|metamask|revolut|wise|authenticator|bitwarden|1password|lastpass|keepass|dashlane|okta|authy|miargentina|afip")
    private val SYSTEM = Regex("^(com\\.android\\.settings|com\\.samsung\\.android\\.(settings|spay|samsungpass|knox).*|com\\.android\\.(systemui|vending|packageinstaller|permissioncontroller)|com\\.google\\.android\\.(packageinstaller|permissioncontroller)|app\\.ada\\.movil)$")
    /** Bancos, billeteras, contraseñas y ajustes del sistema: ADA no las lee ni las toca, ni con permiso. */
    fun closed(pkg: String, name: String) = SYSTEM.matches(pkg) || CLOSED.containsMatchIn(pkg.lowercase()) || CLOSED.containsMatchIn(plain(name).replace(" ", ""))

    /** La pantalla en palabras, con un número para cada cosa. Lo que es contraseña no se incluye. */
    fun describe(app: String, items: List<UiItem>, max: Int = 3200): String = buildString {
        append("Pantalla de ").append(app).append(":\n")
        for ((n, i) in items.withIndex()) {
            if (i.password) continue
            if (i.label.isBlank() && !i.clickable && !i.editable) continue
            val kind = when { i.editable -> "campo"; i.clickable -> "botón"; else -> "texto" }
            val line = "$n $kind: ${i.label.replace(Regex("\\s+"), " ").take(if (i.clickable) 90 else 240).ifBlank { i.id.substringAfterLast('/').ifBlank { "sin nombre" } }}${if (i.hint) " (vacío)" else ""}\n"
            if (length + line.length > max) { append("… hay más; deslizá para verlo.\n"); break }
            append(line)
        }
    }

    fun plain(s: String) = Wake.plain(s).replace(Regex("\\s+"), " ").trim().trimEnd('.', '!', '…')
}
