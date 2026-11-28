package com.tttt.app.data.note

import com.tttt.app.testing.FakeNoteDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.Instant

class NoteRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val startedAt = Instant.parse("2026-11-28T10:15:30Z")

    private fun newRepository() = NoteRepository(
        noteDao = FakeNoteDao(),
        recordingsDirectory = temporaryFolder.newFolder("recordings"),
    )

    @Test
    fun createdNoteHasEmptyTranscriptAndGivenStatus() = runTest {
        val repository = newRepository()
        val audio = repository.newRecordingFile(startedAt)

        val id = repository.createNote(startedAt, Duration.ofSeconds(5), audio, TranscriptionStatus.WAITING_FOR_MODEL)

        val note = repository.getNote(id)!!
        assertEquals("", note.transcript)
        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, note.transcriptionStatus)
        assertEquals(audio.absolutePath, note.audioPath)
    }

    @Test
    fun notesAreNewestFirst() = runTest {
        val repository = newRepository()
        val older = repository.createNote(startedAt, Duration.ZERO, temporaryFolder.newFile(), TranscriptionStatus.DONE)
        val newer = repository.createNote(
            startedAt.plusSeconds(60), Duration.ZERO, temporaryFolder.newFile(), TranscriptionStatus.DONE,
        )

        assertEquals(listOf(newer, older), repository.notes.first().map { it.id })
    }

    @Test
    fun manualEditKeepsStatus() = runTest {
        val repository = newRepository()
        val id = repository.createNote(startedAt, Duration.ZERO, temporaryFolder.newFile(), TranscriptionStatus.ERROR)

        repository.updateTranscript(id, "Поправленный текст")

        val note = repository.getNote(id)!!
        assertEquals("Поправленный текст", note.transcript)
        assertEquals(TranscriptionStatus.ERROR, note.transcriptionStatus)
    }

    @Test
    fun saveTranscriptionSetsTextAndStatus() = runTest {
        val repository = newRepository()
        val id = repository.createNote(
            startedAt, Duration.ZERO, temporaryFolder.newFile(), TranscriptionStatus.TRANSCRIBING,
        )

        repository.saveTranscription(id, "Готовый текст", TranscriptionStatus.DONE)

        assertEquals("Готовый текст", repository.getNote(id)!!.transcript)
        assertEquals(TranscriptionStatus.DONE, repository.getNote(id)!!.transcriptionStatus)
    }

    @Test
    fun deleteRemovesNoteAndRecording() = runTest {
        val repository = newRepository()
        val audio = repository.newRecordingFile(startedAt).apply { writeText("audio") }
        val id = repository.createNote(startedAt, Duration.ofSeconds(3), audio, TranscriptionStatus.DONE)

        repository.delete(id)

        assertNull(repository.getNote(id))
        assertFalse(audio.exists())
    }

    @Test
    fun newRecordingFileNeverReusesAnExistingFile() = runTest {
        val repository = newRepository()
        val first = repository.newRecordingFile(startedAt).apply { createNewFile() }

        val second = repository.newRecordingFile(startedAt)

        assertNotEquals(first, second)
        assertTrue(second.name.endsWith(".m4a"))
        assertFalse(second.exists())
    }
}
