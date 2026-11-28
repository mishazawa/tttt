package com.tttt.app.transcription

import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.testing.FakeNoteDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundTranscriptionTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val modelState = MutableStateFlow<ModelState>(ModelState.Ready)
    private val scheduled = mutableListOf<TranscriptionRequest>()
    private val recordingSaved = MutableSharedFlow<Unit>()

    /** Audio paths of recordings that are still going on. */
    private val recordingsGoingOn = mutableSetOf<String>()

    /** Note id → the status it had while its recording was being transcribed. */
    private val statusWhileTranscribing = mutableMapOf<Long, TranscriptionStatus>()

    private lateinit var repository: NoteRepository

    private fun TestScope.backgroundTranscription(
        transcribe: suspend (Note) -> String = { note -> "Текст ${note.id}" },
    ): BackgroundTranscription {
        repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder())
        return BackgroundTranscription(
            noteRepository = repository,
            modelState = modelState,
            isRecordingComplete = { note -> note.audioPath !in recordingsGoingOn },
            transcribeRecording = { note ->
                statusWhileTranscribing[note.id] = repository.getNote(note.id)!!.transcriptionStatus
                transcribe(note)
            },
            schedule = { scheduled += it },
        )
    }

    private suspend fun note(
        status: TranscriptionStatus,
        minutesAgo: Long,
        transcript: String = "",
        audioFile: File = File("note.m4a"),
    ): Long =
        repository.createNote(
            createdAt = Instant.parse("2026-11-28T12:00:00Z").minusSeconds(minutesAgo * 60),
            duration = Duration.ofSeconds(10),
            audioFile = audioFile,
            transcriptionStatus = status,
            transcript = transcript,
        )

    private suspend fun noteWith(id: Long) = repository.getNote(id)!!

    @Test
    fun schedulesWaitingNotesEachTimeTheModelBecomesReady() = runTest {
        modelState.value = ModelState.Missing
        val transcription = backgroundTranscription()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            transcription.transcribeWaitingNotesWhenModelReady(recordingSaved)
        }
        assertEquals(emptyList<TranscriptionRequest>(), scheduled)

        modelState.value = ModelState.Downloading(downloadedBytes = 1, totalBytes = 2)
        modelState.value = ModelState.Ready
        assertEquals(listOf(TranscriptionRequest.WaitingNotes), scheduled)
    }

    @Test
    fun schedulesWaitingNotesAtStartWhenTheModelIsReady() = runTest {
        val transcription = backgroundTranscription()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            transcription.transcribeWaitingNotesWhenModelReady(recordingSaved)
        }

        assertEquals(listOf(TranscriptionRequest.WaitingNotes), scheduled)
    }

    @Test
    fun transcribesWaitingNotesOldestFirst() = runTest {
        val order = mutableListOf<Long>()
        val transcription = backgroundTranscription { note -> order += note.id; "Текст ${note.id}" }
        val newer = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 1)
        val older = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 5)
        val done = note(TranscriptionStatus.DONE, minutesAgo = 3, transcript = "Своё")

        transcription.process(TranscriptionRequest.WaitingNotes)

        assertEquals(listOf(older, newer), order)
        assertEquals(TranscriptionStatus.TRANSCRIBING, statusWhileTranscribing[older])
        assertEquals("Текст $older", noteWith(older).transcript)
        assertEquals(TranscriptionStatus.DONE, noteWith(older).transcriptionStatus)
        assertEquals(TranscriptionStatus.DONE, noteWith(newer).transcriptionStatus)
        assertEquals("Своё", noteWith(done).transcript)
    }

    @Test
    fun waitingNotesKeepWaitingWithoutTheModel() = runTest {
        modelState.value = ModelState.Missing
        val transcription = backgroundTranscription()
        val id = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 1)

        transcription.process(TranscriptionRequest.WaitingNotes)

        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, noteWith(id).transcriptionStatus)
        assertTrue(statusWhileTranscribing.isEmpty())
    }

    @Test
    fun aFailedNoteIsMarkedAndTheNextOneStillTranscribed() = runTest {
        val transcription = backgroundTranscription { note ->
            check(note.audioPath != File("broken.m4a").absolutePath) { "Can't decode" }
            "Текст"
        }
        val broken = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 5, audioFile = File("broken.m4a"))
        val fine = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 1)

        transcription.process(TranscriptionRequest.WaitingNotes)

        assertEquals(TranscriptionStatus.ERROR, noteWith(broken).transcriptionStatus)
        assertEquals(TranscriptionStatus.DONE, noteWith(fine).transcriptionStatus)
    }

    @Test
    fun aStoppedTranscriptionLeavesTheNoteWaiting() = runTest {
        val transcription = backgroundTranscription { throw CancellationException("Stopped by the system") }
        val id = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 1)

        val result = runCatching { transcription.process(TranscriptionRequest.WaitingNotes) }

        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, noteWith(id).transcriptionStatus)
    }

    @Test
    fun retryWithTheModelTranscribesAgainAndReplacesTheText() = runTest {
        val transcription = backgroundTranscription { "Новый текст" }
        val id = note(TranscriptionStatus.ERROR, minutesAgo = 1, transcript = "Набрано руками")

        assertEquals(RetryOutcome.STARTED, transcription.retry(id))
        assertEquals(TranscriptionStatus.TRANSCRIBING, noteWith(id).transcriptionStatus)
        assertEquals(listOf(TranscriptionRequest.OneNote(id)), scheduled)

        transcription.process(scheduled.single())
        assertEquals("Новый текст", noteWith(id).transcript)
        assertEquals(TranscriptionStatus.DONE, noteWith(id).transcriptionStatus)
    }

    @Test
    fun retryWithoutTheModelWaitsForIt() = runTest {
        modelState.value = ModelState.Missing
        val transcription = backgroundTranscription()
        val id = note(TranscriptionStatus.ERROR, minutesAgo = 1)

        assertEquals(RetryOutcome.WAITING_FOR_MODEL, transcription.retry(id))
        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, noteWith(id).transcriptionStatus)

        modelState.value = ModelState.Ready
        transcription.process(TranscriptionRequest.WaitingNotes)
        assertEquals(TranscriptionStatus.DONE, noteWith(id).transcriptionStatus)
    }

    @Test
    fun aDeletedNoteIsSkipped() = runTest {
        val transcription = backgroundTranscription()

        transcription.process(TranscriptionRequest.OneNote(noteId = 42))

        assertTrue(statusWhileTranscribing.isEmpty())
    }

    @Test
    fun schedulesWaitingNotesWhenARecordingIsSavedWithTheModelReady() = runTest {
        modelState.value = ModelState.Missing
        val transcription = backgroundTranscription()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            transcription.transcribeWaitingNotesWhenModelReady(recordingSaved)
        }

        recordingSaved.emit(Unit)
        assertEquals(emptyList<TranscriptionRequest>(), scheduled)

        modelState.value = ModelState.Ready
        recordingSaved.emit(Unit)
        assertEquals(listOf(TranscriptionRequest.WaitingNotes, TranscriptionRequest.WaitingNotes), scheduled)
    }

    @Test
    fun aRecordingGoingOnIsLeftForLater() = runTest {
        val transcription = backgroundTranscription()
        val recording = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 0, audioFile = File("now.m4a"))
        recordingsGoingOn += File("now.m4a").absolutePath
        val older = note(TranscriptionStatus.WAITING_FOR_MODEL, minutesAgo = 5)

        transcription.process(TranscriptionRequest.WaitingNotes)

        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, noteWith(recording).transcriptionStatus)
        assertEquals(TranscriptionStatus.DONE, noteWith(older).transcriptionStatus)
    }
}
