package com.tttt.app.data.note

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The single place that reads and writes notes and their recordings.
 *
 * @param recordingsDirectory where recordings are kept, inside the app's internal storage.
 */
class NoteRepository(
    private val noteDao: NoteDao,
    private val recordingsDirectory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** All notes, newest first. Emits again on every change. */
    val notes: Flow<List<Note>> = noteDao.observeAll()

    /** One note, or null once it's deleted. */
    fun note(id: Long): Flow<Note?> = noteDao.observe(id)

    suspend fun getNote(id: Long): Note? = noteDao.get(id)

    /** Notes with the given status, oldest first (e.g. the ones waiting for the model). */
    suspend fun notesWithStatus(status: TranscriptionStatus): List<Note> = noteDao.getWithStatus(status)

    /** Returns a new, not yet existing file for a recording that starts at [startedAt]. */
    suspend fun newRecordingFile(startedAt: Instant): File = withContext(ioDispatcher) {
        recordingsDirectory.mkdirs()
        val baseName = RECORDING_FILE_NAME.format(startedAt)
        var file = File(recordingsDirectory, "$baseName.m4a")
        var suffix = 1
        while (file.exists()) {
            file = File(recordingsDirectory, "$baseName-${suffix++}.m4a")
        }
        file
    }

    /** Saves a new note and returns its id. */
    suspend fun createNote(
        createdAt: Instant,
        duration: Duration,
        audioFile: File,
        transcriptionStatus: TranscriptionStatus,
        transcript: String = "",
    ): Long = noteDao.insert(
        Note(
            createdAt = createdAt,
            duration = duration,
            audioPath = audioFile.absolutePath,
            transcript = transcript,
            transcriptionStatus = transcriptionStatus,
        ),
    )

    suspend fun updateDuration(id: Long, duration: Duration) = noteDao.updateDuration(id, duration)

    /** Replaces the text. Used for manual edits, so the status stays as it is. */
    suspend fun updateTranscript(id: Long, transcript: String) = noteDao.updateTranscript(id, transcript)

    suspend fun updateTranscriptionStatus(id: Long, status: TranscriptionStatus) =
        noteDao.updateStatus(id, status)

    /** Stores the result of a transcription: the text and the status together. */
    suspend fun saveTranscription(id: Long, transcript: String, status: TranscriptionStatus) =
        noteDao.updateTranscriptAndStatus(id, transcript, status)

    /** Deletes the note and its recording for good. */
    suspend fun delete(id: Long) {
        val note = noteDao.get(id) ?: return
        noteDao.delete(id)
        withContext(ioDispatcher) { File(note.audioPath).delete() }
    }

    private companion object {
        val RECORDING_FILE_NAME: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)
    }
}
