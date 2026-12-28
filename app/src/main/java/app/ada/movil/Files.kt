package app.ada.movil

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import app.ada.movil.core.Attach
import app.ada.movil.core.Docs
import app.ada.movil.core.Make
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Los archivos de la charla: los que manda la persona y los que arma ADA. Quedan adentro de la app. */
class Files(private val c: Context, private val photos: Photos) {
    private val dir = File(c.filesDir, "archivos").apply { mkdirs() }

    /** Trae uno de otra app. Devuelve lo que hay que adjuntar: una imagen, un archivo, o un PDF escaneado con sus páginas. */
    fun add(u: Uri): List<String> {
        val r = c.contentResolver; val type = runCatching { r.getType(u) }.getOrNull().orEmpty()
        val name = runCatching { r.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: ("archivo" + (MimeTypeMap.getSingleton().getExtensionFromMimeType(type)?.let { ".$it" } ?: ""))
        val b = r.openInputStream(u)!!.use { s -> val o = ByteArrayOutputStream(); val k = ByteArray(65536); while (true) { val n = s.read(k); if (n < 0) break; o.write(k, 0, n); if (o.size() > MAX) throw IllegalArgumentException("$name pasa de ${MAX / 1_048_576} MB.") }; o.toByteArray() }
        return add(name, type, b)
    }

    fun add(name: String, type: String, b: ByteArray): List<String> {
        if (type.startsWith("image/") && "svg" !in type || Make.ext(name) in PICS || picture(b)) photos.add(b, name)?.let { return listOf(it) }
        val id = UUID.randomUUID().toString().take(8); val f = File(dir, "$id/${clean(name)}"); f.parentFile!!.mkdirs(); f.writeBytes(b)
        val d = Docs.read(name, type, b); File(dir, "$id.txt").writeText(d.about + "\n" + d.text)
        val scanned = if (d.text.isBlank() && d.about.startsWith("PDF")) pages(f) else emptyList()
        return listOf(Attach.ref(id, f.name)) + scanned
    }

    /** Un PDF que es puras fotos se mira en vez de leerse. */
    private fun pages(f: File): List<String> = runCatching { ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { r -> (0 until minOf(r.pageCount, Photos.MAX)).mapNotNull { i -> r.openPage(i).use { p ->
        val k = 1400f / maxOf(p.width, p.height); val b = Bitmap.createBitmap((p.width * k).toInt().coerceAtLeast(1), (p.height * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE)
        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 88, o); photos.add(o.toByteArray(), "Página ${i + 1} de ${f.name}") } } } } }.getOrDefault(emptyList())

    fun file(ref: String): File? = Attach.id(ref).takeIf { ID.matches(it) }?.let { File(dir, it).listFiles()?.firstOrNull() }
    fun about(ref: String): String = side(ref)?.readText()?.substringBefore('\n') ?: "ya no está"
    fun text(ref: String): String = side(ref)?.readText()?.substringAfter('\n').orEmpty()
    private fun side(ref: String) = Attach.id(ref).takeIf { ID.matches(it) }?.let { File(dir, "$it.txt") }?.takeIf { it.exists() }
    fun uri(ref: String): Uri = Uri.parse("content://${c.packageName}.fotos/archivos/${Attach.id(ref)}/" + Uri.encode(file(ref)?.name ?: "archivo"))
    /** El que tiene ese id o ese nombre. */
    fun find(wanted: String): String? {
        val w = wanted.trim().trim('«', '»', '"'); val all = dir.listFiles().orEmpty().filter { it.isDirectory }.sortedByDescending { it.lastModified() }.mapNotNull { d -> d.listFiles()?.firstOrNull()?.let { Attach.ref(d.name, it.name) } }
        return all.firstOrNull { Attach.id(it) == w } ?: all.firstOrNull { Attach.name(it).equals(w, true) } ?: all.firstOrNull { w.length > 2 && w.lowercase() in Attach.name(it).lowercase() }
    }

    /** El mensaje con lo que dicen los archivos, como le llega a la IA. */
    fun join(said: String, refs: List<String>): String { val l = refs.filter(Attach::isFile); return if (l.isEmpty()) said else Attach.join(said, l.map { r -> Triple(r, about(r), text(r).ifBlank { "[No tiene texto que se pueda leer.]" }) }) }

    fun clean(keep: Set<String>, age: Long = 24 * 3_600_000L) { val ids = keep.filter(Attach::isFile).map(Attach::id); val now = System.currentTimeMillis(); dir.listFiles()?.forEach { f -> if (f.name.removeSuffix(".txt") !in ids && now - f.lastModified() >= age) f.deleteRecursively() } }

    /** Deja una copia en Descargas › ADA y devuelve con qué nombre quedó. */
    fun save(name: String, b: ByteArray, type: String = mime(name)): String {
        val n = clean(name)
        if (Build.VERSION.SDK_INT >= 29) {
            val r = c.contentResolver
            val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, n); put(MediaStore.Downloads.MIME_TYPE, type.ifBlank { "application/octet-stream" }); put(MediaStore.Downloads.RELATIVE_PATH, "Download/ADA") }) ?: throw IllegalArgumentException("No pude guardar $n.")
            r.openOutputStream(u)!!.use { it.write(b) }
        } else File(c.getExternalFilesDir(null), n).writeBytes(b)
        return n
    }

    companion object {
        const val MAX = 40_000_000
        private val PICS = listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp")
        /** Hay apps que comparten una foto sin decir que lo es: se la reconoce por cómo empieza. */
        private fun picture(b: ByteArray): Boolean { fun at(i: Int, s: String) = b.size > i + s.length && s.indices.all { b[i + it] == s[it].code.toByte() }
            return at(1, "PNG") || at(0, "GIF8") || at(0, "RIFF") && at(8, "WEBP") || b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte() }
        private val ID = Regex("[0-9a-f]{8}")
        fun clean(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trimStart('.').takeLast(120).ifBlank { "archivo" }
        fun mime(name: String): String = when (val e = Make.ext(name)) { "md" -> "text/markdown"; "csv" -> "text/csv"; "json" -> "application/json"; "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"; "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: "application/octet-stream" }
    }
}
