package app.ada.movil.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest

/** Voces que se bajan una vez y después hablan adentro del teléfono: gratis, sin límite y sin internet. */
object Packs {
    class Speaker(val sid: Int, val name: String, val about: String)
    enum class Engine(val rate: Int) { SUPERTONIC(44100), PIPER(22050), KOKORO(24000) }
    /** Cómo se siente al usarla: lo primero que conviene mirar al elegir. */
    enum class Style(val title: String, val about: String) {
        BEST("Rápidas y expresivas", "Empiezan a hablar enseguida y suenan naturales. Son las que mejor andan para charlar."),
        RICH("Muy expresivas, algo lentas", "Tienen más matices, pero tardan más en arrancar cada respuesta."),
        LIGHT("Livianas, menos expresivas", "Ocupan poco y sirven para celulares justos. Suenan más parejas."),
    }
    class Pack(val id: String, val title: String, val file: String, val mb: Int, val sha: String, val credit: String, val speakers: List<Speaker>, val style: Style, val engine: Engine = Engine.PIPER) { val rate get() = engine.rate }

    const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
    val all = listOf(
        Pack("super", "Supertonic: cinco voces", "sherpa-onnx-supertonic-3-tts-int8-2026-05-11", 123, "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427", "Supertonic 3, de Supertone (OpenRAIL-M)", listOf(
            Speaker(1, "Lucía", "la más aguda y liviana"), Speaker(3, "Abril", "clara y joven"), Speaker(0, "Clara", "intermedia, pareja"), Speaker(2, "Renata", "más grave y tranquila"), Speaker(4, "Olivia", "la más grave")), Style.BEST, Engine.SUPERTONIC),
        Pack("ar", "Daniela: argentina", "vits-piper-es_AR-daniela-high", 110, "71cbf6b7f646ab74f3c51336151abef41e6c54467ac929ffdb19ed706a07dd7b", "Piper, datos «daniela» (CC BY-SA 4.0)", listOf(Speaker(0, "Daniela", "acento argentino")), Style.RICH),
        Pack("kokoro", "Dora: cálida y con matices", "kokoro-int8-multi-lang-v1_0", 126, "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653", "Kokoro 82M (Apache 2.0)", listOf(Speaker(28, "Dora", "la que más entona; pide un celular potente")), Style.RICH, Engine.KOKORO),
        Pack("mx", "Ximena: mexicana", "vits-piper-es_MX-claude-high-int8", 20, "0f9fc9c07d2e17bdc0f5f33a657addae92085da85704cb86a861e59d32f3bbfa", "Piper, voz es_MX (Apache 2.0)", listOf(Speaker(0, "Ximena", "acento mexicano")), Style.LIGHT),
        Pack("es", "Carmen: española", "vits-piper-es_ES-sharvard-medium-int8", 22, "bf5507cbdedea650365bd6175b3164a8ecca5847533ddf97afcba9d76ea599d1", "Piper, corpus Sharvard (CC BY 3.0)", listOf(Speaker(1, "Carmen", "acento de España")), Style.LIGHT),
    )
    fun of(id: String) = all.firstOrNull { it.id == id }
    /** «local:super:1» */
    fun parse(voice: String): Pair<Pack, Speaker>? { val p = voice.split(':'); if (p.size != 3 || p[0] != "local") return null; val k = of(p[1]) ?: return null; return k to (k.speakers.firstOrNull { it.sid.toString() == p[2] } ?: return null) }
    fun voice(p: Pack, s: Speaker) = "local:${p.id}:${s.sid}"

    fun installed(dir: File, p: Pack) = File(dir, "${p.id}/listo").exists()
    fun first(dir: File): String? = all.firstOrNull { installed(dir, it) }?.let { voice(it, it.speakers.first()) }

