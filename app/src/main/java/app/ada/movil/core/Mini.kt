package app.ada.movil.core

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Una actualización chica: solo lo que cambió entre dos versiones. Con ella y el instalador que ya está en el teléfono
 * se rearma el nuevo, idéntico byte por byte al que se firmó. La arma `herramientas/mini.py`.
 *
 * El archivo puede venir de cualquier lado: nada de lo que dice se da por bueno hasta que cierran los tamaños y las huellas.
 */
class Mini private constructor(val from: String, val to: String, val code: Int, private val oldSize: Long, private val oldSum: ByteArray, val size: Long, private val sum: ByteArray, private val body: ByteArray) {
    /** Si [old] es justo la versión para la que se armó. */
    fun fits(old: File) = old.length() == oldSize && old.inputStream().use { i -> val d = MessageDigest.getInstance("SHA-256"); val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) }; d.digest() }.contentEquals(oldSum)

    /** Escribe la versión nueva en [out]. Si algo no cierra, tira y lo escrito no sirve. */
    fun build(old: File, out: OutputStream) {
        val d = MessageDigest.getInstance("SHA-256"); var made = 0L; val b = ByteArray(1 shl 16)
        fun put(n: Int) { made += n; if (made > size) bad(); d.update(b, 0, n); out.write(b, 0, n) }
        RandomAccessFile(old, "r").use { f -> DataInputStream(GZIPInputStream(ByteArrayInputStream(body))).use { i ->
            while (true) when (i.readByte().toInt()) {
                COPY -> { val at = i.readLong(); var left = i.readLong(); if (at < 0 || left < 0 || at > oldSize || left > oldSize - at) bad(); f.seek(at); while (left > 0) { val n = minOf(left, b.size.toLong()).toInt(); f.readFully(b, 0, n); put(n); left -= n } }
                DATA -> { var left = i.readInt(); if (left < 0) bad(); while (left > 0) { val n = minOf(left, b.size); i.readFully(b, 0, n); put(n); left -= n } }
                END -> break
                else -> bad()
            } } }
        if (made != size || !d.digest().contentEquals(sum)) bad()
    }

    companion object {
        private const val COPY = 0; private const val DATA = 1; private const val END = 2
        private val MARK = "ADAMINI1".toByteArray(); const val MAX = 60 shl 20
        private fun bad(): Nothing = throw IOException("El archivo de la actualización está roto")
        fun isOne(b: ByteArray) = b.size >= MARK.size && MARK.indices.all { b[it] == MARK[it] }
        fun read(b: ByteArray): Mini { if (!isOne(b)) bad(); val i = DataInputStream(ByteArrayInputStream(b, MARK.size, b.size - MARK.size)); fun sum() = ByteArray(32).also(i::readFully)
            return Mini(i.readUTF().take(20), i.readUTF().take(20), i.readInt(), i.readLong(), sum(), i.readLong(), sum(), i.readBytes()).also { if (it.size !in 1..600_000_000L || it.oldSize < 1) bad() } }
    }
}
