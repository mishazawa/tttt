package com.tttt.app.transcription

import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig

/** Turns speech into text, one phrase at a time. */
interface Transcriber : AutoCloseable {
    /**
     * Returns the text of [samples] (mono PCM at [SPEECH_SAMPLE_RATE]), or an empty string.
     * Blocks while the model runs, so call it off the main thread.
     */
    fun transcribe(samples: FloatArray): String

    /** Frees the model's memory. The transcriber can't be used afterwards. */
    override fun close()
}

/**
 * [Transcriber] on sherpa-onnx's offline (non-streaming) recognizer. Loading the model takes a
 * moment and holds it in memory, so create one per recording session and close it after.
 * Not thread-safe: call it from one thread (or one coroutine at a time).
 */
class SherpaTranscriber(config: OfflineRecognizerConfig) : Transcriber {
    private val recognizer = OfflineRecognizer(config = config)

    override fun transcribe(samples: FloatArray): String {
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(samples, SPEECH_SAMPLE_RATE)
            recognizer.decode(stream)
            return recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    override fun close() = recognizer.release()
}
