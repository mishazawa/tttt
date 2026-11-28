package com.tttt.app.ui.recording

import androidx.lifecycle.SavedStateHandle
import com.tttt.app.recording.LevelHistory
import com.tttt.app.recording.LivePhrase
import com.tttt.app.recording.RecorderState
import com.tttt.app.recording.RecordingOutcome
import com.tttt.app.testing.FakeRecordingController
import com.tttt.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val startedAt = Instant.parse("2026-11-28T10:00:00Z")

    private fun TestScope.collect(viewModel: RecordingViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun startsARecordingWhenOpened() {
        val recorder = FakeRecordingController()
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())

        assertEquals(1, recorder.starts)
        assertEquals(RecordingPhase.STARTING, viewModel.uiState.value.phase)
    }

    @Test
    fun showsARecordingThatIsAlreadyGoingOn() {
        val recorder = FakeRecordingController(RecorderState.Recording(1, startedAt, isTranscribing = true))
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())

        assertEquals(0, recorder.starts)
        assertEquals(RecordingPhase.RECORDING, viewModel.uiState.value.phase)
    }

    @Test
    fun showsTimeLevelsAndPhrases() = runTest {
        val recorder = FakeRecordingController()
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())
        collect(viewModel)

        val phrases = listOf(LivePhrase(0, "Привіт"), LivePhrase(16_000, null))
        recorder.state.value = RecorderState.Recording(
            noteId = 1,
            startedAt = startedAt,
            elapsed = Duration.ofSeconds(2),
            levels = LevelHistory.of(0.2f, 0.4f),
            phrases = phrases,
            isTranscribing = true,
        )

        val uiState = viewModel.uiState.value
        assertEquals(RecordingPhase.RECORDING, uiState.phase)
        assertEquals(Duration.ofSeconds(2), uiState.elapsed)
        assertEquals(LevelHistory.of(0.2f, 0.4f), uiState.levels)
        assertEquals(phrases, uiState.phrases)
        assertNull(uiState.exit)
    }

    @Test
    fun stopClickStopsTheRecorder() = runTest {
        val recorder = FakeRecordingController()
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())
        collect(viewModel)

        viewModel.onStopClick()
        recorder.state.value = RecorderState.Recording(1, startedAt, isTranscribing = true, isStopping = true)

        assertEquals(1, recorder.stops)
        assertEquals(RecordingPhase.STOPPING, viewModel.uiState.value.phase)
    }

    @Test
    fun savedRecordingOpensItsNote() = runTest {
        val recorder = FakeRecordingController()
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())
        collect(viewModel)

        recorder.state.value = RecorderState.Ended(RecordingOutcome.Saved(noteId = 7))

        assertEquals(RecordingExit.ToNote(7), viewModel.uiState.value.exit)
    }

    @Test
    fun tooShortRecordingGoesBack() = runTest {
        val recorder = FakeRecordingController()
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())
        collect(viewModel)

        recorder.state.value = RecorderState.Ended(RecordingOutcome.TooShort)

        assertEquals(RecordingExit.Back, viewModel.uiState.value.exit)
    }

    @Test
    fun busyMicrophoneIsShown() = runTest {
        val recorder = FakeRecordingController()
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())
        collect(viewModel)

        recorder.state.value = RecorderState.Ended(RecordingOutcome.MicrophoneBusy)

        assertEquals(RecordingPhase.MICROPHONE_BUSY, viewModel.uiState.value.phase)
        assertNull(viewModel.uiState.value.exit)
    }

    @Test
    fun earlierRecordingDoesNotLeaveTheScreen() {
        val recorder = FakeRecordingController(RecorderState.Ended(RecordingOutcome.Saved(noteId = 3)))
        val viewModel = RecordingViewModel(recorder, SavedStateHandle())

        assertEquals(1, recorder.starts)
        assertNull(viewModel.uiState.value.exit)
    }

    @Test
    fun restoredScreenWhoseRecordingIsOverGoesBack() {
        val savedState = SavedStateHandle()
        RecordingViewModel(FakeRecordingController(), savedState)

        // The app was killed and the screen restored: the recorder knows nothing of a recording.
        val recorder = FakeRecordingController(RecorderState.Idle)
        val viewModel = RecordingViewModel(recorder, savedState)

        assertEquals(0, recorder.starts)
        assertEquals(RecordingExit.Back, viewModel.uiState.value.exit)
    }
}
