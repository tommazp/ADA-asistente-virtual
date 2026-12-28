package app.ada.movil

import android.util.Log
import app.ada.movil.core.llm.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Mantiene en el Supabase de la persona una copia de la charla y la memoria. El teléfono manda: sin conexión todo sigue igual. */
class Sync(private val store: Store, private val db: HistoryDb, private val pool: ScheduledExecutorService, private val book: () -> Book, private val restored: () -> Unit) {
    fun cloud() = Cloud(store.testServer?.let { "$it/supabase" } ?: store.cloudUrl, store.cloudKey, { Session.parse(store.cloudSession) }, { store.cloudSession = it?.json() ?: "" })
    fun signedIn() = store.cloudSession.isNotEmpty()

    /** Entra o crea la cuenta y trae lo guardado. Devuelve qué pasó. Se llama fuera del hilo de la pantalla. */
    fun login(email: String, password: String, create: Boolean): String = try {
        if (create && !cloud().signUp(email, password)) "Te llega un correo para confirmar la cuenta. Abrilo y después tocá Entrar."
        else {
            if (!create) cloud().signIn(email, password)
            waitUntil = 0; store.cloudRestored = false; db.uploadAgain(); run(); store.cloudStatus
        }
    } catch (e: CloudError) { e.message!! }

    fun logout() { store.cloudSession = ""; store.cloudRestored = false; store.cloudStatus = "" }

    fun needsTables(m: String? = store.cloudStatus) = "schema.sql" in m.orEmpty()
    /** Ya corrió el SQL, o quiere probar: no espera más. */
    fun retry() { waitUntil = 0; soon() }

    /** Lo último que falló, para anotarlo una sola vez, y hasta cuándo no insistir si faltan las tablas. */
    @Volatile private var told: String? = null
    @Volatile private var waitUntil = 0L
    fun soon() { if (System.currentTimeMillis() < waitUntil) return; if (store.cloudOn && signedIn()) pool.schedule({ run() }, 2, TimeUnit.SECONDS) }

    @Synchronized private fun run() {
        if (!store.cloudOn || !signedIn()) return
        store.cloudStatus = try {
            val c = cloud()
            if (store.cloudWipe) { c.wipe(); store.cloudWipe = false; store.cloudGone = emptyList() }
            store.cloudGone.forEach { c.drop(it.removePrefix("=")); store.cloudGone = store.cloudGone - it }
            if (!store.cloudRestored) {
                db.insert(c.pull(), true)
                c.summaries().forEach { if (it.until > (db.summary(it.chat)?.until ?: 0)) db.summarize(it, true) }
                store.memories = (c.memories() + store.memories).distinct().takeLast(80)
                store.cloudRestored = true; restored()
            }
            while (true) { val l = db.toUpload(200); if (l.isEmpty()) break; c.push(l); db.uploaded(l.map { it.id }) }
            db.summariesToUpload().forEach { c.summary(it); db.summaryUploaded(it) }
            c.memories(store.memories)
            // Va al final: a quien tiene las tablas de antes le falta esta, y lo demás igual se guarda.
            val far = c.bond(); val mine = store.bondTime
            if (far != null && far.second > mine) { store.bond = far.first; store.bondTime = far.second } else if (mine > (far?.second ?: 0)) c.bond(store.bond, mine)
            val kept = c.habits(); val here = store.habitsAt
            if (kept != null && kept.second > here) book().restore(kept.first, kept.second) else if (here > (kept?.second ?: 0)) c.habits(book().habits.json(), here)
            "Copia al día: ${SimpleDateFormat("d/M HH:mm", Locale("es", "AR")).format(Date())}."
        } catch (e: CloudError) { Log.w("ADA", "copia: ${e.message}"); if (e.message != told && e.message != store.cloudStatus) Report.note(app.ada.movil.core.Faults.COPY, e.message!!); told = e.message; if (needsTables(e.message)) waitUntil = System.currentTimeMillis() + 6 * 3_600_000L; e.message!! } catch (e: Exception) { Log.w("ADA", "copia", e); Report.note(app.ada.movil.core.Faults.COPY, "No se pudo guardar la copia", e); "No pude guardar la copia. Pruebo de nuevo más tarde." }
    }
}
