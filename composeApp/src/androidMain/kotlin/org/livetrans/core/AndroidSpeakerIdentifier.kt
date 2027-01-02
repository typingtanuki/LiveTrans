package org.livetrans.core

import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import java.io.File
import java.util.UUID

/** Extracts speaker embeddings locally; only the cluster IDs survive this recording session. */
class AndroidSpeakerIdentifier(modelFile: File) : SpeakerIdentifier, AutoCloseable {
    private var extractor: SpeakerEmbeddingExtractor? = SpeakerEmbeddingExtractor(
        config = SpeakerEmbeddingExtractorConfig(
            model = modelFile.absolutePath,
            numThreads = 2,
            debug = false,
            provider = "cpu",
        ),
    )
    private val tracker = SpeakerIdentityTracker(UUID.randomUUID().toString())

    override suspend fun identify(audio: FloatArray): String? =
        extractor?.takeIf { audio.isNotEmpty() }?.let { activeExtractor -> identifyWindow(activeExtractor, audio) }

    private fun identifyWindow(activeExtractor: SpeakerEmbeddingExtractor, audio: FloatArray): String? {
        val stream = activeExtractor.createStream()
        var speakerId: String? = null
        stream.use {
            it.acceptWaveform(samples = audio, sampleRate = AUDIO_SAMPLE_RATE)
            it.inputFinished()
            if (activeExtractor.isReady(it)) speakerId = tracker.assign(activeExtractor.compute(it))
        }
        return speakerId
    }

    override fun reset() {
        tracker.reset()
    }

    override fun close() {
        extractor?.release()
        extractor = null
        tracker.reset()
    }

    private companion object {
        const val AUDIO_SAMPLE_RATE = 16_000
    }
}
