package app.ada.movil.core

import app.ada.movil.core.llm.Cloud
import app.ada.movil.core.llm.CloudError
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Lo que solo saben los equipos de la persona. La base lleva y trae, pero no puede leer ni inventar una orden. */
object Link {
    private const val ABC = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    fun code(): String { val r = SecureRandom(); return (1..24).map { ABC[r.nextInt(32)] }.joinToString("").chunked(4).joinToString("-") }
    fun clean(s: String) = s.uppercase().replace('O', '0').replace(Regex("[IL]"), "1").filter { it in ABC }
    fun valid(s: String) = clean(s).length == 24

    /** HKDF con SHA-256, una sola vuelta. */
    fun key(code: String): ByteArray {
        fun mac(k: ByteArray, d: ByteArray) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(k, "HmacSHA256")); doFinal(d) }
        return mac(mac("ada-equipos-v1".toByteArray(), clean(code).toByteArray()), "ordenes".toByteArray() + 1)
    }
    fun seal(key: ByteArray, text: String, about: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); c.updateAAD(about.toByteArray())
        return Base64.getEncoder().encodeToString(iv + c.doFinal(text.toByteArray()))
    }
    fun open(key: ByteArray, data: String, about: String): String? = runCatching {
        val b = Base64.getDecoder().decode(data); val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, b, 0, 12)); c.updateAAD(about.toByteArray()); String(c.doFinal(b, 12, b.size - 12))
    }.getOrNull()

    /** Todo lo que el otro equipo necesita, menos el correo y la contraseña. */
    fun invite(url: String, anon: String, code: String) = "ADA1." + Base64.getUrlEncoder().withoutPadding().encodeToString(JSONObject().put("u", url.trim().trimEnd('/')).put("k", anon).put("c", clean(code)).toString().toByteArray())
    fun readInvite(s: String): Triple<String, String, String>? = runCatching { val j = JSONObject(String(Base64.getUrlDecoder().decode(Regex("ADA1\\.([A-Za-z0-9_-]+)").find(s)!!.groupValues[1]))); Triple(j.getString("u"), j.getString("k"), j.getString("c")) }.getOrNull()?.takeIf { valid(it.third) }
}

class Device(val id: String, val name: String, val system: String, val kind: String, val allows: Set<String>, val seen: Long, val online: Boolean)
class Attached(val name: String, val type: String, val bytes: ByteArray)
class Outcome(val ok: Boolean, val text: String, val file: Attached? = null)

/** Manda órdenes a los otros equipos y espera la respuesta; y, si este equipo se deja manejar, las recibe. */
class Remote(private val cloud: () -> Cloud, private val key: () -> ByteArray?, private val sleep: (Long) -> Unit = Thread::sleep, private val clock: () -> Long = System::currentTimeMillis) {
    fun devices(): List<Device> {
        val k = key() ?: return emptyList(); val c = cloud(); val rows = c.devices(); val now = c.now()
        return rows.mapNotNull { r -> val j = Link.open(k, r.data, "equipo|${r.id}")?.let(::JSONObject) ?: return@mapNotNull null
            Device(r.id, j.optString("nombre"), j.optString("sistema"), j.optString("clase"), j.optJSONArray("permite")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty().toSet(), r.seen, now - r.seen < 75_000) }
    }
    fun forget(id: String) = cloud().forgetDevice(id)

    fun order(d: Device, action: String, data: JSONObject = JSONObject(), wait: Long = 25_000, cancelled: () -> Boolean = { false }): Outcome {
        val k = key() ?: return Outcome(false, "Falta vincular los equipos."); val c = cloud(); val id = UUID.randomUUID().toString()
        c.order(id, d.id, Link.seal(k, JSONObject().put("t", c.now()).put("accion", action).put("datos", data).toString(), "pedido|$id|${d.id}"))
        val end = clock() + wait; var got: String? = null
        try { while (clock() < end && !cancelled()) { sleep(350); got = c.answered(id) ?: continue; break } } finally { runCatching { c.forgetOrder(id) } }
        val raw = got ?: return Outcome(false, if (cancelled()) "Cancelado." else "${d.name} no contestó. Fijate que esté prendida y con mi programa abierto.")
        val j = Link.open(k, raw, "respuesta|$id|${d.id}")?.let(::JSONObject) ?: return Outcome(false, "La respuesta de ${d.name} no se pudo comprobar, así que la descarté.")
        return Outcome(j.optBoolean("ok"), j.optString("texto").take(12_000), j.optJSONObject("archivo")?.let { Attached(it.optString("nombre"), it.optString("tipo"), Base64.getDecoder().decode(it.getString("datos"))) })
    }

