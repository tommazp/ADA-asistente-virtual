package app.ada.movil

import android.app.KeyguardManager
import android.content.*
import android.net.Uri
import android.provider.Settings
import app.ada.movil.core.Routine
import app.ada.movil.core.Screens
import app.ada.movil.core.To

/** Un encargo, para la pantalla de Actividad. */
class Errand(val at: Long, val to: String, val text: String, val status: String, val link: String = "")

/** Lleva los pedidos a Duet, a Claude y a Claude Code. */
class Courier(private val c: Context, private val store: Store) {
    class Sent(val said: String, val ok: Boolean, val link: String = "")
    /** Salió por pantalla: conviene quedarse mirando si contesta. */
    @Volatile var onSent: (To, String, Set<String>) -> Unit = { _, _, _ -> }
    @Volatile private var round = 0
    /** Deja lo que esté haciendo. */
    fun cancel() { round++ }

    @Synchronized fun send(to: To, text: String): Sent {
        // A Duet nunca se le toca nada: o va por el puente, con el sí de la persona, o queda escrito para que ella toque Enviar.
        val r = if (to == To.CODE && store.codeUrl.isNotEmpty() && store.codeToken.isNotEmpty()) {
            val link = Routine.fire(store.codeUrl, store.codeToken, text)
            Sent("Listo, Claude Code ya está trabajando en eso.", true, link)
        } else byApp(to, text)
        store.errands = (store.errands + Errand(System.currentTimeMillis(), to.label, text, if (r.ok) "Enviado" else "Falta un toque tuyo", r.link)).takeLast(60)
        State.update { copy(errands = store.errands) }
        return r
    }

    private fun byApp(to: To, text: String): Sent {
        val pm = c.packageManager; val home = pm.getLaunchIntentForPackage(to.pkg) ?: throw IllegalArgumentException("La app de ${if (to == To.DUET) "Duet" else "Claude"} no está instalada en este teléfono.")
        if (c.getSystemService(KeyguardManager::class.java).isKeyguardLocked) throw IllegalArgumentException("El teléfono está bloqueado. Desbloquealo y pedímelo de nuevo.")
        val hands = Hands.instance.takeIf { to != To.DUET }
        if (hands == null && !MainActivity.visible && !Settings.canDrawOverlays(c)) throw IllegalArgumentException("Para abrir ${to.label} me falta un permiso. Activá «Aparecer encima» en Ajustes.")
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(to.pkg).putExtra(Intent.EXTRA_TEXT, text)
        val open = when (to) {
            To.CODE -> Intent(Intent.ACTION_VIEW, Uri.parse("claude://code/new?q=" + Uri.encode(text)))
            To.CLAUDE -> Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/new?q=" + Uri.encode(text))).setPackage(to.pkg)
            To.DUET -> share
        }
        val i = listOf(open, share, home).first { it === home || it.resolveActivity(pm) != null }
        val before = HashSet<String>(); val mine = ++round
        (hands ?: c).startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (hands == null) {
            if (i === home) c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pedido", text))
            return Sent("Te dejé el pedido ${if (i === home) "copiado para pegarlo" else "escrito"} en ${to.label}. Falta que toques enviar.${if (Hands.included(c) && to != To.DUET) " Si activás «Manejar otras apps» en Ajustes, lo mando yo sola." else ""}", false)
        }
        // Lo que ya estaba en la charla no es la respuesta.
        val until = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < until && mine == round) { Thread.sleep(150); val v = hands.look() ?: continue; if (v.pkg == to.pkg && Screens.input(v.items) != null) { v.items.forEach { before += it.label.trim() }; break } }
        val problem = hands.send(to.pkg, text) { mine != round } ?: run { onSent(to, text, before); return Sent("Listo, ya se lo mandé a ${to.label}.", true) }
        if (mine != round) throw IllegalArgumentException("Lo dejé ahí, no lo mandé.")
        return Sent("Abrí ${to.label} pero no lo pude mandar sola: $problem.", false)
    }

    /** Contesta desde la notificación de Duet lo que la persona ya confirmó. false si no se puede. */
    fun answer(text: String): Boolean { if (!Notices.reply(c, text)) return false
        store.errands = (store.errands + Errand(System.currentTimeMillis(), To.DUET.label, text, "Mandado")).takeLast(60); State.update { copy(errands = store.errands) }; return true }

    /** Se queda mirando la charla hasta que aparece una respuesta entera. null si no llegó o la persona se fue de la app. */
    fun watch(to: To, sent: String, before: Set<String>, patience: Long = 45_000): Pair<String, Boolean>? {
        val end = System.currentTimeMillis() + patience; var last = ""; var since = 0L; var gone = 0; val mine = round
        while (System.currentTimeMillis() < end && mine == round) {
            Thread.sleep(500)
            val v = Hands.instance?.look() ?: return null
            if (v.pkg != to.pkg) { if (++gone > 4) return null; continue }
            gone = 0
            val text = Screens.fresh(before, v.items, sent).joinToString(" ")
            if (text != last || Screens.busy(v.items)) { last = text; since = System.currentTimeMillis(); continue }
            if (text.isNotEmpty() && System.currentTimeMillis() - since > 2200) return text to (Screens.decision(v.items, true) != null)
        }
        return null
    }
}
