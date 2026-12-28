package app.ada.movil

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.ada.movil.core.ElevenLabs
import app.ada.movil.core.Spark
import app.ada.movil.core.VoicePrint
import app.ada.movil.core.llm.Effort
import app.ada.movil.core.llm.Specs
import org.json.JSONArray
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Ajustes. Las claves se guardan cifradas con el Android Keystore y no salen en las copias de seguridad. */
class Store(private val context: Context) {
    private val p = context.getSharedPreferences("ada", Context.MODE_PRIVATE)
    init { Face.load(context); Photo.load(context) }

    var name: String
        get() = p.getString("name", "Tomi")!!
        set(v) = p.edit().putString("name", v.trim()).apply()
    /** El color principal. */
    /** Los cuatro botones del widget de atajos. */
    var barKeys: List<String>
        get() = p.getString("barKeys", "")!!.split(',').filter { it.isNotEmpty() }
        set(v) = p.edit().putString("barKeys", v.joinToString(",")).apply()
    var tint: String
        get() = p.getString("tint", "ada")!!
        set(v) { p.edit().putString("tint", v).apply(); app.ada.movil.core.Tint.now = app.ada.movil.core.Tint.of(v) }
    var on: Boolean
        get() = p.getBoolean("on", true)
        set(v) = p.edit().putBoolean("on", v).apply()
    var model: String
        get() = p.getString("model", MODELS[0].second)!!
        set(v) { p.edit().putString("model", v).apply(); if (chosen.startsWith("claude|")) chosen = "claude|$v" }
    var voice: String
        get() = p.getString("voice", "")!!.let { if (it in ElevenLabs.GONE) "" else it }
        set(v) = p.edit().putString("voice", v).apply()
    /** Nombre de la voz elegida, si es una de la cuenta de ElevenLabs. */
    var voiceLabel: String
        get() = p.getString("voiceLabel", "")!!
        set(v) = p.edit().putString("voiceLabel", v).apply()
    /** Ritmo de la voz: 1 es el normal. */
    var pace: Float
        get() = p.getFloat("pace", 1f)
        set(v) = p.edit().putFloat("pace", v).apply()
    var expressive: Boolean
        get() = p.getBoolean("expressive", false)
        set(v) = p.edit().putBoolean("expressive", v).apply()
    /** Cuántos segundos de más espera antes de contestar. */
    var calm: Double
        get() = p.getFloat("calm", app.ada.movil.core.Listener.CALM.toFloat()).toDouble()
        set(v) = p.edit().putFloat("calm", v.toFloat()).apply()
    /** Se calla y escucha si le hablan encima. */
    var barge: Boolean
        get() = p.getBoolean("barge", true)
        set(v) = p.edit().putBoolean("barge", v).apply()
    /** Oír con el filtro de llamadas del teléfono, que saca el parlante antes de que llegue a la app. */
    var phoneFilter: Boolean
        get() = p.getBoolean("phoneFilter", false)
        set(v) = p.edit().putBoolean("phoneFilter", v).apply()
    // ---- La ventana flotante ----
    /** Burbuja sobre las otras apps; apagada, vuelve el anillo grande. */
    var bubble: Boolean
        get() = p.getBoolean("bubble", true)
        set(v) = p.edit().putBoolean("bubble", v).apply()
    /** La burbuja chica queda siempre a mano, aunque no estén hablando. */
    /** Mirar la pantalla cuando se lo piden, sin volver a preguntar. */
    /** Dejó que lo que se escucha para reconocer una canción salga del teléfono. */
    var mayTune: Boolean
        get() = p.getBoolean("may_tune", false)
        set(v) = p.edit().putBoolean("may_tune", v).apply()
    var mayLook: Boolean
        get() = p.getBoolean("may_look", false)
        set(v) = p.edit().putBoolean("may_look", v).apply()
    /** Pausar lo que suene en el teléfono mientras charlan. */
    var quiet: Boolean
        // Antes venía prendido con otro nombre: ahora, si no lo pide, la música solo baja.
        get() = p.getBoolean("pauses", false)
        set(v) = p.edit().putBoolean("pauses", v).apply()
    /** Ver la pantalla desde que la llaman, sin pedirlo cada vez. */
    var shareCalls: Boolean
        get() = p.getBoolean("shareCalls", false)
        set(v) = p.edit().putBoolean("shareCalls", v).apply()
    /** Cuánto más hay que esperar a esta persona, en segundos. */
    var rhythm: Double
        get() = p.getFloat("rhythm", 0f).toDouble()
        set(v) = p.edit().putFloat("rhythm", v.toFloat()).apply()
    /** Atender solo a quien más la usa. */
    var onlyMe: Boolean
        get() = p.getBoolean("onlyMe", false)
        set(v) = p.edit().putBoolean("onlyMe", v).apply()
    /** Cómo suenan las voces conocidas: números, no audio. No sale del teléfono. */
    var voices: String
        get() = p.getString("voices", "")!!
        set(v) = p.edit().putString("voices", v).apply()
    /** Con qué manera de escuchar se oye menos a sí misma. */
    var tuning: String
        get() = p.getString("tuning", "")!!
        set(v) = p.edit().putString("tuning", v).apply()
    /** Cuántos hilos le conviene usar a cada voz en este teléfono. */
    /** Cuánto tarda este teléfono en armar la voz. */
    var runway: String get() = p.getString("runway", "").orEmpty(); set(v) = p.edit().putString("runway", v).apply()
    fun threads(voice: String) = p.getInt("threads-$voice", 0)
    fun threads(voice: String, n: Int) = p.edit().putInt("threads-$voice", n).apply()
    // ---- Buscar charla ----
    var initiative: Spark.How
        get() = Spark.How.entries.firstOrNull { it.name == p.getString("initiative", null) } ?: Spark.How.SOME
        set(v) = p.edit().putString("initiative", v.name).apply()
    var sparks: List<String>
        get() = p.getString("sparks", "")!!.split('\n').filter { it.isNotEmpty() }
        set(v) = p.edit().putString("sparks", v.joinToString("\n") { it.replace('\n', ' ') }).apply()
    var opened: String
        get() = p.getString("opened", "")!!
        set(v) = p.edit().putString("opened", v).apply()
    /** Última charla, última vez que habló sola, cuántas veces ese día y cuántas seguidas sin respuesta. */
    var talkedAt: Long
        get() = p.getLong("talkedAt", 0)
        set(v) = p.edit().putLong("talkedAt", v).apply()
    var sparkedAt: Long
        get() = p.getLong("sparkedAt", 0)
        set(v) = p.edit().putLong("sparkedAt", v).apply()
    var sparkDay: Pair<Long, Int>
        get() = p.getLong("sparkDay", 0) to p.getInt("sparkCount", 0)
        set(v) = p.edit().putLong("sparkDay", v.first).putInt("sparkCount", v.second).apply()
    var ignored: Int
        get() = p.getInt("ignored", 0)
        set(v) = p.edit().putInt("ignored", v).apply()
    /** La pestaña del costado, y qué muestra. */
    var island: Boolean get() = p.getBoolean("island", true); set(v) = p.edit().putBoolean("island", v).apply()
    var islandTalk: Boolean get() = p.getBoolean("islandTalk", true); set(v) = p.edit().putBoolean("islandTalk", v).apply()
    var islandNews: Boolean get() = p.getBoolean("islandNews", true); set(v) = p.edit().putBoolean("islandNews", v).apply()
    var islandMusic: Boolean get() = p.getBoolean("islandMusic", true); set(v) = p.edit().putBoolean("islandMusic", v).apply()
    var islandPower: Boolean get() = p.getBoolean("islandPower", true); set(v) = p.edit().putBoolean("islandPower", v).apply()
    /** Pidió que la pestaña esté siempre: lo que hubiera quedado apagado de una versión vieja se prende, una sola vez. */
    fun stays() { if (!p.getBoolean("islandAlways", false)) p.edit().putBoolean("islandAlways", true).putBoolean("islandStays", true).apply() }
    var islandStays: Boolean get() = p.getBoolean("islandStays", true); set(v) = p.edit().putBoolean("islandStays", v).apply()
    /** Achicó la charla la última vez. */
    /** A qué altura va su centro: 0 es arriba de todo. */
    /** De qué lados está pegada la pestaña, y a qué altura y a qué ancho de la pantalla quedó. */
    /** Escondida: solo se ve una barrita. */ var islandThin: Boolean get() = p.getBoolean("islandThin", false); set(v) = p.edit().putBoolean("islandThin", v).apply()
    /** El punto justo del borde donde quedó la barrita, de 0 a 1; -1 si nunca se movió. */
    var railX: Float get() = p.getFloat("railX", -1f); set(v) = p.edit().putFloat("railX", v).apply()
    var railY: Float get() = p.getFloat("railY", -1f); set(v) = p.edit().putFloat("railY", v).apply()
    var islandDock: Int get() = app.ada.movil.core.Dock.valid(p.getInt("islandDock", 1)); set(v) = p.edit().putInt("islandDock", v).apply()
    var islandX: Float get() = p.getFloat("islandX", 0.5f).coerceIn(0f, 1f); set(v) = p.edit().putFloat("islandX", v).apply()
    var islandAt: Float get() = p.getFloat("islandAt", 0.25f).coerceIn(0f, 1f); set(v) = p.edit().putFloat("islandAt", v).apply()
    /** Ya le ofreció sacar el aviso de «despierta». */
    var told: Boolean get() = p.getBoolean("told", false); set(v) = p.edit().putBoolean("told", v).apply()
    var islandSmall: Boolean get() = p.getBoolean("islandSmall", false); set(v) = p.edit().putBoolean("islandSmall", v).apply()
    var bubbleStays: Boolean
        get() = p.getBoolean("bubbleStays", false)
        set(v) = p.edit().putBoolean("bubbleStays", v).apply()
    /** La última vez la dejó chiquita. */
    var bubbleSmall: Boolean
        get() = p.getBoolean("bubbleSmall", false)
        set(v) = p.edit().putBoolean("bubbleSmall", v).apply()
    /** Mostrar lo que se va entendiendo mientras la persona habla. */
    var liveText: Boolean
        get() = p.getBoolean("liveText", true)
        set(v) = p.edit().putBoolean("liveText", v).apply()
    /** Dónde la dejó, como fracción de la pantalla. */
    fun bubbleAt(mode: String): Pair<Float, Float>? = p.getString("bubbleAt.$mode", null)?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 }?.let { it[0] to it[1] }
    fun bubbleAt(mode: String, x: Float, y: Float) = p.edit().putString("bubbleAt.$mode", "$x,$y").apply()
    fun bubbleHome() = p.edit().apply { listOf("small", "talk", "full").forEach { remove("bubbleAt.$it") } }.apply()

    /** Cuánto tarda su voz en volver por el micrófono, en muestras; -1 si todavía no se sabe. */
    var echoDelay: Int
        get() = p.getInt("echoDelay", -1)
        set(v) = p.edit().putInt("echoDelay", v).apply()
    /** Anotar los tiempos de cada pedido hablado. */
    var diagnose: Boolean
        get() = p.getBoolean("diagnose", false)
        set(v) = p.edit().putBoolean("diagnose", v).apply()
    /** La charla abierta. */
    var chat: String
        get() = p.getString("chat", "")!!
        set(v) = p.edit().putString("chat", v).apply()
    var followUp: Boolean
        get() = p.getBoolean("followUp", true)
        set(v) = p.edit().putBoolean("followUp", v).apply()
    /** Leer en voz alta también lo que se le pregunta escribiendo. */
    var readTyped: Boolean
        get() = p.getBoolean("readTyped", false)
        set(v) = p.edit().putBoolean("readTyped", v).apply()
    /** Contesta la IA gratis que viene respondiendo más rápido, y no la primera de la lista. */
    var fastest: Boolean
        get() = p.getBoolean("fastest", true)
        set(v) = p.edit().putBoolean("fastest", v).apply()
    /** El modelo elegido a mano, «ia|modelo»; vacío, que ADA elija. */
    var chosen: String
        get() = p.getString("chosen", "")!!
        set(v) = p.edit().putString("chosen", v).apply()
    var effort: Effort
        get() = Effort.entries.firstOrNull { it.name == p.getString("effort", null) } ?: Effort.FAST
        set(v) = p.edit().putString("effort", v.name).apply()
    /** «id=milisegundos=cuándo» de cada IA. */
    var speeds: List<String>
        get() = list("speeds")
        set(v) = list("speeds", v)
    /** Milisegundos entre que se entendió el pedido y sonó la voz. */
    var lastDelay: Long
        get() = p.getLong("lastDelay", 0)
        set(v) = p.edit().putLong("lastDelay", v).apply()
    /** Hasta dónde escucha: margen en decibeles, 0 todo. */
    var near: Float
        get() = p.getFloat("near", app.ada.movil.core.Near.NORMAL)
        set(v) = p.edit().putFloat("near", v).apply()
    /** Con qué fuerza le llega la voz de quien la llama. */
    var usualLevel: Float?
        get() = if (p.contains("usualLevel")) p.getFloat("usualLevel", 0f) else null
        set(v) = p.edit().apply { if (v == null) remove("usualLevel") else putFloat("usualLevel", v) }.apply()
    /** Contar en voz alta cada acción que hizo. */
    /** Sumarle fotos de ejemplo a las respuestas con enlaces, cuando el tema lo pide. */
    var examples: Boolean
        get() = p.getBoolean("examples", true)
        set(v) = p.edit().putBoolean("examples", v).apply()
    /** Cada vez que la llaman desde afuera de la app, empezar otra charla. */
    var freshCalls: Boolean
        get() = p.getBoolean("freshCalls", true)
        set(v) = p.edit().putBoolean("freshCalls", v).apply()
    var sayActions: Boolean
        get() = p.getBoolean("sayActions", false)
        set(v) = p.edit().putBoolean("sayActions", v).apply()
    /** Música, volumen, linterna y hora sin desbloquear el teléfono. */
    var whileLocked: Boolean
        get() = p.getBoolean("whileLocked", false)
        set(v) = p.edit().putBoolean("whileLocked", v).apply()
    var youtubeKey: String
        get() = secret("youtubeKey")
        set(v) = secret("youtubeKey", v)
    var found: List<String>
        get() = list("found")
        set(v) = list("found", v)
    var codeUrl: String
        get() = p.getString("codeUrl", "")!!
        set(v) = p.edit().putString("codeUrl", v.trim()).apply()
    var codeToken: String
        get() = secret("codeToken")
        set(v) = secret("codeToken", v)
    /** Apps que puede manejar sin volver a preguntar. */
    var trusted: List<String>
        get() = list("trusted")
        set(v) = list("trusted", v)
    /** Hasta la 2.1 Duet se llamaba Chamigo: lo que quedó guardado con ese nombre se muestra con el nuevo. */
    private fun duet(s: String) = s.replace(Regex("(?i)chamigo"), "Duet")
    var shortcuts: List<Pair<String, String>>
        get() = if (!p.contains("shortcuts")) SHORTCUTS else list("shortcuts").map { it.substringBefore('\n') to duet(it.substringAfter('\n')) }
        set(v) = list("shortcuts", v.map { it.first.replace('\n', ' ') + "\n" + it.second })
    var errands: List<Errand>
        get() = JSONArray(p.getString("errands", "[]")).let { a -> List(a.length()) { a.getJSONObject(it).run { Errand(getLong("at"), duet(getString("to")), getString("text"), getString("status"), optString("link")) } } }
        set(v) = p.edit().putString("errands", JSONArray(v.map { org.json.JSONObject().put("at", it.at).put("to", it.to).put("text", it.text).put("status", it.status).put("link", it.link) }).toString()).apply()
    // ---- Hábitos ----

    /** Cuándo cambiaron por última vez, para saber si vale la copia de la nube o la de acá. */
    var habitsAt: Long
        get() = p.getLong("habitsAt", 0)
        set(v) = p.edit().putLong("habitsAt", v).apply()
    /** Avisar los hábitos hablando, si es buen momento. */
    var habitVoice: Boolean
        get() = p.getBoolean("habitVoice", false)
        set(v) = p.edit().putBoolean("habitVoice", v).apply()
    /** Minuto del día del repaso, o -1. */
    var nightAt: Int
        get() = p.getInt("nightAt", 21 * 60 + 30)
        set(v) = p.edit().putInt("nightAt", v).apply()
    /** Hasta cuándo ya se dieron los avisos. */
    var tickAt: Long
        get() = p.getLong("tickAt", 0)
        set(v) = p.edit().putLong("tickAt", v).apply()
    /** Qué hábito muestra cada widget. */
    fun widget(id: Int): String = p.getString("widget$id", "")!!
    fun widget(id: Int, habit: String?) = p.edit().apply { if (habit == null) remove("widget$id") else putString("widget$id", habit) }.apply()

    // ---- Mi día, Duet y modos ----
    private class Yes(private val k: String, private val d: Boolean) { operator fun getValue(s: Store, x: Any?) = s.p.getBoolean(k, d); operator fun setValue(s: Store, x: Any?, v: Boolean) = s.p.edit().putBoolean(k, v).apply() }
    private class Num(private val k: String, private val d: Int) { operator fun getValue(s: Store, x: Any?) = s.p.getInt(k, d); operator fun setValue(s: Store, x: Any?, v: Int) = s.p.edit().putInt(k, v).apply() }
    private class Long1(private val k: String) { operator fun getValue(s: Store, x: Any?) = s.p.getLong(k, 0); operator fun setValue(s: Store, x: Any?, v: Long) = s.p.edit().putLong(k, v).apply() }
    private class Word(private val k: String) { operator fun getValue(s: Store, x: Any?): String = s.p.getString(k, "")!!; operator fun setValue(s: Store, x: Any?, v: String) = s.p.edit().putString(k, v).apply() }
    /** Horario de silencio: solo avisos, sin voz. En minutos del día. */
    var silent by Yes("silent", true); var silentFrom by Num("silentFrom", 23 * 60); var silentTo by Num("silentTo", 9 * 60)
    /** El resumen cuando termina el silencio. */
    var morning by Yes("morning", true)
    /** Decir en voz alta los recordatorios propios. */
    var reminderVoice by Yes("reminderVoice", true)
    /** Hasta cuándo ya sonaron los recordatorios. */
    var bellAt by Long1("bellAt")
    var calendar by Yes("calendar", false); /** Minutos antes de cada evento, o 0. */ var calendarBefore by Num("calendarBefore", 30)
    /** «Rosario, Santa Fe|lat|lon». */
    var city by Word("city"); /** El último pronóstico, con la ciudad y la hora, para dibujarlo sin conexión. */ var skyKept by Word("skyKept")
    /** La tarjeta fija en la pantalla de bloqueo. */ var lockCard by Yes("lockCard", false); /** Con los nombres de los hábitos y recordatorios a la vista de cualquiera. */ var lockNames by Yes("lockNames", false); /** El día en que la corrió a un costado: no vuelve hasta mañana. */ var lockAway by Long1("lockAway")
    var mode: app.ada.movil.core.Mode get() = app.ada.movil.core.Mode.of(p.getString("mode", "")!!); set(v) = p.edit().putString("mode", v.name).apply()
    /** Volumen de antes del modo, en porcentaje, o -1. */
    var modeVolume by Num("modeVolume", -1)
    /** Largo de las respuestas: -1 cortas, 0 lo justo, 1 con detalle. */
    var length by Num("length", 0)
    /** Tamaño de la letra, en porcentaje. */
    var letters by Num("letters", 100)
    /** Las últimas frases del saludo, para no repetirlas. */
    var hellos by Word("hellos")
    /** Los últimos saludos grandes, con «%» en lugar del nombre. */
    var greets by Word("greets")
    var toured by Yes("toured", false)
    /** Leer los avisos y dejar pedidos por la base compartida. */
    var duet by Yes("duet", true); /** La base que ya quedó a nombre de esta cuenta. */ var duetOwner by Word("duetOwner"); /** Ya se avisó que faltan las tablas. */ var duetWarned by Yes("duetWarned", false)
    /** Apps de las que puede contar los avisos. */
    var heardApps: List<String> get() = list("heardApps"); set(v) = list("heardApps", v)
    var healthOn by Yes("healthOn", false)

    // ---- Personalidad ----

    /** Va conociendo a la persona y ajustando cómo es. */
    var learns: Boolean
        get() = p.getBoolean("learns", true)
        set(v) = p.edit().putBoolean("learns", v).apply()
    var bond: String
        get() = p.getString("bond", "")!!
        set(v) = p.edit().putString("bond", v).putLong("bondTime", System.currentTimeMillis()).apply()
    var bondTime: Long
        get() = p.getLong("bondTime", 0)
        set(v) = p.edit().putLong("bondTime", v).apply()
    /** Hasta qué momento de la charla ya se tuvo en cuenta. */
    var bondUntil: Long
        get() = p.getLong("bondUntil", 0)
        set(v) = p.edit().putLong("bondUntil", v).apply()

    // ---- Equipos ----

    var deviceCode: String
        get() = secret("deviceCode")
        set(v) = secret("deviceCode", v)
    /** Hacer en los equipos lo que se pida, sin confirmar. */
    var devicesFree: Boolean
        get() = p.getBoolean("devicesFree", false)
        set(v) = p.edit().putBoolean("devicesFree", v).apply()
    /** Los otros equipos pueden usar algunas cosas de este teléfono. */
    var deviceOpen: Boolean
        get() = p.getBoolean("deviceOpen", false)
        set(v) = p.edit().putBoolean("deviceOpen", v).apply()
    val deviceId: String
        get() = p.getString("deviceId", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("deviceId", it).apply() }
    /** Nombres de los equipos vinculados, para que la IA sepa que existen. */
    var deviceNames: List<String>
        get() = list("deviceNames")
        set(v) = list("deviceNames", v)

    /** Charlar en vivo con Gemini: la voz va a Google. Apagado hasta que la persona lo acepte. */
    var live: Boolean
        get() = p.getBoolean("live", false)
        set(v) = p.edit().putBoolean("live", v).apply()
    var liveVoice: String
        get() = p.getString("liveVoice", null) ?: app.ada.movil.core.Live.VOICES[0].first
        set(v) = p.edit().putString("liveVoice", v).apply()
    /** Cuándo se intentó guardar por última vez lo que dice siempre igual, para no insistir. */
    var liveTried: Long
        get() = p.getLong("liveTried", 0)
        set(v) = p.edit().putLong("liveTried", v).apply()

    var cloudEars: Boolean
        get() = p.getBoolean("cloudEars", false)
        set(v) = p.edit().putBoolean("cloudEars", v).apply()

    // ---- Las IA que pueden contestar ----

    fun providerKey(id: String): String = secret(if (id == "claude") "claudeKey" else "key_$id")
    fun providerKey(id: String, v: String) = secret(if (id == "claude") "claudeKey" else "key_$id", v)
    /** El orden elegido; una IA nueva de una actualización se agrega al final. */
    var order: List<String>
        get() = Specs.all.map { it.id }.let { all -> list("order").filter { it in all }.let { it + (all - it.toSet()) } }
        set(v) = list("order", v)
    var off: Set<String>
        get() = list("off").toSet()
        set(v) = list("off", v.toList())
    var avoidTraining: Boolean
        get() = p.getBoolean("avoidTraining", false)
        set(v) = p.edit().putBoolean("avoidTraining", v).apply()
    /** Cloudflare pide, además de la clave, el número de cuenta. */
    var account: String
        get() = p.getString("account", "")!!
        set(v) = p.edit().putString("account", v.trim()).apply()
    var auddKey: String
        get() = secret("auddKey")
        set(v) = secret("auddKey", v)
    /** Dirección, clave y secreto de ACRCloud, uno por renglón. */
    var acrKey: String
        get() = secret("acrKey")
        set(v) = secret("acrKey", v)
    var searchKey: String
        get() = secret("searchKey")
        set(v) = secret("searchKey", v)
    var freeModels: List<String>
        get() = list("freeModels")
        set(v) = list("freeModels", v)
    var cooldowns: String
        get() = p.getString("cooldowns", "")!!
        set(v) = p.edit().putString("cooldowns", v).apply()
    var answering: String
        get() = p.getString("answering", "")!!
        set(v) = p.edit().putString("answering", v).apply()

    // ---- Copia en Supabase ----

    var cloudOn: Boolean
        get() = p.getBoolean("cloudOn", false)
        set(v) = p.edit().putBoolean("cloudOn", v).apply()
    var cloudUrl: String
        get() = p.getString("cloudUrl", "")!!
        set(v) = p.edit().putString("cloudUrl", v.trim()).apply()
    var cloudKey: String
        get() = p.getString("cloudKey", "")!!
        set(v) = p.edit().putString("cloudKey", v.trim()).apply()
    var cloudSession: String
        get() = secret("cloudSession")
        set(v) = secret("cloudSession", v)
    /** Ya se trajo lo que había en la nube: recién ahí se puede borrar algo de allá. */
    var cloudRestored: Boolean
        get() = p.getBoolean("cloudRestored", false)
        set(v) = p.edit().putBoolean("cloudRestored", v).apply()
    var cloudWipe: Boolean
        get() = p.getBoolean("cloudWipe", false)
        set(v) = p.edit().putBoolean("cloudWipe", v).apply()
    /** Charlas borradas acá que falta borrar allá; van con «=» adelante, porque la primera no tiene id. */
    var cloudGone: List<String>
        get() = list("cloudGone")
        set(v) = list("cloudGone", v)
    var cloudStatus: String
        get() = p.getString("cloudStatus", "")!!
        set(v) = p.edit().putString("cloudStatus", v).apply()

    private fun list(k: String): List<String> = JSONArray(p.getString(k, "[]")).let { a -> List(a.length()) { a.getString(it) } }
    private fun list(k: String, v: List<String>) = p.edit().putString(k, JSONArray(v).toString()).apply()

    var voiceKey: String
        get() = secret("voiceKey")
        set(v) = secret("voiceKey", v)

    /** Las otras apps conectadas y el correo, cifrado como las claves. */
    var apps: String get() = secret("apps"); set(v) = secret("apps", v)
    var appPending: String get() = secret("appPending"); set(v) = secret("appPending", v)
    var mail: String get() = secret("mail"); set(v) = secret("mail", v)

    var memories: List<String>
        get() = list("memories")
        set(v) = list("memories", v)

    /** Solo en la versión de prueba: servidor y audio de mentira, para ensayar sin claves ni micrófono. */
    private val testing = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
    val testServer: String? by lazy { if (!testing) null else File(context.filesDir, "servidor").takeIf { it.exists() }?.readText()?.trim() }
    /** Los puertos de un correo de mentira: leer y mandar. */
    val testMail: Pair<Int, Int>? get() = if (!testing) null else File(context.filesDir, "correo").takeIf { it.exists() }?.readText()?.trim()?.split(' ')?.let { it[0].toInt() to it[1].toInt() }
    fun testAudio(): ByteArray? = if (!testing) null else File(context.filesDir, "prueba.pcm").takeIf { it.exists() }?.let { f -> f.readBytes().also { f.delete() } }

    private val printFile = File(context.filesDir, "llamada.bin")
    // ---- El oído: lo que salió del test de transcripción ----
    /** Cuánto se estira el audio, en porcentaje. */
    var earPace by Num("earPace", 100)
    var earFixes: List<app.ada.movil.core.Ear.Fix> get() = list("earFixes").mapNotNull(app.ada.movil.core.Ear.Fix::read); set(v) = list("earFixes", v.map { it.line() })
    /** Cuántas palabras de cada cien entendió la última vez, y cuándo fue. */
    /** Sus palabras difíciles, separadas por coma. */
    var earWords by Word("earWords"); /** «dia» o «habitos»: lo último que miró. */ var dayTab: String get() = p.getString("dayTab", "dia")!!; set(v) = p.edit().putString("dayTab", v).apply()
    var earScore by Num("earScore", -1); var earAt by Long1("earAt")

    // ---- Widgets ----
    /** El dibujo que muestra el widget de pixel art si no se le eligió otro. */
    var artShown: String get() = p.getString("artShown", "latido")!!; set(v) = p.edit().putString("artShown", v).apply()
    /** En qué va cada widget que pasa de a uno: «cara|cuál». */
    fun step(id: Int): String = p.getString("step$id", "")!!
    fun step(id: Int, v: String?) = p.edit().apply { if (v == null) remove("step$id") else putString("step$id", v) }.apply()
    /** Los recordatorios de hoy que ya se marcaron, y lo último marcado desde un widget. */
    fun ready(day: Long): Set<String> = p.getString("ready", "")!!.split('|').let { if (it[0] == "$day") it.drop(1).toSet() else emptySet() }
    fun ready(day: Long, l: Set<String>) = p.edit().putString("ready", (listOf("$day") + l).joinToString("|")).apply()
    fun marked(day: Long): String = p.getString("marked", "")!!.let { if (it.startsWith("$day|")) it.substringAfter('|') else "" }
    fun marked(day: Long, key: String) = p.edit().putString("marked", "$day|$key").apply()

    fun loadPrint() = VoicePrint.load(printFile)
    fun savePrint(v: VoicePrint) = v.save(printFile)
    fun clearPrint() { printFile.delete() }

    private fun secret(k: String): String = runCatching {
        val raw = Base64.decode(p.getString(k, null) ?: return "", Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, master(), GCMParameterSpec(128, raw, 0, 12))
        c.doFinal(raw, 12, raw.size - 12).decodeToString()
    }.getOrDefault("")

    private fun secret(k: String, v: String) {
        if (v.isBlank()) { p.edit().remove(k).apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, master())
        p.edit().putString(k, Base64.encodeToString(c.iv + c.doFinal(v.trim().toByteArray()), Base64.NO_WRAP)).apply()
    }

    private fun master(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("ada", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder("ada", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
            generateKey()
        }
    }

    companion object {
        /** Los que terminan en espacio se dejan escritos para completar. */
        val SHORTCUTS = listOf("El clima" to "¿Qué tiempo hace hoy?", "Mi día" to "Duet, decime qué tengo hoy en la agenda", "Noticias" to "Contame las noticias más importantes de hoy",
            "Agendar" to "Duet, agendá ", "Linterna" to "Prendé la linterna", "Pausar música" to "Pausá la música", "Recordar algo" to "Acordate de que ", "Programar" to "Claude Code, ")
        val MODELS = listOf(
            "Opus 5.6 · la más capaz" to "claude-opus-5-6",
            "Sonnet 5.6 · equilibrada" to "claude-sonnet-5-6",
            "Haiku 5.5 · la más barata" to "claude-haiku-5-5",
        )
    }
}
