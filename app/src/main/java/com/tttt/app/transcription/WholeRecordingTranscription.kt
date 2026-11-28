package com.tttt.app.transcription

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Transcribes a whole recording: cuts it into phrases with [phraseDetector] and runs each
 * through [worker], behind the phrases of any recording going on
 * ([TranscriptionPriority.BACKGROUND]). Returns the transcript, phrases joined with spaces.
 *
 * The caller owns [source], [phraseDetector] and [worker]: it closes the first two and
 * acquires and releases the worker. [transcribeRecordingFile] does all that. Throws if
 * reading or the model fails.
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
            val text = worker.transcribe(phrase.samples, TranscriptionPriority.BACKGROUND).trim()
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

/**
 * [transcribeWholeRecording] with everything it needs set up and freed: holds the [worker]
 * while it runs, and opens and closes the audio ([openSource]) and a new phrase detector.
 * Used for recordings recovered after a crash (from the raw PCM) and for notes transcribed
 * in the background (from the m4a).
 */
suspend fun transcribeRecordingFile(
    openSource: () -> PcmSource,
    createPhraseDetector: () -> PhraseDetector,
    worker: TranscriptionWorker,
    ioDispatcher: CoroutineDispatcher,
): String {
    worker.acquire()
    try {
        val detector = withContext(ioDispatcher) { createPhraseDetector() }
        try {
            return withContext(ioDispatcher) { openSource() }.use { source ->
                transcribeWholeRecording(source, detector, worker, ioDispatcher)
            }
        } finally {
            withContext(NonCancellable + ioDispatcher) { detector.close() }
        }
    } finally {
        withContext(NonCancellable) { worker.release() }
    }
}

/** One second of audio per read. */
private const val READ_SAMPLES = SPEECH_SAMPLE_RATE
