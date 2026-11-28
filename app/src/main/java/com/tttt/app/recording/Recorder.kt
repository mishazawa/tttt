package com.tttt.app.recording

import android.util.Log
import com.tttt.app.data.model.ModelManager
import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.transcription.Phrase
import com.tttt.app.transcription.PhraseDetector
import com.tttt.app.transcription.TranscriptionWorker
import com.tttt.app.transcription.transcribeWholeRecording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Clock
import java.time.Duration

/** What the recording screen can do with the recorder. */
interface RecordingController {
    val state: StateFlow<RecorderState>

    /** Starts a new recording, unless one is starting or going on already. */
    fun start()

    /** Stops the recording that is going on, if any. */
    fun stop()
}

/**
 * Makes recordings: one at a time, app-wide, independent of any screen.
 *
 * A recording starts by creating its note (status "transcribing", or "waiting for the model"
 * when there's no model), so that a recording cut short by the app being killed can be found
 * and finished by [recoverInterruptedRecordings] on the next start. After stop the note is
 * complete right away, except for its transcript: the phrases still queued are transcribed in
 * the background (дорасшифровка), and only then is the joined text saved. A new recording can
 * start meanwhile; all recordings share one [TranscriptionWorker].
 *
 * @param keepAlive called when a recording starts, to keep the app running in the background
 *   (the foreground service) while [isWorking].
 */