    /** Baja, revisa que sea exactamente el archivo esperado y recién ahí lo deja para usar. */
    fun install(dir: File, p: Pack, base: String = BASE, progress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }) {
        val tmp = File(dir, "${p.id}.tmp"); tmp.deleteRecursively(); tmp.mkdirs()
        try {
            var u = "$base/${p.file}.tar.bz2"; var c: HttpURLConnection
            var hops = 0
            while (true) {
                c = (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 10000; readTimeout = 30000; instanceFollowRedirects = false }
                val code = c.responseCode
                if (code in 301..308 && hops++ < 5) { u = URL(URL(u), c.getHeaderField("location")).toString(); c.disconnect(); if (!u.startsWith("https://") && !base.startsWith("http://127.")) throw IOException("dirección insegura"); continue }
                if (code != 200) { c.disconnect(); throw IOException("respondió $code") }
                break
            }
            val total = c.contentLength.toLong().takeIf { it > 0 } ?: (p.mb * 1_048_576L); var got = 0L
            val d = MessageDigest.getInstance("SHA-256")
            val count = object : java.io.FilterInputStream(c.inputStream) {
                override fun read(): Int = throw UnsupportedOperationException()
                override fun read(b: ByteArray, off: Int, len: Int): Int { if (cancelled()) throw IOException("cancelada"); return super.read(b, off, len).also { if (it > 0) { got += it; progress((got.toFloat() / total).coerceAtMost(1f)) } } }
            }
            val hashed = DigestInputStream(count, d)
            try { untar(Bunzip(hashed), tmp); val b = ByteArray(8192); while (hashed.read(b, 0, b.size) >= 0) Unit } finally { c.disconnect() }
            val sha = d.digest().joinToString("") { "%02x".format(it) }
            if (sha != p.sha) throw IOException("el archivo no es el esperado")
            File(tmp, "listo").writeText(p.sha)
            val to = File(dir, p.id); to.deleteRecursively(); if (!tmp.renameTo(to)) throw IOException("no pude guardarla")
        } finally { tmp.deleteRecursively() }
    }

    /** Saca los archivos sin la carpeta de arriba. Nada puede caer afuera de [to]. */
    fun untar(s: InputStream, to: File) {
        val h = ByteArray(512); val root = to.canonicalPath + File.separator; var sum = 0L; var long: String? = null
        fun full(b: ByteArray, n: Int): Boolean { var i = 0; while (i < n) { val r = s.read(b, i, n - i); if (r < 0) { if (i == 0) return false; throw IOException("archivo cortado") }; i += r }; return true }
        fun text(from: Int, n: Int): String { var e = from; while (e < from + n && h[e] != 0.toByte()) e++; return String(h, from, e - from) }
        while (full(h, 512)) {
            if (h.all { it == 0.toByte() }) break
            val size = text(124, 12).trim().ifEmpty { "0" }.toLong(8); val kind = h[156].toInt().toChar()
            if (size < 0 || size > MAX) throw IOException("archivo raro")
            sum += size; if (sum > MAX) throw IOException("demasiado grande")
            val name = long ?: (if (text(257, 5) == "ustar" && text(345, 155).isNotEmpty()) text(345, 155) + "/" else "") + text(0, 100)
            long = null
            val pad = ((512 - size % 512) % 512).toInt(); val b = ByteArray(65536); var left = size
            if (kind == 'L') { val t = ByteArray(size.toInt().also { if (it > 4096) throw IOException("nombre raro") }); full(t, t.size); long = String(t).trimEnd('\u0000'); left = 0 }
            val rel = name.trimStart('.', '/').substringAfter('/', "")
            val out = if ((kind == '0' || kind == '\u0000') && rel.isNotEmpty() && !rel.endsWith("/")) File(to, rel).also { f ->
                if (!f.canonicalPath.startsWith(root)) throw IOException("nombre raro"); f.parentFile!!.mkdirs() }.outputStream() else null
            try { while (left > 0) { val n = s.read(b, 0, minOf(left, b.size.toLong()).toInt()); if (n < 0) throw IOException("archivo cortado"); out?.write(b, 0, n); left -= n } } finally { out?.close() }
            if (pad > 0) full(b, pad)
        }
    }
    private const val MAX = 400_000_000L
}

/** Descomprime bzip2, que Android no trae. */
class Bunzip(private val src: InputStream) : InputStream() {
    private val buf = ByteArray(65536); private var len = 0; private var pos = 0
    private var bits = 0L; private var have = 0
    private val max: Int
    private var tt = IntArray(0); private var left = 0; private var tPos = 0; private var prev = -1; private var run = 0; private var repeat = 0; private var last = 0
    private var crc = 0; private var want = 0; private var over = false

    init { if (bit(8) != 'B'.code || bit(8) != 'Z'.code || bit(8) != 'h'.code) throw IOException("no es bzip2"); max = (bit(8) - '0'.code).also { if (it !in 1..9) throw IOException("no es bzip2") } * 100_000; tt = IntArray(max) }

    private fun bit(n: Int): Int {
        while (have < n) { if (pos == len) { len = src.read(buf, 0, buf.size); pos = 0; if (len <= 0) { len = 0; throw IOException("archivo cortado") } }; bits = (bits shl 8) or (buf[pos++].toLong() and 255); have += 8 }
        have -= n; return ((bits ushr have) and ((1L shl n) - 1)).toInt()
    }

