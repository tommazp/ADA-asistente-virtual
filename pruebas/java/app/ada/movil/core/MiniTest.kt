package app.ada.movil.core

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class MiniTest {
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b)
    private fun make(old: ByteArray, new: ByteArray, ops: DataOutputStream.() -> Unit): ByteArray { val o = ByteArrayOutputStream(); DataOutputStream(o).run { write("ADAMINI1".toByteArray()); writeUTF("3.3.1"); writeUTF("3.3.2"); writeInt(29); writeLong(old.size.toLong()); write(sha(old)); writeLong(new.size.toLong()); write(sha(new)); val g = GZIPOutputStream(this); DataOutputStream(g).ops(); g.finish() }; return o.toByteArray() }
    private fun file(b: ByteArray) = File.createTempFile("mini", null).apply { deleteOnExit(); writeBytes(b) }
    private fun fails(m: Mini, f: File) { try { m.build(f, ByteArrayOutputStream()) } catch (e: IOException) { return }; fail("tenía que fallar") }
    private val old = ByteArray(200_000) { (it * 7).toByte() }; private val new = "nuevo".toByteArray() + old.copyOfRange(100, 150_000) + "fin".toByteArray()
    private fun DataOutputStream.good() { writeByte(1); writeInt(5); writeBytes("nuevo"); writeByte(0); writeLong(100); writeLong(149_900); writeByte(1); writeInt(3); writeBytes("fin"); writeByte(2) }

    @Test fun rearmaIgual() { val b = make(old, new) { good() }; assertTrue(Mini.isOne(b)); val m = Mini.read(b); assertEquals("3.3.1", m.from); assertEquals(29, m.code); assertTrue(m.fits(file(old))); assertFalse(m.fits(file(new))); val o = ByteArrayOutputStream(); m.build(file(old), o); assertArrayEquals(new, o.toByteArray()) }
    @Test fun loRotoNoPasa() { val f = file(old)
        fails(Mini.read(make(old, new) { writeByte(0); writeLong(199_000); writeLong(5_000); writeByte(2) }), f); fails(Mini.read(make(old, new) { writeByte(0); writeLong(-1); writeLong(5); writeByte(2) }), f); fails(Mini.read(make(old, new) { writeByte(0); writeLong(Long.MAX_VALUE); writeLong(Long.MAX_VALUE); writeByte(2) }), f)
        fails(Mini.read(make(old, new) { writeByte(9) }), f); fails(Mini.read(make(old, new) { repeat(9) { writeByte(0); writeLong(0); writeLong(200_000) }; writeByte(2) }), f); fails(Mini.read(make(old, new) { good() }.let { it.copyOf(it.size - 30) }), f)
        val x = old.clone().also { it[500] = 1 }; fails(Mini.read(make(old, new) { good() }), file(x)); assertFalse(Mini.isOne("ADA".toByteArray())); try { Mini.read(ByteArray(50)); fail() } catch (e: IOException) {} }
    /** Con instaladores de verdad: MINI=viejo,archivo,nuevo. */
    @Test fun deVerdad() { val (a, m, b) = (System.getenv("MINI") ?: return).split(','); val p = Mini.read(File(m).readBytes()); assertTrue(p.fits(File(a))); val t = File.createTempFile("ada", ".apk"); try { t.outputStream().buffered().use { p.build(File(a), it) }; assertArrayEquals(sha(File(b).readBytes()), sha(t.readBytes())); println("MINI ${p.from} -> ${p.to} ok") } finally { t.delete() } }
}
