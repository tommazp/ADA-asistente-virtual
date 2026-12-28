package app.ada.movil

import android.content.Context
import app.ada.movil.core.ElevenLabs
import app.ada.movil.core.Packs
import com.k2fsa.sherpa.onnx.*
import java.io.File

/** Habla con una voz bajada, sin salir del teléfono. Se usa siempre desde el mismo hilo. */
class Speaker(context: Context, /** Con cuántos hilos anda mejor cada voz; 0 si todavía no se midió. */ private val threads: (String) -> Int = { 0 }) {
    val dir = File(context.filesDir, "voces").apply { mkdirs() }
    private var loaded = ""; private var tts: OfflineTts? = null
    fun has(voice: String) = Packs.parse(voice)?.let { Packs.installed(dir, it.first) } == true

    private fun load(p: Packs.Pack): OfflineTts {
        tts?.let { if (loaded == p.id) return it }; return open(p, threads(p.id).takeIf { it > 0 } ?: THREADS)
    }
    private fun open(p: Packs.Pack, threads: Int): OfflineTts {
        close()
        val d = File(dir, p.id); fun f(n: String) = File(d, n).path
        val m = when (p.engine) {
            Packs.Engine.PIPER -> OfflineTtsModelConfig(vits = OfflineTtsVitsModelConfig(model = d.listFiles()!!.first { it.name.endsWith(".onnx") }.path, tokens = f("tokens.txt"), dataDir = f("espeak-ng-data")), numThreads = threads)
            Packs.Engine.KOKORO -> OfflineTtsModelConfig(kokoro = OfflineTtsKokoroModelConfig(model = f("model.int8.onnx"), voices = f("voices.bin"), tokens = f("tokens.txt"), dataDir = f("espeak-ng-data"), lang = "es"), numThreads = threads)
            Packs.Engine.SUPERTONIC -> OfflineTtsModelConfig(supertonic = OfflineTtsSupertonicModelConfig(durationPredictor = f("duration_predictor.int8.onnx"), textEncoder = f("text_encoder.int8.onnx"), vectorEstimator = f("vector_estimator.int8.onnx"), vocoder = f("vocoder.int8.onnx"), ttsJson = f("tts.json"), unicodeIndexer = f("unicode_indexer.bin"), voiceStyle = f("voice.bin")), numThreads = threads)
        }
        return OfflineTts(null, OfflineTtsConfig(model = m)).also { tts = it; loaded = p.id }
    }

    /** Entrega PCM de 16 bits a medida que lo va armando, y a cuántos hercios. */
    fun speak(text: String, voice: String, onAudio: (ByteArray, Int) -> Unit, cancelled: () -> Boolean) {
        val (p, s) = Packs.parse(voice) ?: throw IllegalArgumentException("voz desconocida"); val t = load(p); val rate = t.sampleRate(); var any = false
        val g = GenerationConfig(sid = s.sid, speed = if (p.engine == Packs.Engine.SUPERTONIC) 1.05f else 1f, numSteps = 5, extra = if (p.engine == Packs.Engine.SUPERTONIC) mapOf("lang" to "es") else null)
        // Tiene que ser un objeto, no una lambda: la librería nativa busca invoke(float[]) por su nombre y Kotlin 2 no lo genera en las lambdas.
        val each = object : (FloatArray) -> Int { override fun invoke(samples: FloatArray): Int { if (cancelled()) return 0; if (samples.isNotEmpty()) { any = true; onAudio(ElevenLabs.pcm(samples), rate) }; return 1 } }
        val all = t.generateWithConfigAndCallback(text, g, each)
        if (!any && !cancelled() && all.samples.isNotEmpty()) onAudio(ElevenLabs.pcm(all.samples), rate)
    }
    /** Muchos celulares tienen dos núcleos rápidos y seis lentos: ahí dos hilos ganan a cuatro. Mide y dice con cuántos tarda menos. */
    fun tune(voice: String, stop: () -> Boolean): Int? {
        val (p, _) = Packs.parse(voice) ?: return null; var best = 0; var least = Long.MAX_VALUE
        for (n in listOf(THREADS, 2).distinct()) {
            if (stop()) { close(); return null }
            open(p, n); speak("Hola.", voice, { _, _ -> }) { false }
            val began = System.nanoTime(); speak("Dale, ahí lo busco.", voice, { _, _ -> }) { false }; val t = System.nanoTime() - began
            if (t < least) { least = t; best = n }
        }
        close(); return best
    }
    fun close() { tts?.release(); tts = null; loaded = "" }
    private companion object { val THREADS = minOf(4, maxOf(2, Runtime.getRuntime().availableProcessors() / 2)) }
}
