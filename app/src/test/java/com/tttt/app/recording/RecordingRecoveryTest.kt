package com.tttt.app.recording

import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.testing.FakeNoteDao
import com.tttt.app.testing.FakeRecordingStorage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.Instant

class RecordingRecoveryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val createdAt = Instant.parse("2026-11-28T10:00:00Z")

    private fun note(status: TranscriptionStatus, duration: Duration = Duration.ZERO) =
        Note(id = 1, createdAt = createdAt, duration = duration, audioPath = "/a.m4a", transcriptionStatus = status)

    @Test
    fun completeNoteIsLeftAlone() {
        val action = planRecovery(note(TranscriptionStatus.DONE, Duration.ofSeconds(5)), null, true, modelReady = true)
        assertEquals(RecoveryAction.None, action)
    }

    @Test
    fun recordingKilledBeforeAnyAudioIsDeleted() {
        val action = planRecovery(note(TranscriptionStatus.TRANSCRIBING), null, false, modelReady = true)
        assertEquals(RecoveryAction.Delete, action)
    }

    @Test
    fun recordingOfUnderASecondIsDeleted() {
        val action = planRecovery(note(TranscriptionStatus.TRANSCRIBING), 8_000, false, modelReady = true)
        assertEquals(RecoveryAction.Delete, action)
    }

    @Test
    fun cutOffRecordingIsEncodedAndTranscribed() {
        val action = planRecovery(note(TranscriptionStatus.TRANSCRIBING), 48_000, false, modelReady = true)
        assertEquals(
            RecoveryAction.Finish(encodeAudio = true, duration = Duration.ofSeconds(3), transcribe = true, newStatus = null),
            action,
        )
    }

    @Test
    fun cutOffTranscriptionIsTranscribedAgainFromThePcm() {
        val note = note(TranscriptionStatus.TRANSCRIBING, Duration.ofSeconds(3))
        val action = planRecovery(note, 48_000, audioExists = true, modelReady = true)
        assertEquals(
            RecoveryAction.Finish(encodeAudio = false, duration = null, transcribe = true, newStatus = null),
            action,
        )
    }

    @Test
    fun withoutTheModelTheNoteWaitsForIt() {
        val action = planRecovery(note(TranscriptionStatus.TRANSCRIBING), 48_000, false, modelReady = false)
        assertEquals(
            RecoveryAction.Finish(
                encodeAudio = true,
                duration = Duration.ofSeconds(3),
                transcribe = false,
                newStatus = TranscriptionStatus.WAITING_FOR_MODEL,
            ),
            action,
        )
    }

    @Test
    fun recordingWithoutTheModelIsOnlyEncoded() {
        val action = planRecovery(note(TranscriptionStatus.WAITING_FOR_MODEL), 48_000, false, modelReady = true)
        assertEquals(
            RecoveryAction.Finish(encodeAudio = true, duration = Duration.ofSeconds(3), transcribe = false, newStatus = null),
            action,
        )
    }

    @Test
    fun transcribingWithoutAnyPcmLeftFails() {
        val note = note(TranscriptionStatus.TRANSCRIBING, Duration.ofSeconds(3))
        assertEquals(RecoveryAction.MarkFailed, planRecovery(note, null, audioExists = true, modelReady = true))
    }

    private fun TestScope.recovery(
        repository: NoteRepository,
        storage: FakeRecordingStorage,
        transcribe: suspend (RecordingFiles) -> String = { "Привіт, світ" },
    ) = RecordingRecovery(repository, storage, transcribe, StandardTestDispatcher(testScheduler))

    private suspend fun NoteRepository.recordingCutOffAfter(samples: Int, status: TranscriptionStatus): RecordingFiles {
        val files = RecordingFiles(newRecordingFile(createdAt))
        createNote(createdAt, Duration.ZERO, files.audio, status)
        PcmFileWriter(files.pcm).use { it.write(ShortArray(samples)) }
        files.partialAudio.writeText("unreadable")
        return files
    }

    @Test
    fun recoveredRecordingBecomesACompleteNote() = runTest {
        val repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder())
        val files = repository.recordingCutOffAfter(samples = 40_000, TranscriptionStatus.TRANSCRIBING)

        recovery(repository, FakeRecordingStorage()).recover(repository.notes.first(), modelReady = true)

        val note = repository.notes.first().single()
        assertEquals(TranscriptionStatus.DONE, note.transcriptionStatus)
        assertEquals("Привіт, світ", note.transcript)
        assertEquals(Duration.ofMillis(2_500), note.duration)
        assertTrue(files.audio.exists())
        assertFalse(files.pcm.exists())
        assertFalse(files.partialAudio.exists())
    }

    @Test
    fun failedTranscriptionGetsTheErrorStatus() = runTest {
        val repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder())
        repository.recordingCutOffAfter(samples = 40_000, TranscriptionStatus.TRANSCRIBING)

        recovery(repository, FakeRecordingStorage(), transcribe = { error("model failed") })
            .recover(repository.notes.first(), modelReady = true)

        assertEquals(TranscriptionStatus.ERROR, repository.notes.first().single().transcriptionStatus)
    }

    @Test
    fun pcmIsKeptWhenTheM4aCantBeMade() = runTest {
        val repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder())
        val files = repository.recordingCutOffAfter(samples = 40_000, TranscriptionStatus.TRANSCRIBING)

        recovery(repository, FakeRecordingStorage(encodeFromPcmWorks = false))
            .recover(repository.notes.first(), modelReady = true)

        val note = repository.notes.first().single()
        assertEquals(TranscriptionStatus.TRANSCRIBING, note.transcriptionStatus)
        assertTrue(files.pcm.exists())
    }

    @Test
    fun tooShortRecordingIsDeletedWithItsFiles() = runTest {
        val repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder())
        val files = repository.recordingCutOffAfter(samples = 8_000, TranscriptionStatus.WAITING_FOR_MODEL)

        recovery(repository, FakeRecordingStorage()).recover(repository.notes.first(), modelReady = true)

        assertNull(repository.notes.first().firstOrNull())
        assertFalse(files.pcm.exists())
        assertFalse(files.partialAudio.exists())
    }
}
