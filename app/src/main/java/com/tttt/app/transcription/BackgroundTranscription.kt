package com.tttt.app.transcription

import android.util.Log
import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext

/** Work for [BackgroundTranscription.process]. */
sealed interface TranscriptionRequest {
    /** Every note that waits for the model, if the model is ready. */
    data object WaitingNotes : TranscriptionRequest

    /** One note's whole recording, again ("Retry" on the note screen). */
    data class OneNote(val noteId: Long) : TranscriptionRequest
}

/** What happens after asking to transcribe a note again. */
enum class RetryOutcome {
    /** The note is being transcribed. */
    STARTED,

    /** The model isn't downloaded: the note is transcribed once it is. */
    WAITING_FOR_MODEL,
}

/**
 * Transcribes notes' whole recordings in the background, one note at a time: the notes
 * recorded without the model (as soon as the model is ready) and the notes the owner asked to
 * transcribe again.
 *
 * [schedule] hands a [TranscriptionRequest] to WorkManager ([BackgroundTranscriptionWorker]),
 * which runs [process] for one request after another, even when the app is closed.
 *
 * @param isRecordingComplete whether the note's m4a is complete. A note recorded without the
 *   model waits from the moment its recording starts; it can't be transcribed before it ends.
 * @param transcribeRecording transcribes a note's whole recording and returns the text.
 */
class BackgroundTranscription(
    private val noteRepository: NoteRepository,
    private val modelState: Flow<ModelState>,
    private val isRecordingComplete: (Note) -> Boolean,
    private val transcribeRecording: suspend (Note) -> String,
    private val schedule: (TranscriptionRequest) -> Unit,
) {
    /**
     * Schedules the waiting notes each time the model becomes ready, right away if it is ready
     * already, and each time [recordingSaved] emits while it's ready (that recording may have
     * started before the model was there). Call it once when the app starts; it runs until
     * cancelled.
     */
    suspend fun transcribeWaitingNotesWhenModelReady(recordingSaved: Flow<Unit>) {
        val modelBecameReady = modelState
            .map { it == ModelState.Ready }
            .distinctUntilChanged()
            .filter { ready -> ready }
        val savedWithModel = recordingSaved.filter { modelState.first() == ModelState.Ready }
        merge(modelBecameReady, savedWithModel).collect { schedule(TranscriptionRequest.WaitingNotes) }
    }

    /**
     * Transcribes the note's whole recording again, replacing its text once that's done.
     * Without the model the note waits for it instead.
     */
    suspend fun retry(noteId: Long): RetryOutcome {
        if (modelState.first() == ModelState.Ready) {
            noteRepository.updateTranscriptionStatus(noteId, TranscriptionStatus.TRANSCRIBING)
            schedule(TranscriptionRequest.OneNote(noteId))
            return RetryOutcome.STARTED
        }
        noteRepository.updateTranscriptionStatus(noteId, TranscriptionStatus.WAITING_FOR_MODEL)
        // In case the model became ready right after the check above.
        schedule(TranscriptionRequest.WaitingNotes)
        return RetryOutcome.WAITING_FOR_MODEL
    }

    /** Does the work of one request. Not to be called for two requests at the same time. */
    suspend fun process(request: TranscriptionRequest) {
        when (request) {
            TranscriptionRequest.WaitingNotes -> transcribeWaitingNotes()
            is TranscriptionRequest.OneNote -> noteRepository.getNote(request.noteId)?.let { transcribe(it) }
        }
    }

    /**
     * Oldest first, skipping recordings that are still going on. Asks again after each note, so
     * notes that start waiting meanwhile are included.
     */
    private suspend fun transcribeWaitingNotes() {
        if (modelState.first() != ModelState.Ready) return
        while (true) {
            val note = noteRepository.notesWithStatus(TranscriptionStatus.WAITING_FOR_MODEL)
                .firstOrNull(isRecordingComplete) ?: return
            transcribe(note)
        }
    }

    private suspend fun transcribe(note: Note) {
        noteRepository.updateTranscriptionStatus(note.id, TranscriptionStatus.TRANSCRIBING)
        try {
            val transcript = transcribeRecording(note)
            noteRepository.saveTranscription(note.id, transcript, TranscriptionStatus.DONE)
        } catch (e: CancellationException) {
            // Stopped by the system. WorkManager runs the work again later; until then the note waits.
            withContext(NonCancellable) {
                noteRepository.updateTranscriptionStatus(note.id, TranscriptionStatus.WAITING_FOR_MODEL)
            }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Transcribing note ${note.id} failed", e)
            noteRepository.updateTranscriptionStatus(note.id, TranscriptionStatus.ERROR)
        }
    }

    private companion object {
        const val TAG = "BackgroundTranscription"
    }
}
