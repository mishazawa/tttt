package com.tttt.app.transcription

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Runs the model for everyone who needs it: the recording that is going on, recordings that
 * are finishing their queue after stop, and recordings recovered after a crash.
 *
 * There is one model in memory at a time, and one phrase is transcribed at a time, in the order
 * the callers asked (the lock is fair). The model is loaded on the first phrase and freed when
 * the last user calls [release], because it holds about 150 MB.
 *
 * Before each phrase it waits while [gate] says the phone is too hot or short of memory, and
 * frees the model meanwhile; it's loaded again when the phone has recovered.
 */
class TranscriptionWorker(
    private val createTranscriber: () -> Transcriber,
    private val gate: TranscriptionGate,
    private val dispatcher: CoroutineDispatcher,
    private val pauseCheckMillis: Long = PAUSE_CHECK_MILLIS,
) {
    private val lock = Mutex()
    private var transcriber: Transcriber? = null
    private var users = 0

    /** Call before using [transcribe]; every call needs a matching [release]. */
    suspend fun acquire() = lock.withLock { users++ }

    /** Frees the model once nobody uses it any more. */
    suspend fun release() = lock.withLock {
        users--
        if (users == 0) closeTranscriber()
    }

    /**
     * Transcribes one phrase (mono PCM at [SPEECH_SAMPLE_RATE]) and returns its text.
     * Throws if the model can't be loaded or fails.
     */
    suspend fun transcribe(samples: FloatArray): String {
        if (gate.shouldPause()) {
            lock.withLock { closeTranscriber() }
            while (gate.shouldPause()) delay(pauseCheckMillis)
        }
        return lock.withLock {
            withContext(dispatcher) {
                val model = transcriber ?: createTranscriber().also { transcriber = it }
                try {
                    model.transcribe(samples)
                } catch (e: Exception) {
                    // The model may be broken now; load it again for the next phrase.
                    closeTranscriber()
                    throw e
                }
            }
        }
    }

    private fun closeTranscriber() {
        transcriber?.close()
        transcriber = null
    }

    private companion object {
        const val PAUSE_CHECK_MILLIS = 2_000L
    }
}
