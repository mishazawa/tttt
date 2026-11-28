package com.tttt.app.transcription

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Transcribes a whole recording: cuts it into phrases with [phraseDetector] and runs each
 * through [worker]. Returns the transcript, phrases joined with spaces.
 *
 * Used for recordings whose live transcription didn't finish (the app was killed). The note
 * screen can use it too, for notes that waited for the model and for "Retry": it only needs
 * a [PcmSource] that decodes the m4a.
 *
 * The caller owns [source], [phraseDetector] and [worker]: it closes the first two and
 * acquires and releases the worker. Throws if reading or the model fails.
 */
suspend fun transcribeWholeRecording(
    source: PcmSource,
    phraseDetector: PhraseDetector,
    worker: TranscriptionWorker,
    ioDispatcher: CoroutineDispatcher,
): String {
    val texts = mutableListOf<String>()
    suspend fun transcribe(phrases: List<Phrase>) {
        for (phrase in phrases) {
            val text = worker.transcribe(phrase.samples).trim()
            if (text.isNotEmpty()) texts += text
        }
    }

    val buffer = ShortArray(READ_SAMPLES)
    while (true) {
        val phrases = withContext(ioDispatcher) {
            val count = source.read(buffer)
            if (count < 0) null else phraseDetector.accept(buffer.toSpeechFloats(count))
        } ?: break
        transcribe(phrases)
    }
    transcribe(withContext(ioDispatcher) { phraseDetector.flush() })
    return texts.joinToString(" ")
}

/** One second of audio per read. */
private const val READ_SAMPLES = SPEECH_SAMPLE_RATE
