package com.tttt.app.recording

import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.testing.FakeAudioInput
import com.tttt.app.testing.FakeMicrophone
import com.tttt.app.testing.FakeModelManager
import com.tttt.app.testing.FakeNoteDao
import com.tttt.app.testing.FakePhraseDetector
import com.tttt.app.testing.FakeRecordingStorage
import com.tttt.app.testing.FakeTranscriber
import com.tttt.app.transcription.TranscriptionWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class RecorderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val startedAt = Instant.parse("2026-11-28T10:00:00Z")
    private lateinit var repository: NoteRepository
    private val modelManager = FakeModelManager(ModelState.Ready)
    private val storage = FakeRecordingStorage()
    private val transcribers = mutableListOf<FakeTranscriber>()
    private val detectors = mutableListOf<FakePhraseDetector>()
    private var phraseTexts = listOf("Перша фраза.", "Друга.", "Третя.")
    private var failingPhrases = emptySet<Int>()
    private var keepAliveCalls = 0
    private var transcriptionPaused = false

    /** Counts phrases across transcribers, as the model is loaded again after a failure. */
    private val phraseCounter = FakeTranscriber.Counter()

    /** Microphone audio of the next recording; set by each test. */
    private var microphone: () -> MicrophoneResult = { MicrophoneResult.Failed }

    /**
     * Where the recorder's work runs. Not the test's background scope: advanceUntilIdle()
     * doesn't run background work.
     */
    private val recorderJob = SupervisorJob()

    @After
    fun cancelRecorderWork() = recorderJob.cancel()

    private fun TestScope.recorderScope(): CoroutineScope {
        val dispatcher = StandardTestDispatcher(testScheduler)
        // The repository's file work must run on the test's scheduler too.
        if (!::repository.isInitialized) repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder(), dispatcher)
        return CoroutineScope(dispatcher + recorderJob)
    }

    private fun TestScope.recorder(): Recorder {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return Recorder(
            scope = recorderScope(),
            noteRepository = repository,
            modelManager = modelManager,
            microphone = FakeMicrophone { microphone() },
            storage = storage,
            createPhraseDetector = { FakePhraseDetector(phraseSamples = SECOND).also { detectors += it } },
            transcription = TranscriptionWorker(
                createTranscriber = {
                    FakeTranscriber(phraseTexts, failingPhrases, phraseCounter).also { transcribers += it }
                },
                gate = { transcriptionPaused },
                dispatcher = dispatcher,
            ),
            keepAlive = { keepAliveCalls++ },
            ioDispatcher = dispatcher,
            cpuDispatcher = dispatcher,
            clock = Clock.fixed(startedAt, ZoneOffset.UTC),
        ).also { it.recoverInterruptedRecordings() }
    }

    private suspend fun onlyNote(): Note = repository.notes.first().single()

    private fun Note.files() = RecordingFiles(File(audioPath))

    @Test
    fun recordingBecomesANoteWithTheJoinedPhrases() = runTest {
        val input = FakeAudioInput(samples = 3 * SECOND)
        microphone = { MicrophoneResult.Opened(input) }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        val note = onlyNote()
        assertEquals(RecorderState.Ended(RecordingOutcome.Saved(note.id)), recorder.state.value)
        assertEquals(startedAt, note.createdAt)
        assertEquals(Duration.ofSeconds(3), note.duration)
        assertEquals(TranscriptionStatus.DONE, note.transcriptionStatus)
        assertEquals("Перша фраза. Друга. Третя.", note.transcript)
        assertTrue(note.files().audio.exists())
        assertFalse(note.files().pcm.exists())
        assertTrue(input.closed)
        assertTrue(detectors.single().closed)
        assertEquals(1, keepAliveCalls)
        assertFalse(recorder.isWorking.value)
        assertTrue(transcribers.single().closed)
    }

    @Test
    fun queuedPhrasesAreFinishedAfterStop() = runTest {
        transcriptionPaused = true
        val input = FakeAudioInput(samples = 3 * SECOND)
        microphone = { MicrophoneResult.Opened(input) }
        val recorder = recorder()

        recorder.start()
        advanceTimeBy(10_000)
        runCurrent()

        // The note is saved and the microphone free, while its phrases still wait.
        val note = onlyNote()
        assertEquals(RecorderState.Ended(RecordingOutcome.Saved(note.id)), recorder.state.value)
        assertEquals(TranscriptionStatus.TRANSCRIBING, note.transcriptionStatus)
        assertTrue(input.closed)
        assertTrue(recorder.isWorking.value)

        transcriptionPaused = false
        advanceUntilIdle()
        assertEquals(TranscriptionStatus.DONE, onlyNote().transcriptionStatus)
        assertEquals("Перша фраза. Друга. Третя.", onlyNote().transcript)
        assertFalse(recorder.isWorking.value)
    }

    @Test
    fun withoutTheModelOnlyTheAudioIsRecorded() = runTest {
        modelManager.state.value = ModelState.Missing
        microphone = { MicrophoneResult.Opened(FakeAudioInput(samples = 3 * SECOND)) }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        val note = onlyNote()
        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, note.transcriptionStatus)
        assertEquals("", note.transcript)
        assertTrue(transcribers.isEmpty())
        assertTrue(note.files().audio.exists())
    }

    @Test
    fun recordingOfUnderASecondIsThrownAway() = runTest {
        microphone = { MicrophoneResult.Opened(FakeAudioInput(samples = SECOND / 2)) }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        assertEquals(RecorderState.Ended(RecordingOutcome.TooShort), recorder.state.value)
        assertTrue(repository.notes.first().isEmpty())
        assertTrue(temporaryFolder.root.walk().none { it.isFile })
    }

    @Test
    fun busyMicrophoneRecordsNothing() = runTest {
        microphone = { MicrophoneResult.Busy }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        assertEquals(RecorderState.Ended(RecordingOutcome.MicrophoneBusy), recorder.state.value)
        assertTrue(repository.notes.first().isEmpty())
        assertFalse(recorder.isWorking.value)
    }

    @Test
    fun stopEndsTheRecording() = runTest {
        lateinit var recorder: Recorder
        val input = FakeAudioInput(
            samples = 60 * SECOND,
            onRead = { delivered -> if (delivered >= 2 * SECOND) recorder.stop() },
        )
        microphone = { MicrophoneResult.Opened(input) }
        recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        val duration = onlyNote().duration
        assertTrue("$duration", duration >= Duration.ofSeconds(2) && duration < Duration.ofMillis(2_200))
    }

    @Test
    fun phoneCallStopsAndSavesTheRecording() = runTest {
        microphone = {
            MicrophoneResult.Opened(FakeAudioInput(samples = 60 * SECOND, interruptAfterSamples = 5 * SECOND))
        }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        val note = onlyNote()
        assertEquals(RecorderState.Ended(RecordingOutcome.Saved(note.id)), recorder.state.value)
        assertTrue(note.duration in Duration.ofSeconds(5)..Duration.ofSeconds(6))
        assertEquals(TranscriptionStatus.DONE, note.transcriptionStatus)
    }

    @Test
    fun fullStorageStopsAndSavesWhatWasWritten() = runTest {
        val fullStorage = FakeRecordingStorage(storageFullAfterSamples = 4L * SECOND)
        microphone = { MicrophoneResult.Opened(FakeAudioInput(samples = 60 * SECOND)) }
        val recorder = Recorder(
            scope = recorderScope(),
            noteRepository = repository,
            modelManager = modelManager,
            microphone = FakeMicrophone { microphone() },
            storage = fullStorage,
            createPhraseDetector = { FakePhraseDetector(phraseSamples = SECOND) },
            transcription = TranscriptionWorker(
                createTranscriber = { FakeTranscriber(phraseTexts) },
                gate = { false },
                dispatcher = StandardTestDispatcher(testScheduler),
            ),
            keepAlive = {},
            ioDispatcher = StandardTestDispatcher(testScheduler),
            cpuDispatcher = StandardTestDispatcher(testScheduler),
        ).also { it.recoverInterruptedRecordings() }

        recorder.start()
        advanceUntilIdle()

        val note = onlyNote()
        assertTrue(note.duration <= Duration.ofSeconds(4))
        assertTrue(note.duration > Duration.ofSeconds(3))
    }

    @Test
    fun failedPhraseGivesTheErrorStatusAndKeepsTheRest() = runTest {
        failingPhrases = setOf(1)
        microphone = { MicrophoneResult.Opened(FakeAudioInput(samples = 3 * SECOND)) }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        val note = onlyNote()
        assertEquals(TranscriptionStatus.ERROR, note.transcriptionStatus)
        assertEquals("Перша фраза. Третя.", note.transcript)
    }

    @Test
    fun pcmIsKeptWhenTheM4aIsIncomplete() = runTest {
        storage.liveEncodingWorks = false
        microphone = { MicrophoneResult.Opened(FakeAudioInput(samples = 3 * SECOND)) }
        val recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        assertTrue(onlyNote().files().pcm.exists())
    }

    @Test
    fun recordingShowsItsLevelsWhileItGoesOn() = runTest {
        lateinit var recorder: Recorder
        val seen = mutableListOf<RecorderState>()
        val input = FakeAudioInput(
            samples = 3 * SECOND,
            onRead = { seen += recorder.state.value },
        )
        microphone = { MicrophoneResult.Opened(input) }
        recorder = recorder()

        recorder.start()
        assertEquals(RecorderState.Starting, recorder.state.value)
        advanceUntilIdle()

        val last = seen.filterIsInstance<RecorderState.Recording>().last()
        assertTrue(last.isTranscribing)
        // Seen before the read that finds the end: 3 s are 37 whole levels of 80 ms.
        assertEquals(37, last.levels.size)
        assertEquals(Duration.ofSeconds(3), last.elapsed)
    }

    @Test
    fun secondStartWhileRecordingIsIgnored() = runTest {
        lateinit var recorder: Recorder
        microphone = {
            MicrophoneResult.Opened(FakeAudioInput(samples = 2 * SECOND, onRead = { recorder.start() }))
        }
        recorder = recorder()

        recorder.start()
        advanceUntilIdle()

        assertEquals(1, repository.notes.first().size)
        assertEquals(1, keepAliveCalls)
    }

    private companion object {
        const val SECOND = 16_000
    }
}