    private fun block(): Boolean {
        val magic = bit(24).toLong() shl 24 or bit(24).toLong(); want = bit(16) shl 16 or bit(16)
        if (magic == 0x177245385090L) { over = true; return false }
        if (magic != 0x314159265359L) throw IOException("bzip2 dañado")
        if (bit(1) != 0) throw IOException("bzip2 viejo"); val orig = bit(24)
        val used = bit(16); val sym = ByteArray(256); var n = 0
        for (i in 0 until 16) if (used and (0x8000 shr i) != 0) { val m = bit(16); for (j in 0 until 16) if (m and (0x8000 shr j) != 0) sym[n++] = (i * 16 + j).toByte() }
        if (n == 0) throw IOException("bzip2 dañado")
        val groups = bit(3); val count = bit(15); if (groups !in 2..6 || count == 0) throw IOException("bzip2 dañado")
        val order = IntArray(groups) { it }; val sel = ByteArray(count)
        for (i in 0 until count) { var j = 0; while (bit(1) == 1) if (++j >= groups) throw IOException("bzip2 dañado"); val v = order[j]; while (j > 0) { order[j] = order[j - 1]; j-- }; order[0] = v; sel[i] = v.toByte() }
        val size = n + 2; val limit = Array(groups) { IntArray(22) }; val base = Array(groups) { IntArray(22) }; val perm = Array(groups) { IntArray(size) }; val low = IntArray(groups)
        for (g in 0 until groups) {
            var l = bit(5); val ls = IntArray(size)
            for (i in 0 until size) { while (true) { if (l !in 1..20) throw IOException("bzip2 dañado"); if (bit(1) == 0) break; if (bit(1) == 0) l++ else l-- }; ls[i] = l }
            val lo = ls.min(); val hi = ls.max(); low[g] = lo; var k = 0
            for (x in lo..hi) for (i in 0 until size) if (ls[i] == x) perm[g][k++] = i
            val c = IntArray(22); ls.forEach { c[it]++ }; var code = 0; var idx = 0
            for (x in lo..hi) { base[g][x] = idx - code; code += c[x]; idx += c[x]; limit[g][x] = code - 1; code = code shl 1 }
            for (x in hi + 1..21) limit[g][x] = Int.MAX_VALUE
        }
        val freq = IntArray(256); var g = -1; var inG = 0; var total = 0; var rl = 0; var inc = 1; val t = tt
        while (true) {
            if (inG == 0) { if (++g >= count) throw IOException("bzip2 dañado"); inG = 50 }
            inG--; val s = sel[g].toInt(); var l = low[s]; var v = bit(l); val lim = limit[s]
            while (v > lim[l]) { l++; if (l > 20) throw IOException("bzip2 dañado"); v = v shl 1 or bit(1) }
            val at = v + base[s][l]; if (at !in 0 until size) throw IOException("bzip2 dañado"); val x = perm[s][at]
            if (x <= 1) { if (inc > 1 shl 21) throw IOException("bzip2 dañado"); rl += inc shl x; inc = inc shl 1; continue }
            if (rl > 0) { if (total + rl > max) throw IOException("bzip2 dañado"); val b = sym[0].toInt() and 255; freq[b] += rl; java.util.Arrays.fill(t, total, total + rl, b); total += rl; rl = 0; inc = 1 }
            if (x == size - 1) break
            val b = sym[x - 1]; System.arraycopy(sym, 0, sym, 1, x - 1); sym[0] = b
            if (total >= max) throw IOException("bzip2 dañado"); val u = b.toInt() and 255; freq[u]++; t[total++] = u
        }
        if (orig >= total) throw IOException("bzip2 dañado")
        var acc = 0; for (i in 0 until 256) { val f = freq[i]; freq[i] = acc; acc += f }
        for (i in 0 until total) { val b = t[i] and 255; t[freq[b]++] = t[freq[b] - 1] or (i shl 8) }
        tPos = t[orig] ushr 8; left = total; prev = -1; run = 0; repeat = 0; crc = -1; return true
    }

    override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }

    override fun read(b: ByteArray, off: Int, n: Int): Int {
        if (over) return -1
        var i = off; val end = off + n; val t = tt
        while (i < end) {
            if (repeat > 0) { repeat--; b[i++] = last.toByte(); crc = (crc shl 8) xor TABLE[(crc ushr 24) xor last]; continue }
            if (left == 0) { if (prev != -2 && started && crc.inv() != want) throw IOException("bzip2 dañado"); if (!block()) break; started = true; continue }
            val e = t[tPos]; val v = e and 255; tPos = e ushr 8; left--
            if (run == 4) { repeat = v; run = 0; prev = -1; continue }
            if (v == prev) run++ else { run = 1; prev = v }
            last = v; b[i++] = v.toByte(); crc = (crc shl 8) xor TABLE[(crc ushr 24) xor v]
        }
        return if (i == off) -1 else i - off
    }
    private var started = false
    private companion object { val TABLE = IntArray(256) { i -> var c = i shl 24; repeat(8) { c = if (c < 0) (c shl 1) xor 0x04c11db7 else c shl 1 }; c } }
}
