package app.ada.movil.core

import java.io.*
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Una conexión que queda abierta para los dos lados (RFC 6455), sin ninguna biblioteca.
 * Leer es de un solo hilo; escribir, de cualquiera. La dirección puede llevar la clave: nunca va en un error.
 */
class WebSocket(private val url: String, private val connect: Int = 6_000) : Closeable {
    /** No quiso abrir: [status] es lo que contestó. */
    class Refused(val status: Int) : IOException("no abrió: $status")
    /** Cerró el otro lado, con su motivo. */
    class Closed(val code: Int, val reason: String) : IOException("cerró: $code")

    private var socket: Socket? = null
    private lateinit var input: InputStream
    private lateinit var output: OutputStream
    private val random = SecureRandom()
    @Volatile private var gone = false

    fun open() {
        val u = URI(url); val safe = u.scheme == "wss"; val port = if (u.port > 0) u.port else if (safe) 443 else 80
        val plain = Socket(); socket = plain
        plain.connect(InetSocketAddress(u.host, port), connect); plain.tcpNoDelay = true; plain.soTimeout = connect
        val s = if (!safe) plain else (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, u.host, port, true).also { t ->
            // Sin esto se aceptaría un certificado válido pero de otro sitio.
            t as SSLSocket; t.sslParameters = t.sslParameters.apply { check(this); }; socket = t; t.startHandshake()
        }
        if (gone) { close(); throw IOException("cancelada") }
        input = BufferedInputStream(s.getInputStream(), 32 * 1024); output = s.getOutputStream()
        val key = Base64.getEncoder().encodeToString(ByteArray(16).also(random::nextBytes))
        val host = u.host + if (u.port > 0) ":${u.port}" else ""
        output.write(("GET ${u.rawPath.ifEmpty { "/" }}${u.rawQuery?.let { "?$it" }.orEmpty()} HTTP/1.1\r\nHost: $host\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n").toByteArray())
        output.flush()
        val status = line().split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("respuesta rara")
        val heads = HashMap<String, String>(); while (true) { val l = line(); if (l.isEmpty()) break; if (heads.size > 100) throw IOException("respuesta rara"); heads[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':').trim() }
        if (status != 101) throw Refused(status)
        val sure = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + MAGIC).toByteArray()))
        if (heads["sec-websocket-accept"] != sure) throw IOException("respuesta rara")
        s.soTimeout = 0
    }
    private fun check(p: SSLParameters) { p.endpointIdentificationAlgorithm = "HTTPS" }

    private fun line(): String { val b = StringBuilder(); while (true) { val c = input.read(); if (c < 0) throw EOFException(); if (c == 10) return b.toString().trimEnd('\r'); if (b.length > 8192) throw IOException("respuesta rara"); b.append(c.toChar()) } }

    fun send(text: String) = frame(1, text.toByteArray())

    @Synchronized private fun frame(kind: Int, data: ByteArray) {
        val n = data.size; val h = ByteArrayOutputStream(n + 14); h.write(0x80 or kind)
        when { n < 126 -> h.write(0x80 or n); n < 65536 -> { h.write(0x80 or 126); h.write(n shr 8); h.write(n) }
            else -> { h.write(0x80 or 127); for (i in 7 downTo 0) h.write((n.toLong() shr (8 * i)).toInt()) } }
        val mask = ByteArray(4).also(random::nextBytes); h.write(mask)
        h.write(ByteArray(n) { (data[it].toInt() xor mask[it and 3].toInt()).toByte() })
        output.write(h.toByteArray()); output.flush()
    }

    /** El próximo mensaje entero. A veces el JSON llega marcado como binario: es lo mismo. */
    fun next(): String {
        val all = ByteArrayOutputStream(); var started = false
        while (true) {
            val a = byte(); val b = byte(); val kind = a and 15; var n = (b and 127).toLong()
            if (n == 126L) n = (byte() shl 8 or byte()).toLong() else if (n == 127L) { n = 0; repeat(8) { n = n shl 8 or byte().toLong() } }
            if (n < 0 || all.size() + n > MOST) throw IOException("mensaje enorme")
            val mask = if (b and 128 != 0) ByteArray(4) { byte().toByte() } else null
            val d = ByteArray(n.toInt()); DataInputStream(input).readFully(d); if (mask != null) for (i in d.indices) d[i] = (d[i].toInt() xor mask[i and 3].toInt()).toByte()
            when (kind) {
                8 -> { val code = if (d.size > 1) (d[0].toInt() and 255 shl 8) or (d[1].toInt() and 255) else 1005; val why = if (d.size > 2) String(d, 2, d.size - 2) else ""
                    if (!gone) runCatching { frame(8, d.take(2).toByteArray()) }; close(); throw Closed(code, why) }
                9 -> frame(10, d)
                10 -> {}
                0, 1, 2 -> { if (kind == 0 && !started) throw IOException("mensaje roto"); started = true; all.write(d); if (a and 128 != 0) return all.toByteArray().decodeToString() }
                else -> throw IOException("mensaje roto")
            }
        }
    }
    private fun byte(): Int = input.read().also { if (it < 0) throw EOFException() }

    /** Avisa y corta. Se puede llamar desde cualquier hilo y más de una vez. */
    fun bye() { if (!gone) runCatching { frame(8, byteArrayOf(3, 0xE8.toByte())) }; close() }
    override fun close() { gone = true; runCatching { socket?.close() } }

    private companion object { const val MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"; const val MOST = 32L * 1024 * 1024 }
}