    // ---- Este equipo recibe ----

    /** Se anota (o se actualiza) en la lista. */
    fun announce(id: String, name: String, system: String, kind: String, allows: Set<String>) { val k = key() ?: return
        cloud().device(id, Link.seal(k, JSONObject().put("nombre", name).put("sistema", system).put("clase", kind).put("permite", JSONArray(allows.toList())).toString(), "equipo|$id")) }

    private val done = LinkedHashSet<String>()
    private var last = 0L
    /** Atiende lo que haya. Devuelve cuántas. */
    fun serve(me: String, act: (String, JSONObject) -> Outcome): Int {
        val k = key() ?: return 0; val c = cloud(); var n = 0
        for ((id, raw) in c.orders(me)) {
            val j = Link.open(k, raw, "pedido|$id|$me")?.let(::JSONObject) ?: continue
            val t = j.optLong("t")
            // Cada orden vale una sola vez y por poco tiempo, aunque alguien la vuelva a poner en la base.
            if (id in done || t < last - FRESH) continue
            done += id; if (done.size > 500) done.remove(done.first()); last = maxOf(last, t)
            val r = if (kotlin.math.abs(c.now() - t) > FRESH) Outcome(false, "La orden llegó tarde y no la hice.") else try { act(j.optString("accion"), j.optJSONObject("datos") ?: JSONObject()) } catch (e: Exception) { Outcome(false, e.message ?: "No pude.") }
            c.answer(id, Link.seal(k, JSONObject().put("ok", r.ok).put("texto", r.text).apply { r.file?.let { put("archivo", JSONObject().put("nombre", it.name).put("tipo", it.type).put("datos", Base64.getEncoder().encodeToString(it.bytes))) } }.toString(), "respuesta|$id|$me")); n++
        }
        return n
    }
    companion object { const val FRESH = 120_000L }
}

/** Lo que se le puede pedir a un equipo y qué hace falta confirmar. */
object Far {
    /** Acción, qué hace, qué va en «dato». */
    val ACTIONS = listOf(
        "estado" to "batería, memoria, disco y programa que está adelante", "abrir" to "un programa, una página o un archivo; dato: su nombre, dirección o ruta", "cerrar" to "un programa; dato: su nombre",
        "musica" to "dato: pausa, siguiente o anterior", "volumen" to "dato: 0 a 100, subir, bajar o silenciar", "escribir" to "texto donde está el cursor; dato: el texto", "teclas" to "un atajo; dato: por ejemplo ctrl+c, enter, alt+tab",
        "clic" to "x, y de 0 a 1000 sobre la pantalla; dato: vacío, derecho o doble", "pantalla" to "una captura, que vas a ver", "bloquear" to "bloquea la sesión", "suspender" to "la duerme", "apagar" to "la apaga", "reiniciar" to "la reinicia",
        "listar" to "archivos de una carpeta; dato: ruta, o vacío para la personal", "buscar" to "archivos por nombre; dato: parte del nombre", "traer" to "un archivo al teléfono; dato: ruta", "leer_portapapeles" to "lo copiado en ese equipo", "copiar" to "deja texto en el portapapeles; dato: el texto",
        "comando" to "ejecuta un comando de PowerShell (o de la consola) y devuelve lo que contesta; dato: el comando")
    val RISKY = setOf("cerrar", "escribir", "teclas", "clic", "suspender", "apagar", "reiniciar", "comando", "traer", "leer_portapapeles")

    class Ask(val action: String, val data: String, /** «compu» o el nombre que dijo. */ val where: String)

    private const val AT = "(?:compu|computadora|pc|notebook|laptop)"
    private val TAIL = Regex("^(.*?)[, ]+(?:en|de|a|desde) (?:la|mi|el) ($AT)[.!]?$")
    private val WHOLE = Regex("^(bloque\\w*|suspend\\w*|dorm\\w*|apag\\w*|reinici\\w*) (?:la|mi|el) ($AT)[.!]?$")

