package app.ada.movil.core

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** La copia en un archivo, cifrada con una contraseña que solo sabe la persona. */
object Vault {
    private val MAGIC = "ADA1".toByteArray(); private const val ROUNDS = 310_000
    private fun key(password: String, salt: ByteArray) = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)).encoded, "AES")
    fun close(text: String, password: String): ByteArray {
        val r = SecureRandom(); val salt = ByteArray(16).also(r::nextBytes); val iv = ByteArray(12).also(r::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv)); c.updateAAD(MAGIC)
        val z = java.io.ByteArrayOutputStream(); java.util.zip.GZIPOutputStream(z).use { it.write(text.toByteArray()) }
        return MAGIC + salt + iv + c.doFinal(z.toByteArray())
    }
    fun open(b: ByteArray, password: String): String {
        require(b.size > 48 && b.copyOf(4).contentEquals(MAGIC)) { "Ese archivo no es una copia de ADA." }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(password, b.copyOfRange(4, 20)), GCMParameterSpec(128, b, 20, 12)); c.updateAAD(MAGIC)
        val z = try { c.doFinal(b, 32, b.size - 32) } catch (e: AEADBadTagException) { throw IllegalArgumentException("La contraseña no es esa, o el archivo está dañado.") }
        return java.util.zip.GZIPInputStream(z.inputStream()).use { it.readBytes().decodeToString() }
    }
}

/** Las horas en que ADA no habla por su cuenta. */
object Hours { fun inside(from: Int, to: Int, minute: Int) = if (from == to) false else if (from < to) minute in from until to else minute >= from || minute < to }

/** Lo que recuerda, repartido por tema para poder revisarlo. */
object Topics {
    private val ALL = listOf("Gente" to "mama|papa|herman\\w+|hij\\w+|novi\\w+|espos\\w+|pareja|amig\\w+|abuel\\w+|ti[oa]s?|prim\\w+|perr\\w+|gat\\w+|mascota|familia", "Salud" to "alerg\\w+|medic\\w+|pastilla\\w*|remedio\\w*|dolor|duerm\\w+|dormir|salud|oculista|dentista|entren\\w+|gimnasio|corre",
        "Trabajo y estudio" to "trabaj\\w*|estudi\\w*|facultad|escuela|colegio|universidad|examen|materia|proyecto|cliente\\w*|jef[ea]|program\\w+", "Cómo quiere que le hable" to "prefiere que|respuestas?|le hable|que le diga|tono|voz|mas corto|sin vueltas", "Gustos" to "gusta\\w*|encanta\\w*|favorit\\w+|odia|prefiere|musica|banda|comida|cafe|mate|equipo|hincha|pelicula\\w*|juega")
        .map { it.first to Regex("\\b(?:${it.second})\\b") }
    fun of(fact: String) = Wake.plain(fact).let { p -> ALL.firstOrNull { it.second.containsMatchIn(p) }?.first ?: "Otras cosas" }
    fun group(l: List<String>): List<Pair<String, List<String>>> = l.groupBy(::of).entries.sortedBy { e -> ALL.indexOfFirst { it.first == e.key }.let { if (it < 0) 99 else it } }.map { it.key to it.value }
}
