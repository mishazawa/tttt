package com.tttt.app.recording

import android.util.Log
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration

/** What recovery does with one note, decided by [planRecovery]. */
sealed interface RecoveryAction {
    /** The note is complete. */
    data object None : RecoveryAction

    /** Nothing usable was recorded (no audio at all, or less than a second): the note goes. */
    data object Delete : RecoveryAction

    /** The note was being transcribed, but the audio needed to do it again is gone. */
    data object MarkFailed : RecoveryAction

    /**
     * The PCM of the note is still there: the recording, or its transcription, was cut off.
     *
     * @property encodeAudio the m4a is missing and has to be made from the PCM.
     * @property duration the real length, when the note's own one may be out of date.
     * @property transcribe whether to transcribe the whole PCM now.
     * @property newStatus the status to set when not transcribing; null keeps the current one.
     */
    data class Finish(
        val encodeAudio: Boolean,
        val duration: Duration?,
        val transcribe: Boolean,
        val newStatus: TranscriptionStatus?,
    ) : RecoveryAction
}

/**
 * Decides what to do with [note] after the app was killed.
 *
 * @param pcmSamples length of its PCM file, or null if there is none.
 * @param audioExists whether its complete m4a exists.
 */
fun planRecovery(note: Note, pcmSamples: Long?, audioExists: Boolean, modelReady: Boolean): RecoveryAction {
    if (pcmSamples == null) {
        return when {
            // Killed before the first audio reached the disk.
            !audioExists && note.duration.isZero -> RecoveryAction.Delete
            note.transcriptionStatus == TranscriptionStatus.TRANSCRIBING -> RecoveryAction.MarkFailed
            else -> RecoveryAction.None
        }
    }
    if (!audioExists && isTooShort(pcmSamples)) return RecoveryAction.Delete

    val wasTranscribing = note.transcriptionStatus == TranscriptionStatus.TRANSCRIBING
    return RecoveryAction.Finish(
        encodeAudio = !audioExists,
        duration = if (audioExists) null else durationOfSamples(pcmSamples),
        transcribe = wasTranscribing && modelReady,
        newStatus = if (wasTranscribing && !modelReady) TranscriptionStatus.WAITING_FOR_MODEL else null,
    )
}

/**
 * Turns what was left by a killed app into proper notes: makes the missing m4a from the PCM,
 * fixes the duration, transcribes recordings whose transcription was cut off, and deletes
 * notes with nothing usable. See [planRecovery].
 *
 * @param transcribe transcribes a recording's whole PCM file.
 */
internal class RecordingRecovery(
    private val noteRepository: NoteRepository,
    private val storage: RecordingStorage,
    private val transcribe: suspend (RecordingFiles) -> String,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun recover(notes: List<Note>, modelReady: Boolean) {
        for (note in notes) {
            val files = RecordingFiles(File(note.audioPath))
            val (pcmSamples, audioExists) = withContext(ioDispatcher) {
                (if (files.pcm.exists()) pcmSampleCount(files.pcm) else null) to files.audio.exists()
            }
            when (val action = planRecovery(note, pcmSamples, audioExists, modelReady)) {
                RecoveryAction.None -> Unit
                RecoveryAction.Delete -> {
                    noteRepository.delete(note.id)
                    withContext(ioDispatcher) { files.deleteWorkFiles() }
                }
                RecoveryAction.MarkFailed ->
                    noteRepository.updateTranscriptionStatus(note.id, TranscriptionStatus.ERROR)
                is RecoveryAction.Finish -> finish(note, files, action)
            }
        }
    }

    private suspend fun finish(note: Note, files: RecordingFiles, action: RecoveryAction.Finish) {
        Log.i(TAG, "Recovering note ${note.id}: $action")
        if (action.encodeAudio) {
            files.partialAudio.delete()
            if (!withContext(ioDispatcher) { storage.encodeFromPcm(files) }) {
                Log.w(TAG, "Couldn't make the m4a of note ${note.id}, trying again next time")
                return
            }
        }
        action.duration?.let { noteRepository.updateDuration(note.id, it) }
        action.newStatus?.let { noteRepository.updateTranscriptionStatus(note.id, it) }
        if (action.transcribe) {
            try {
                noteRepository.saveTranscription(note.id, transcribe(files), TranscriptionStatus.DONE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Transcribing note ${note.id} failed", e)
                noteRepository.updateTranscriptionStatus(note.id, TranscriptionStatus.ERROR)
            }
        }
        withContext(ioDispatcher) { files.deleteWorkFiles() }
    }

    private companion object {
        const val TAG = "RecordingRecovery"
    }
}
