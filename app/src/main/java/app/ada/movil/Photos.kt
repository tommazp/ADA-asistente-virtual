package app.ada.movil

import android.content.*
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Las imágenes de la charla. Quedan adentro de la app, achicadas; no van a la copia en la nube. */
class Photos(private val c: Context) {
    private val dir = File(c.filesDir, "fotos").apply { mkdirs() }

    fun add(u: Uri): String? = runCatching { c.contentResolver.openInputStream(u)!!.use { s -> val o = ByteArrayOutputStream(); val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n); check(o.size() <= 40_000_000) }; o.toByteArray() } }.getOrNull()?.let { add(it) }

    /** Achica, endereza y guarda. null si no es una imagen. */
    fun add(raw: ByteArray, about: String = "", page: String = "", side: Int = SIDE, quality: Int = 84): String? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) null else {
            o.inJustDecodeBounds = false; o.inSampleSize = 1; while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2
            var b = BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
            if (b == null) null else {
                val turn = runCatching { when (ExifInterface(ByteArrayInputStream(raw)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f } }.getOrDefault(0f)
                val k = minOf(1f, side / maxOf(b.width, b.height).toFloat())
                if (k < 1f || turn != 0f) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(k, k); postRotate(turn) }, true)
                // Lo transparente, en blanco: el JPEG lo dejaría negro.
                if (b.hasAlpha()) b = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { Canvas(it).run { drawColor(Color.WHITE); drawBitmap(b, 0f, 0f, null) } }
                val name = UUID.randomUUID().toString() + ".jpg"; val f = File(dir, "$name.tmp")
                f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }; f.renameTo(File(dir, name))
                if (about.isNotEmpty() || page.isNotEmpty()) File(dir, "$name.txt").writeText(page + "\n" + about)
                name
            }
        }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }

    fun file(name: String): File? = if (NAME.matches(name)) File(dir, name).takeIf { it.exists() } else null
    fun base64(name: String): String? = file(name)?.let { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }
    /** Página de origen y descripción. */
    fun origin(name: String): Pair<String, String> = file(name)?.let { File(it.path + ".txt") }?.takeIf { it.exists() }?.readText()?.let { it.substringBefore('\n') to it.substringAfter('\n') } ?: ("" to "")
    fun uri(name: String): Uri = Uri.parse("content://${c.packageName}.fotos/fotos/$name")

    fun bitmap(name: String, side: Int): Bitmap? {
        val k = "$name|$side"; cache.get(k)?.let { return it }
        val f = file(name) ?: return null; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        o.inJustDecodeBounds = false; o.inSampleSize = 1; while (minOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2
        return BitmapFactory.decodeFile(f.path, o)?.also { cache.put(k, it) }
    }

    /** Las capturas de la pantalla duran un día, aunque la charla siga guardada. */
    fun forgetScreens(age: Long = 24 * 3_600_000L) { val now = System.currentTimeMillis(); dir.listFiles { f -> f.name.endsWith(".txt") && now - f.lastModified() >= age }?.forEach { t -> if (runCatching { t.readText() }.getOrNull() == "\n$SCREEN") { File(t.path.removeSuffix(".txt")).delete(); t.delete() } } }

    /** Borra las que ya no están en ninguna charla. Las recién agregadas se dejan: pueden estar por mandarse. */
    fun clean(keep: Set<String>, age: Long = 24 * 3_600_000L) { val now = System.currentTimeMillis(); dir.listFiles()?.forEach { f -> if (f.name.removeSuffix(".txt").removeSuffix(".tmp") !in keep && now - f.lastModified() >= age) f.delete() } }

    /** Dónde deja la foto la cámara. */
    fun shot(): Uri { File(c.cacheDir, "camara").mkdirs(); File(c.cacheDir, "camara/foto.jpg").delete(); return Uri.parse("content://${c.packageName}.fotos/camara/foto.jpg") }

    companion object { const val SIDE = 1280; const val SCREEN = "La pantalla del teléfono"; const val MAX = 4; private val NAME = Regex("[0-9a-f-]{36}\\.jpg"); private val cache = object : LruCache<String, Bitmap>(24_000_000) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount } }
}

/** Le presta a la cámara y al menú de compartir un solo archivo por vez, con permiso explícito. */
class PhotoProvider : ContentProvider() {
    override fun onCreate() = true
    private fun file(u: Uri): File? { val p = u.pathSegments; return if (p == listOf("camara", "foto.jpg")) File(context!!.cacheDir, "camara/foto.jpg") else if (p.size == 2 && p[0] == "fotos") Photos(context!!).file(p[1]) else if (p.size == 3 && p[0] == "archivos") Files(context!!, Photos(context!!)).file("archivo:${p[1]}|")?.takeIf { it.name == p[2] } else null }
    override fun openFile(u: Uri, mode: String): ParcelFileDescriptor? {
        val f = file(u) ?: throw java.io.FileNotFoundException(); if (mode != "r" && u.pathSegments[0] != "camara") throw SecurityException()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode) or if (mode == "r") 0 else ParcelFileDescriptor.MODE_CREATE)
    }
    override fun getType(u: Uri) = if (u.pathSegments.firstOrNull() == "archivos") Files.mime(u.lastPathSegment.orEmpty()) else "image/jpeg"
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor { val f = file(u); return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { if (f != null) addRow(arrayOf<Any>(if (u.pathSegments[0] == "archivos") f.name else "imagen.jpg", f.length())) } }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