    /** «Abrí Chrome en la compu» no necesita pasar por una IA. Lo que no es claro, null. */
    fun parse(said: String): Ask? {
        val s = Wake.plain(said).lowercase().trim().trimEnd('.', '!').replace(Regex("^(?:ada[, ]+|che[, ]+|por favor[, ]+)+"), "").replace(Regex("[, ]+por favor$"), "")
        WHOLE.matchEntire(s)?.let { val v = it.groupValues[1]; val a = when { v in BLOCK -> "bloquear"; v in SLEEP -> "suspender"; v in OFF -> "apagar"; v in AGAIN -> "reiniciar"; else -> return null }; return Ask(a, "", it.groupValues[2]) }
        val m = TAIL.matchEntire(s) ?: return null; val what = m.groupValues[1].trim(); val at = m.groupValues[2]
        Regex("(?:abri|abrime|abre)(?:me)? (?:el |la |los |las )?([^,]{2,40})").matchEntire(what)?.let { return if (Regex(" (y|e|para|que) ").containsMatchIn(it.groupValues[1])) null else Ask("abrir", it.groupValues[1].trim(), at) }
        if (Regex("(?:pone |ponele |dale )?(?:pausa|play)|pausa(?:la|lo)?(?: la musica| el video)?|(?:segui|reanuda) (?:con )?la musica").matches(what)) return Ask("musica", "pausa", at)
        if (Regex("(?:pasa|pone|salta) (?:a )?(?:la |el )?(?:siguiente|proxima)(?: tema| cancion)?|siguiente(?: tema| cancion)?|pasa (?:de )?(?:tema|cancion)").matches(what)) return Ask("musica", "siguiente", at)
        if (Regex("(?:pone |volve )?(?:a )?(?:la |el )?(?:tema |cancion )?anterior").matches(what)) return Ask("musica", "anterior", at)
        if (Regex("(?:subi|subile|sube)(?: el)?(?: volumen)?").matches(what)) return Ask("volumen", "subir", at)
        if (Regex("(?:baja|bajale)(?: el)?(?: volumen)?").matches(what)) return Ask("volumen", "bajar", at)
        if (Regex("(?:silencia|mutea)(?: el)?(?: volumen| audio| sonido)?").matches(what)) return Ask("volumen", "silenciar", at)
        Regex("(?:pone|subi|baja)(?: el)? volumen (?:al|a) (\\d{1,3})(?: ?%| por ciento)?").matchEntire(what)?.let { val n = it.groupValues[1].toInt(); if (n <= 100) return Ask("volumen", "$n", at) }
        if (Regex("(?:mostra|mostrame|muestrame|pasame|manda|mandame|quiero ver)(?: (?:una )?captura(?: de)?)?(?: la)? pantalla|(?:una )?captura").matches(what)) return Ask("pantalla", "", at)
        if (Regex("(?:cuanta|que) bateria (?:le )?(?:queda|tiene)|(?:como esta|el estado)").matches(what)) return Ask("estado", "", at)
        return null
    }
    private val BLOCK = setOf("bloquea", "bloqueame", "bloquear"); private val SLEEP = setOf("suspende", "suspendeme", "suspender", "dormi", "dormime"); private val OFF = setOf("apaga", "apagame", "apagar"); private val AGAIN = setOf("reinicia", "reiniciame", "reiniciar")

    /** Cómo se le pregunta a la persona. */
    fun question(action: String, data: String, x: Int, y: Int, where: String): String {
        val d = data.replace('\n', ' ').let { if (it.length > 220) it.take(220) + "… (${it.length} letras)" else it }
        return when (action) {
            "cerrar" -> "¿Cierro $d en $where?"; "escribir" -> "¿Escribo en $where: «$d»?"; "teclas" -> "¿Aprieto $d en $where?"; "clic" -> "¿Hago clic en $where, en el punto $x, $y?"
            "suspender" -> "¿Suspendo $where?"; "apagar" -> "¿Apago $where? Lo que no esté guardado se pierde."; "reiniciar" -> "¿Reinicio $where? Lo que no esté guardado se pierde."
            "comando" -> "¿Ejecuto en $where: $d?"; "traer" -> "¿Traigo $d desde $where?"; "leer_portapapeles" -> "¿Leo lo que está copiado en $where?"; else -> "¿Hago «$action» en $where?"
        }
    }
}
