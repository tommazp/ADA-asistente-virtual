package app.ada.movil

import android.content.res.AssetManager
import app.ada.movil.core.Ear
import app.ada.movil.core.Segmenter
import com.k2fsa.sherpa.onnx.*

/** Reconocimiento de voz en español, dentro del teléfono (sherpa-onnx + NVIDIA FastConformer). */
class Recognizer(assets: AssetManager?, dir: String = "asr") {
    private val asr = OfflineRecognizer(
        assets,
        OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig("$dir/encoder.int8.onnx", "$dir/decoder.int8.onnx", "$dir/joiner.int8.onnx"),
                tokens = "$dir/tokens.txt",
                modelType = "nemo_transducer",
                modelingUnit = "bpe",
                bpeVocab = "$dir/bpe.vocab",
                numThreads = 2,
            ),
            decodingMethod = "modified_beam_search",
            hotwordsFile = "$dir/hotwords.txt",
            hotwordsScore = 1.5f,
        ),
    )
    private val vadConfig = VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
            model = "$dir/silero_vad.onnx", threshold = 0.4f, minSilenceDuration = 0.45f, minSpeechDuration = 0.15f, maxSpeechDuration = 14f,
        ),
    )
    private val vad = Vad(assets, vadConfig)

    val segmenter = object : Segmenter {
        override fun accept(chunk: FloatArray) = vad.acceptWaveform(chunk)
        override fun speaking() = vad.isSpeechDetected()
        override fun next(): Pair<Long, Int>? {
            if (vad.empty()) return null
            val s = vad.front(); vad.pop()
            return s.start.toLong() to s.samples.size
        }
    }

    fun reset() = vad.reset()

    // De quién es una voz: 3D-Speaker CAM++, también dentro del teléfono.
    private val speakers = SpeakerEmbeddingExtractor(assets, SpeakerEmbeddingExtractorConfig("$dir/hablante.onnx", 2, false, "cpu"))
    /** Los rasgos de una voz, para compararla con otras. */
    @Synchronized fun features(audio: FloatArray): FloatArray? {
        val s = speakers.createStream()
        return try { s.acceptWaveform(audio, 16000); s.inputFinished(); if (speakers.isReady(s)) speakers.compute(s) else null } finally { s.release() }
    }

    /** Lo que salió del test de transcripción: a qué ritmo la entiende mejor y qué palabras le corrige. */
    @Volatile var pace = 1f
    @Volatile var fixes: List<Ear.Fix> = emptyList()
    fun transcribe(audio: FloatArray): String = Ear.mend(raw(audio, pace), fixes)

    /** Lo que se oye, sin corregir nada. */
    fun raw(audio: FloatArray, pace: Float = 1f): String {
        val s = asr.createStream()
        try {
            s.acceptWaveform(Ear.stretch(audio, pace), 16000)
            asr.decode(s)
            return asr.getResult(s).text.trim()
        } finally {
            s.release()
        }
    }
}
