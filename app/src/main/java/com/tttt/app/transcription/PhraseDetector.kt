package com.tttt.app.transcription

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/** Cuts a stream of audio into [Phrase]s at the pauses (voice activity detection). */
interface PhraseDetector : AutoCloseable {
    /**
     * Feeds the next piece of audio (mono PCM at [SPEECH_SAMPLE_RATE], any length) and returns
     * the phrases that ended in it.
     */
    fun accept(samples: FloatArray): List<Phrase>

    /** Ends the audio: returns the phrase that was still going on, if any. */
    fun flush(): List<Phrase>

    /** Frees the VAD model. The detector can't be used afterwards. */
    override fun close()
}

/**
 * [PhraseDetector] on Silero VAD from sherpa-onnx. The model `silero_vad.onnx` is an APK asset.
 * Audio is fed to the VAD in windows of exactly [WINDOW_SIZE] samples, as it expects, and
 * speech longer than [MAX_PHRASE_SECONDS] is cut by [PhraseLengthLimit].
 * Not thread-safe: call it from one thread.
 */
class SileroPhraseDetector(assets: AssetManager) : PhraseDetector {
    private val vad = Vad(
        assetManager = assets,
        config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = VAD_MODEL_ASSET,
                threshold = 0.5f,
                minSilenceDuration = 0.5f,
                minSpeechDuration = 0.25f,
                windowSize = WINDOW_SIZE,
                maxSpeechDuration = MAX_PHRASE_SECONDS,
            ),
            sampleRate = SPEECH_SAMPLE_RATE,
            numThreads = 1,
        ),
    )
    private val windows = SampleWindows(WINDOW_SIZE)
    private val lengthLimit = PhraseLengthLimit(maxSamples = (MAX_PHRASE_SECONDS * SPEECH_SAMPLE_RATE).toInt())

    override fun accept(samples: FloatArray): List<Phrase> {
        windows.add(samples) { window ->
            vad.acceptWaveform(window)
            if (lengthLimit.afterWindow(window.size, vad.isSpeechDetected())) {
                // Ends the current phrase here; the speech that follows starts a new one.
                vad.flush()
            }
        }
        return takePhrases()
    }

    override fun flush(): List<Phrase> {
        windows.remainder()?.let { vad.acceptWaveform(it) }
        vad.flush()
        return takePhrases()
    }

    override fun close() = vad.release()

    private fun takePhrases(): List<Phrase> = buildList {
        while (!vad.empty()) {
            val segment = vad.front()
            add(Phrase(startSample = segment.start, samples = segment.samples))
            vad.pop()
        }
    }

    private companion object {
        const val VAD_MODEL_ASSET = "silero_vad.onnx"

        /** Silero VAD works on windows of 512 samples (32 ms) at 16 kHz. */
        const val WINDOW_SIZE = 512
    }
}