class Recorder(
    private val scope: CoroutineScope,
    private val noteRepository: NoteRepository,
    private val modelManager: ModelManager,
    private val microphone: Microphone,
    private val storage: RecordingStorage,
    private val createPhraseDetector: () -> PhraseDetector,
    private val transcription: TranscriptionWorker,
    private val keepAlive: () -> Unit,
    private val ioDispatcher: CoroutineDispatcher,
    private val cpuDispatcher: CoroutineDispatcher,
    private val clock: Clock = Clock.systemUTC(),
) : RecordingController {

    private val _state = MutableStateFlow<RecorderState>(RecorderState.Idle)
    override val state: StateFlow<RecorderState> = _state.asStateFlow()

    /** Recordings that are going on or whose transcript isn't saved yet. */
    private var unfinished = 0
    private val _isWorking = MutableStateFlow(false)

    /**
     * True while there's a recording or a transcript to finish: the app must keep running.
     * Set at once by [start], before the foreground service is asked to watch it.
     */
    val isWorking: StateFlow<Boolean> = _isWorking.asStateFlow()

    /** Completed once recovery knows which notes it handles, so it never touches a new one. */
    private val recoveryStarted = CompletableDeferred<Unit>()

    @Volatile
    private var session: RecordingSession? = null

    @Volatile
    private var stopRequested = false

    override fun start() {
        val current = _state.value
        if (current is RecorderState.Starting || current is RecorderState.Recording) return
        if (!_state.compareAndSet(current, RecorderState.Starting)) return
        stopRequested = false
        changeUnfinished(+1)
        keepAlive()
        scope.launch {
            try {
                record()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Whatever was recorded is still on disk; recovery finishes it on the next start.
                Log.e(TAG, "Recording failed", e)
                _state.update { if (it is RecorderState.Ended) it else RecorderState.Ended(RecordingOutcome.Failed) }
            } finally {
                changeUnfinished(-1)
            }
        }
    }

    override fun stop() {
        stopRequested = true
        session?.stop()
        _state.update { if (it is RecorderState.Recording) it.copy(isStopping = true) else it }
    }

    /**
     * Finishes the recordings that were cut off when the app was killed: makes their m4a and
     * transcribes them. Call once when the app starts; recording waits until it has begun.
     */
    fun recoverInterruptedRecordings(): Job = scope.launch {
        val recovery = RecordingRecovery(
            noteRepository = noteRepository,
            storage = storage,
            transcribe = ::transcribeRecovered,
            ioDispatcher = ioDispatcher,
        )
        try {
            val modelReady = modelManager.state.first() == ModelState.Ready
            val notes = noteRepository.notes.first()
            recoveryStarted.complete(Unit)
            recovery.recover(notes, modelReady)
        } finally {
            recoveryStarted.complete(Unit)
        }
    }

    private suspend fun record() {
        recoveryStarted.await()
        val transcribing = modelManager.state.first() == ModelState.Ready
        val input = when (val result = withContext(ioDispatcher) { microphone.open() }) {
            is MicrophoneResult.Opened -> result.input
            MicrophoneResult.Busy -> return end(RecordingOutcome.MicrophoneBusy)
            MicrophoneResult.Failed -> return end(RecordingOutcome.Failed)
        }
        // The microphone and the detector are freed as soon as the audio ends, not after the queue.
        val recorded = try {
            if (stopRequested) return end(RecordingOutcome.TooShort)
            val phraseDetector = if (transcribing) withContext(ioDispatcher) { createPhraseDetector() } else null
            try {
                record(input, phraseDetector)
            } finally {
                phraseDetector?.let { withContext(ioDispatcher) { it.close() } }
            }
        } finally {
            withContext(ioDispatcher) { input.close() }
        }
        recorded?.let { finish(it) }
    }

    /** A recording whose audio is complete; its phrases may still be transcribing. */
    private class Recorded(
        val noteId: Long,
        val files: RecordingFiles,
        val result: SessionResult,
        val transcript: StateFlow<LiveTranscript>,
        val transcribing: Job?,
    )

    /**
     * Records with [phraseDetector], or only the audio when it's null (no model). Returns null
     * if nothing could be recorded.
     */
    private suspend fun record(input: AudioInput, phraseDetector: PhraseDetector?): Recorded? {
        val transcribing = phraseDetector != null
        val startedAt = clock.instant()
        val files = RecordingFiles(noteRepository.newRecordingFile(startedAt))
        val noteId = noteRepository.createNote(
            createdAt = startedAt,
            duration = Duration.ZERO,
            audioFile = files.audio,
            transcriptionStatus = if (transcribing) {
                TranscriptionStatus.TRANSCRIBING
            } else {
                TranscriptionStatus.WAITING_FOR_MODEL
            },
        )
        val writer = try {
            withContext(ioDispatcher) { storage.startWriting(files) }
        } catch (e: IOException) {
            Log.w(TAG, "Can't create the recording files", e)
            noteRepository.delete(noteId)
            withContext(ioDispatcher) { files.deleteWorkFiles() }
            end(RecordingOutcome.Failed)
            return null
        }

        val transcript = MutableStateFlow(LiveTranscript())
        val phrases = Channel<Phrase>(Channel.UNLIMITED)
        val transcribingJob = if (transcribing) {
            scope.launch { transcribePhrases(noteId, phrases, transcript) }
        } else {
            null
        }
        var levels = LevelHistory.EMPTY
        val session = RecordingSession(
            input = input,
            writer = writer,
            phraseDetector = phraseDetector,
            ioDispatcher = ioDispatcher,
            cpuDispatcher = cpuDispatcher,
            onAudio = { samples, newLevels ->
                newLevels.forEach { levels += it }
                val snapshot = levels
                updateRecording(noteId) { it.copy(elapsed = durationOfSamples(samples), levels = snapshot) }
            },
            onPhrase = { phrase ->
                transcript.update { it.queued(phrase.startSample) }
                showPhrases(noteId, transcript)
                phrases.send(phrase)
            },
        )
        this.session = session
        _state.value = RecorderState.Recording(noteId, startedAt, isTranscribing = transcribing)
        if (stopRequested) stop()

        val result = try {
            session.run()
        } finally {
            this.session = null
            phrases.close()
        }
        return Recorded(noteId, files, result, transcript, transcribingJob)
    }

    /** Saves the note, or throws it away if it's too short, then waits for its transcript. */
    private suspend fun finish(recorded: Recorded) {
        val noteId = recorded.noteId
        if (isTooShort(recorded.result.samples)) {
            recorded.transcribing?.cancel()
            noteRepository.delete(noteId)
            withContext(ioDispatcher) { recorded.files.deleteWorkFiles() }
            return end(RecordingOutcome.TooShort)
        }
        noteRepository.updateDuration(noteId, durationOfSamples(recorded.result.samples))
        end(RecordingOutcome.Saved(noteId))

        // Дорасшифровка: the note is saved; its text follows once the queue is done.
        if (recorded.transcribing != null) {
            recorded.transcribing.join()
            val transcript = recorded.transcript.value
            noteRepository.saveTranscription(noteId, transcript.text, finalStatus(transcript))
        }
        // Without a complete m4a the PCM stays, and recovery makes the m4a on the next start.
        if (recorded.result.audioComplete) withContext(ioDispatcher) { recorded.files.deleteWorkFiles() }
    }

    private suspend fun transcribePhrases(
        noteId: Long,
        phrases: ReceiveChannel<Phrase>,
        transcript: MutableStateFlow<LiveTranscript>,
    ) {
        transcription.acquire()
        try {
            for (phrase in phrases) {
                try {
                    val text = transcription.transcribe(phrase.samples)
                    transcript.update { it.transcribed(phrase.startSample, text) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Transcribing a phrase failed", e)
                    transcript.update { it.failedOn(phrase.startSample) }
                }
                showPhrases(noteId, transcript)
            }
        } finally {
            withContext(NonCancellable) { transcription.release() }
        }
    }

    private suspend fun transcribeRecovered(files: RecordingFiles): String {
        transcription.acquire()
        try {
            val detector = withContext(ioDispatcher) { createPhraseDetector() }
            try {
                return PcmFileReader(files.pcm).use { source ->
                    transcribeWholeRecording(source, detector, transcription, ioDispatcher)
                }
            } finally {
                withContext(ioDispatcher) { detector.close() }
            }
        } finally {
            withContext(NonCancellable) { transcription.release() }
        }
    }

    private fun showPhrases(noteId: Long, transcript: StateFlow<LiveTranscript>) =
        updateRecording(noteId) { it.copy(phrases = transcript.value.phrases) }

    private inline fun updateRecording(noteId: Long, crossinline change: (RecorderState.Recording) -> RecorderState) {
        _state.update { if (it is RecorderState.Recording && it.noteId == noteId) change(it) else it }
    }

    private fun changeUnfinished(by: Int) = synchronized(this) {
        unfinished += by
        _isWorking.value = unfinished > 0
    }

    private fun end(outcome: RecordingOutcome) {
        _state.value = RecorderState.Ended(outcome)
    }

    private companion object {
        const val TAG = "Recorder"
    }
}
