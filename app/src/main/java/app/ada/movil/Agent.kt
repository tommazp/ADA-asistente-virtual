package app.ada.movil

import android.content.Context
import android.os.Build
import android.util.Log
import app.ada.movil.core.Outcome
import org.json.JSONObject

/** Deja que los otros equipos vinculados le pidan cosas sencillas a este teléfono. Solo si la persona lo activó. */
class Agent(private val c: Context, private val store: Store, private val mind: Mind) {
    @Volatile private var thread: Thread? = null

    @Synchronized fun check() {
        val want = store.deviceOpen && store.deviceCode.isNotEmpty() && mind.sync.signedIn()
        if (!want) { stop(); return }
        if (thread?.isAlive == true) return
        thread = Thread({ loop() }, "ada-equipos").apply { isDaemon = true; start() }
    }
    @Synchronized fun stop() { thread?.interrupt(); thread = null }

    private fun loop() {
        val me = Thread.currentThread(); val id = store.deviceId; var beat = 0L; var busy = 0L; var bad = 0
        while (thread === me && !me.isInterrupted) try {
            if (!mind.sync.signedIn() || !store.deviceOpen) return
            val now = System.currentTimeMillis()
            if (beat == 0L) { mind.remote.announce(id, name(), "Android ${Build.VERSION.RELEASE}", "telefono", ALLOWED); beat = now }
            else if (now - beat > 30_000) { beat = now; 
                // La quitaron de la lista desde otro equipo: no vuelve sola.
                if (!mind.sync.cloud().beat(id)) { store.deviceOpen = false; return } }
            if (mind.remote.serve(id, ::act) > 0) busy = System.currentTimeMillis()
            bad = 0; val quiet = System.currentTimeMillis() - busy
            Thread.sleep(if (quiet < 60_000) 700 else 4000)
        } catch (e: InterruptedException) { return } catch (e: Exception) { Log.w("ADA", "equipos: ${e.message}"); try { Thread.sleep(minOf(60_000L, 3000L shl minOf(bad++, 5))) } catch (x: InterruptedException) { return } }
    }

    private fun act(action: String, d: JSONObject): Outcome {
        val v = d.optString("dato").trim(); val p = mind.phone
        if (action !in ALLOWED) return Outcome(false, "Este teléfono no acepta eso.")
        return Outcome(true, when (action) {
            "estado" -> p.run("estado_del_telefono", JSONObject())
            "abrir" -> if (v.startsWith("https://")) p.run("abrir_enlace", JSONObject().put("url", v)) else p.run("abrir_app", JSONObject().put("nombre", v))
            "musica" -> p.run("musica", JSONObject().put("accion", when (v) { "siguiente", "anterior" -> v; "seguir" -> "reproducir"; else -> "pausar" }))
            "volumen" -> { val now = Regex("Volumen (\\d+)").find(p.run("estado_del_telefono", JSONObject()))!!.groupValues[1].toInt()
                p.run("volumen", JSONObject().put("porcentaje", (when (v) { "subir" -> now + 15; "bajar" -> now - 15; "silenciar" -> 0; else -> v.toIntOrNull() ?: throw IllegalArgumentException("Volumen de 0 a 100.") }).coerceIn(0, 100))) }
            else -> { val h = android.os.Handler(android.os.Looper.getMainLooper()); h.post { c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("ADA", v)) }; "Copiado." }
        })
    }

    companion object {
        val ALLOWED = setOf("estado", "abrir", "musica", "volumen", "copiar")
        fun name() = Build.MODEL.ifBlank { "Teléfono" }
    }
}
