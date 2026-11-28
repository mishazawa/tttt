package com.tttt.app.transcription

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Who is waiting for the model, which decides who gets it first. */
enum class TranscriptionPriority {
    /** Phrases of a recording, live or right after stop. The owner is waiting for them. */
    RECORDING,

    /** Whole recordings transcribed in the background. Only one such phrase is in line at a time. */
    BACKGROUND,
}

/**
 * Runs the model for everyone who needs it: the recording that is going on, recordings that
 * are finishing their queue after stop, and recordings recovered after a crash.
 *
 * There is one model in memory at a time, and one phrase is transcribed at a time, in the order
 * the callers asked (the lock is fair). [TranscriptionPriority.BACKGROUND] phrases also queue
 * among themselves first, so at most one of them is running or in line for the model: however
 * many old notes are being transcribed, a recording's phrase waits for at most one background
 * phrase (≤ [MAX_PHRASE_SECONDS] of audio), and recording phrases get at least every other
 * turn. The model is loaded on the first phrase and freed when the last user calls [release],
 * because it holds about 150 MB.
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

    /** Background phrases wait here, so that only one of them at a time is in line for [lock]. */
    private val backgroundLine = Mutex()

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
    suspend fun transcribe(
        samples: FloatArray,
        priority: TranscriptionPriority = TranscriptionPriority.RECORDING,
    ): String {
        if (gate.shouldPause()) {
            lock.withLock { closeTranscriber() }
            while (gate.shouldPause()) delay(pauseCheckMillis)
        }
        return withModelTurn(priority) {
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

    /** Runs [block] holding the lock; background phrases first get their turn among themselves. */
    private suspend fun <T> withModelTurn(priority: TranscriptionPriority, block: suspend () -> T): T =
        when (priority) {
            TranscriptionPriority.RECORDING -> lock.withLock { block() }
            TranscriptionPriority.BACKGROUND -> backgroundLine.withLock { lock.withLock { block() } }
        }

    private fun closeTranscriber() {
        transcriber?.close()
        transcriber = null
    }

    private companion object {
        const val PAUSE_CHECK_MILLIS = 2_000L
    }
}
