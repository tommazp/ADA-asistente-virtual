package app.ada.movil.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Un Gemini Live de mentira. [status]: 101 para abrir. */
class FakeLive(private val status: Int = 101, private val talk: FakeLive.(JSONObject, Peer) -> Unit) : Closeable {
    private val server = ServerSocket(0); val url = "ws://127.0.0.1:${server.localPort}/vivo"; val paths = LinkedBlockingQueue<String>()
    class Peer(private val s: Socket) {
        val i = DataInputStream(s.getInputStream()); val o: OutputStream = s.getOutputStream(); @Volatile var pongs = 0
        @Synchronized fun frame(kind: Int, d: ByteArray, fin: Boolean = true) { val h = ByteArrayOutputStream(); h.write((if (fin) 0x80 else 0) or kind)
            if (d.size < 126) h.write(d.size) else if (d.size < 65536) { h.write(126); h.write(d.size shr 8); h.write(d.size) } else { h.write(127); for (k in 7 downTo 0) h.write((d.size.toLong() shr 8 * k).toInt()) }
            h.write(d); o.write(h.toByteArray()); o.flush() }
        fun send(o: JSONObject, kind: Int = 2) = frame(kind, o.toString().toByteArray())
        fun bye(code: Int, why: String) = frame(8, byteArrayOf((code shr 8).toByte(), code.toByte()) + why.toByteArray())
        fun read(): String? { while (true) { val a = i.read(); if (a < 0) return null; val b = i.readUnsignedByte(); check(b and 128 != 0) { "sin máscara" }
            var n = (b and 127).toLong(); if (n == 126L) n = i.readUnsignedShort().toLong() else if (n == 127L) n = i.readLong()
            val m = ByteArray(4).also(i::readFully); val d = ByteArray(n.toInt()).also(i::readFully); for (k in d.indices) d[k] = (d[k].toInt() xor m[k and 3].toInt()).toByte()
            when (a and 15) { 8 -> return null; 10 -> pongs++; 1 -> return d.decodeToString() } } }
    }
    init { Thread { runCatching { while (true) { val s = server.accept(); Thread { runCatching { serve(s) }; runCatching { s.close() } }.start() } } }.start() }
    private fun serve(s: Socket) { val p = Peer(s); val l = ArrayList<String>(); val b = StringBuilder()
        while (true) { val c = p.i.read(); if (c < 0) return; if (c == 10) { val x = b.toString().trim(); b.clear(); if (x.isEmpty()) break; l += x } else b.append(c.toChar()) }
        paths += l[0].split(' ')[1]
        if (status != 101) { p.o.write("HTTP/1.1 $status No\r\ncontent-length: 0\r\n\r\n".toByteArray()); p.o.flush(); return }
        val k = l.first { it.startsWith("Sec-WebSocket-Key") }.substringAfter(": ")
        p.o.write(("HTTP/1.1 101 Si\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((k + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())) + "\r\n\r\n").toByteArray()); p.o.flush()
        while (true) talk(JSONObject(p.read() ?: return), p) }
    override fun close() = server.close()
    companion object {
        fun said(t: String) = JSONObject().put("serverContent", JSONObject().put("outputTranscription", JSONObject().put("text", t)))
        fun heard(t: String) = JSONObject().put("serverContent", JSONObject().put("inputTranscription", JSONObject().put("text", t)))
        fun sound(b: ByteArray) = JSONObject().put("serverContent", JSONObject().put("modelTurn", JSONObject().put("parts", JSONArray().put(JSONObject().put("inlineData", JSONObject().put("mimeType", "audio/pcm;rate=24000").put("data", Base64.getEncoder().encodeToString(b)))))))
        val DONE get() = JSONObject().put("serverContent", JSONObject().put("turnComplete", true))
        val OPEN get() = JSONObject().put("setupComplete", JSONObject())
    }
}

class LiveTest {
    private class Log : Live.Out { val all = LinkedBlockingQueue<Any>()
        override fun onReady() { all += "abrió" }; override fun onSound(pcm: ByteArray) { all += pcm }; override fun onHeard(text: String) { all += "oyó $text" }; override fun onSaid(text: String) { all += "dijo $text" }
        override fun onCut() { all += "corte" }; override fun onTurn() { all += "turno" }; override fun onCalls(calls: List<Live.Call>) { all.add(calls) }; override fun onEnd(why: Live.Trouble, ready: Boolean) { all += why to ready }
        fun next(): Any = all.poll(5, TimeUnit.SECONDS) ?: throw AssertionError("no llegó nada") }
    private fun setup(m: String) = Live.setup(m, "Aoede", "Sos ADA", JSONArray().put(JSONObject().put("name", "linterna").put("description", "x").put("input_schema", JSONObject("""{"type":"object","required":["encendida"],"additionalProperties":false,"properties":{"encendida":{"type":"boolean","description":"b"},"dias":{"type":"array","items":{"type":"integer"}},"q":{"type":"string","enum":["a","b"]}}}"""))).put(JSONObject().put("name", "nada").put("description", "y")), true)

    @Test fun charlaEntera() {
        val got = LinkedBlockingQueue<JSONObject>(); val big = ByteArray(90_000) { it.toByte() }
        FakeLive { o, p -> got += o
            if (o.has("setup")) { p.frame(9, "hola".toByteArray()); p.send(OPEN()) }
            o.optJSONObject("realtimeInput")?.let { r -> if (r.has("audio")) { p.send(FakeLive.heard("prendé la luz")); p.send(JSONObject("""{"toolCall":{"functionCalls":[{"id":"f1","name":"linterna","args":{"encendida":true}}]}}""")) }
                if (r.has("text")) p.send(JSONObject("""{"serverContent":{"interrupted":true}}""")) }
            if (o.has("toolResponse")) { val b = FakeLive.sound(big).toString().toByteArray(); p.frame(2, b.copyOfRange(0, 50_000), false); p.frame(9, ByteArray(0)); p.frame(0, b.copyOfRange(50_000, b.size)); p.send(FakeLive.said("Listo, ñandú."), 1); p.send(FakeLive.DONE) }
        }.use { f ->
            val log = Log(); val l = Live("AQ.a+b", f.url, out = log); l.start(::setup); assertEquals("abrió", log.next())
            assertEquals("/vivo?key=AQ.a%2Bb", f.paths.take())
            val s = got.take().getJSONObject("setup"); assertEquals("models/gemini-4-live", s.getString("model")); assertEquals("AUDIO", s.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
            val fns = s.getJSONArray("tools").getJSONObject(1).getJSONArray("functionDeclarations"); assertTrue(s.getJSONArray("tools").getJSONObject(0).has("googleSearch"))
            val par = fns.getJSONObject(0).getJSONObject("parameters"); assertEquals("OBJECT", par.getString("type")); assertFalse(par.has("additionalProperties")); assertEquals("INTEGER", par.getJSONObject("properties").getJSONObject("dias").getJSONObject("items").getString("type")); assertEquals("BLOCKING", fns.getJSONObject(0).getString("behavior"))
            assertFalse(fns.getJSONObject(1).has("parameters"))
            l.hear(floatArrayOf(0f, 1f, -1f, 0.5f)); val a = got.take().getJSONObject("realtimeInput").getJSONObject("audio"); assertEquals("audio/pcm;rate=16000", a.getString("mimeType")); assertArrayEquals(byteArrayOf(0, 0, -1, 127, 1, -128, -1, 63), Base64.getDecoder().decode(a.getString("data")))
            assertEquals("oyó prendé la luz", log.next()); @Suppress("UNCHECKED_CAST") val c = (log.next() as List<Live.Call>)[0]; assertTrue(c.input.getBoolean("encendida"))
            l.answer(listOf(c to JSONObject().put("result", "ok"))); assertEquals("f1", got.take().getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0).getString("id"))
            assertArrayEquals(big, log.next() as ByteArray); assertEquals("dijo Listo, ñandú.", log.next()); assertEquals("turno", log.next())
            l.tell("hola"); assertEquals("corte", log.next())
            l.close(); assertNull("cerrar no es una falla", log.all.poll(400, TimeUnit.MILLISECONDS))
        }
    }
    private fun OPEN() = FakeLive.OPEN

    @Test fun cambiaDeModelo() {
        val models = ArrayList<String>()
        FakeLive { o, p -> val m = o.getJSONObject("setup").getString("model"); models += m; if (m.endsWith("4-live")) p.bye(1008, "models/gemini-4-live is not found") else p.send(FakeLive.OPEN) }.use { f ->
            val log = Log(); val l = Live("k", f.url, out = log); l.start(::setup); assertEquals("abrió", log.next()); assertEquals(listOf("models/gemini-4-live", "models/gemini-live-1"), models); l.close() }
    }
    @Test fun problemas() {
        fun end(status: Int = 101, f: FakeLive.(JSONObject, FakeLive.Peer) -> Unit = { _, _ -> }) = FakeLive(status, f).use { s -> Log().let { l -> Live("k", s.url, out = l).start(::setup); l.next().let { if (it == "abrió") l.next() else it } } to s.paths.size }
        assertEquals((Live.Trouble.KEY to false) to 1, end(403)); assertEquals((Live.Trouble.LIMIT to false) to 1, end(429)); assertEquals((Live.Trouble.REFUSED to false) to 2, end(404))
        assertEquals((Live.Trouble.KEY to false) to 1, end { _, p -> p.bye(1007, "API key not valid. Please pass a valid API key.") })
        assertEquals((Live.Trouble.LIMIT to false) to 1, end { _, p -> p.bye(1011, "You exceeded your current quota") })
        assertEquals((Live.Trouble.OVER to true) to 1, end { _, p -> p.send(FakeLive.OPEN); p.bye(1000, "") })
        val l = Log(); Live("k", "ws://127.0.0.1:9/x", out = l).start(::setup); assertEquals(Live.Trouble.NETWORK to false, l.next())
        val w = StringWriter(); WebSocket.Refused(403).printStackTrace(PrintWriter(w)); assertFalse("key" in w.toString())
    }
    @Test fun frase() { assertEquals("¿Vamos?", Live.tail("Dale, hay sol. ¿Vamos?")); assertEquals("Hola", Live.tail("Hola")) }
}
