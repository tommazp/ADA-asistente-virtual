package app.ada.movil

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.ada.movil.core.Titles
import app.ada.movil.core.llm.ChatStore
import app.ada.movil.core.llm.Msg
import app.ada.movil.core.llm.Summary
import org.json.JSONArray

/** Una charla de la barra lateral. La primera de todas tiene el id vacío. */
class Chat(val id: String, val title: String, val at: Long, val pinned: Boolean = false)

/** Las charlas, guardadas en el teléfono. Cada una tiene su contexto y su resumen; lo resumido no se borra: solo deja de enviarse. */
class HistoryDb(c: Context) : SQLiteOpenHelper(c, "charla.db", null, 5), ChatStore {
    private var recent: List<Msg>? = null
    private var sum: Summary? = null
    /** La charla abierta: lo que se lee y se agrega es de esta. */
    @get:Synchronized var chat = ""
        @Synchronized set(v) { if (field != v) { field = v; recent = null; sum = null } }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("create table mensajes (id text primary key, at integer not null, role text not null, text text not null, calls text, call_id text, failed integer not null default 0, provider text, subido integer not null default 0, fotos text, charla text not null default '', dicho text, marca text not null default '')")
        db.execSQL("create index por_fecha on mensajes (at)")
        three(db)
    }
    private fun three(db: SQLiteDatabase) {
        db.execSQL("create index por_charla on mensajes (charla, at)")
        db.execSQL("create table charlas (id text primary key, titulo text not null, creada integer not null, usada integer not null, fijada integer not null default 0)")
        db.execSQL("create table resumenes (charla text primary key, texto text not null, hasta integer not null, subido integer not null default 0)")
    }
    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        if (from < 5) db.execSQL("alter table mensajes add column marca text not null default ''")
        if (from in 3..4) db.execSQL("alter table charlas add column fijada integer not null default 0")
        if (from < 4) db.execSQL("alter table mensajes add column dicho text")
        if (from < 2) db.execSQL("alter table mensajes add column fotos text")
        if (from < 3) {
            db.execSQL("alter table mensajes add column charla text not null default ''"); three(db)
            db.execSQL("insert into resumenes select '', texto, hasta, subido from resumen"); db.execSQL("drop table resumen")
            db.execSQL("insert into charlas select '', 'Charla de siempre', min(at), max(at) from mensajes having count(*) > 0")
        }
    }

    @Synchronized override fun messages(): List<Msg> = recent ?: query("where charla = ? and at > cast(? as integer) order by at", chat, (summary()?.until ?: 0).toString(), heard = true).also { recent = it }
    /** La cortaron en su última respuesta de [id]: a la IA le llega solo lo que se oyó; en la pantalla queda entero. null si al final lo dijo todo. */
    @Synchronized fun cut(id: String, said: String?) { writableDatabase.execSQL("update mensajes set dicho = ? where id = (select id from mensajes where charla = ? and role = 'assistant' and text <> '' order by at desc limit 1)", arrayOf<Any?>(said, id)); recent = null }

    /** Le suma imágenes a lo último que contestó en [id]. */
    @Synchronized fun lastAnswer(id: String): String? = readableDatabase.rawQuery("select id from mensajes where charla = ? and role = 'assistant' and text <> '' order by at desc limit 1", arrayOf(id)).use { if (it.moveToFirst()) it.getString(0) else null }
    @Synchronized fun illustrate(message: String, images: List<String>) { writableDatabase.execSQL("update mensajes set fotos = ? where id = ?", arrayOf(images.joinToString("\n"), message)); recent = null }

    @Synchronized override fun add(list: List<Msg>) = insert(list.map { it.copy(chat = chat) }, false)

    @Synchronized fun insert(list: List<Msg>, uploaded: Boolean) {
        val db = writableDatabase; db.beginTransaction()
        try {
            list.forEach { m -> db.insertWithOnConflict("mensajes", null, ContentValues().apply {
                put("id", m.id); put("at", m.at); put("role", m.role); put("text", m.text); put("call_id", m.callId); put("failed", if (m.failed) 1 else 0); put("provider", m.provider); put("subido", if (uploaded) 1 else 0); put("charla", m.chat)
                if (m.calls.isNotEmpty()) put("calls", Msg.callsToJson(m.calls).toString())
                if (m.images.isNotEmpty()) put("fotos", m.images.joinToString("\n"))
            }, SQLiteDatabase.CONFLICT_IGNORE) }
            list.groupBy { it.chat }.forEach { (id, l) ->
                val title = Titles.of(l.firstOrNull { it.role == "user" }?.text.orEmpty())
                db.insertWithOnConflict("charlas", null, ContentValues().apply { put("id", id); put("titulo", title); put("creada", l.first().at); put("usada", l.last().at) }, SQLiteDatabase.CONFLICT_IGNORE)
                if (title != Titles.EMPTY) db.execSQL("update charlas set titulo = ? where id = ? and titulo = ?", arrayOf(title, id, Titles.EMPTY))
                db.execSQL("update charlas set usada = max(usada, ?) where id = ?", arrayOf<Any>(l.last().at, id))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        recent = null
    }

    // ---- Charlas ----

    @Synchronized fun chats(): List<Chat> = readableDatabase.rawQuery("select id, titulo, usada, fijada from charlas order by fijada desc, usada desc", null).use { c -> List(c.count) { c.moveToPosition(it); Chat(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3) == 1) } }
    @Synchronized fun rename(id: String, title: String) = writableDatabase.execSQL("update charlas set titulo = ? where id = ?", arrayOf(title, id))
    @Synchronized fun pin(id: String, on: Boolean) = writableDatabase.execSQL("update charlas set fijada = ? where id = ?", arrayOf<Any>(if (on) 1 else 0, id))
    /** Reacciones y guardados: se anotan en el último mensaje de esta charla que dice eso. */
    @Synchronized fun mark(text: String, mark: String) = writableDatabase.execSQL("update mensajes set marca = ? where id = (select id from mensajes where charla = ? and text = ? order by at desc limit 1)", arrayOf(mark, chat, text))
    @Synchronized fun marks(): Map<String, String> = readableDatabase.rawQuery("select id, marca from mensajes where marca <> ''", null).use { c -> HashMap<String, String>().apply { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }
    @Synchronized fun kept(): List<Msg> = query("where marca like '%★%' order by at desc limit 200")
    @Synchronized fun remove(id: String) { val a = arrayOf(id); writableDatabase.run { delete("mensajes", "charla = ?", a); delete("resumenes", "charla = ?", a); delete("charlas", "id = ?", a) }; recent = null; sum = null }
    /** Todo lo dicho en una charla, para leerla, exportarla o retomarla desde otra. */
    @Synchronized fun of(id: String, n: Int = 100_000): List<Msg> = query("where charla = ? and role in ('user','assistant') and (text <> '' or fotos is not null) order by at desc limit cast(? as integer)", id, n.toString()).reversed()

    // ---- Resúmenes ----

    @Synchronized override fun summary(): Summary? = sum ?: summary(chat).also { sum = it }
    @Synchronized fun summary(id: String): Summary? = readableDatabase.rawQuery("select texto, hasta from resumenes where charla = ?", arrayOf(id)).use { if (it.moveToFirst()) Summary(it.getString(0), it.getLong(1), id) else null }
    /** Si mientras se resumía se cambió de charla, el resumen va igual a la suya. */
    @Synchronized override fun summarize(s: Summary) = summarize(Summary(s.text, s.until, readableDatabase.rawQuery("select charla from mensajes where at = ${s.until}", null).use { if (it.moveToFirst()) it.getString(0) else chat }), false)
    @Synchronized fun summarize(s: Summary, uploaded: Boolean) {
        writableDatabase.insertWithOnConflict("resumenes", null, ContentValues().apply { put("charla", s.chat); put("texto", s.text); put("hasta", s.until); put("subido", if (uploaded) 1 else 0) }, SQLiteDatabase.CONFLICT_REPLACE)
        sum = null; recent = null
    }

    /** Lo último que se dijeron, para mostrarlo al abrir la charla. */
    fun shown(n: Int): List<Msg> = of(chat, n)

    // ---- Copia ----

    @Synchronized fun toUpload(n: Int): List<Msg> = query("where subido = 0 order by at limit cast(? as integer)", n.toString())
    @Synchronized fun uploaded(ids: List<String>) { ids.forEach { writableDatabase.execSQL("update mensajes set subido = 1 where id = ?", arrayOf(it)) } }
    @Synchronized fun summariesToUpload(): List<Summary> = readableDatabase.rawQuery("select texto, hasta, charla from resumenes where subido = 0", null).use { c -> List(c.count) { c.moveToPosition(it); Summary(c.getString(0), c.getLong(1), c.getString(2)) } }
    @Synchronized fun summaryUploaded(s: Summary) = writableDatabase.execSQL("update resumenes set subido = 1 where charla = ? and hasta = ?", arrayOf<Any>(s.chat, s.until))
    /** Al cambiar de cuenta o de proyecto hay que volver a subir todo. */
    @Synchronized fun uploadAgain() { writableDatabase.execSQL("update mensajes set subido = 0"); writableDatabase.execSQL("update resumenes set subido = 0") }
    @Synchronized fun clear() { writableDatabase.run { delete("mensajes", null, null); delete("resumenes", null, null); delete("charlas", null, null) }; recent = null; sum = null }

    /** Lo que se dijeron después de [at], en cualquier charla. */
    @Synchronized fun since(at: Long, n: Int): List<Msg> = query("where at > cast(? as integer) and role in ('user','assistant') and text <> '' order by at desc limit cast(? as integer)", at.toString(), n.toString()).reversed()
    /** Busca palabras sueltas en todas las charlas, sin importar tildes ni mayúsculas. */
    fun find(q: String, n: Int = 60): List<Msg> { val w = app.ada.movil.core.Wake.plain(q).split(' ').filter { it.isNotBlank() }; return if (w.isEmpty()) emptyList() else everything().filter { m -> app.ada.movil.core.Wake.plain(m.text).let { t -> w.all { it in t } } }.take(n) }
    /** Lo último de todas las charlas, para buscar. */
    @Synchronized fun everything(n: Int = 6000): List<Msg> = query("where role in ('user','assistant') and text <> '' order by at desc limit cast(? as integer)", n.toString())
    @Synchronized fun photos(): Set<String> = readableDatabase.rawQuery("select fotos from mensajes where fotos is not null", null).use { c -> HashSet<String>().apply { while (c.moveToNext()) addAll(c.getString(0).split('\n')) } }

    private fun query(end: String, vararg args: String, heard: Boolean = false): List<Msg> = readableDatabase.rawQuery("select id, at, role, text, calls, call_id, failed, provider, fotos, charla, dicho from mensajes $end", args).use { c -> List(c.count) { c.moveToPosition(it); row(c, heard) } }
    private fun row(c: Cursor, heard: Boolean) = Msg(c.getString(2), (if (heard) c.getString(10) else null) ?: c.getString(3), c.getLong(1), Msg.callsFromJson(c.getString(4)?.let(::JSONArray)), c.getString(5), c.getInt(6) == 1, c.getString(7), c.getString(0), images = c.getString(8)?.split('\n').orEmpty(), chat = c.getString(9))
}
