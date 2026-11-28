package com.tttt.app.ui.recording

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tttt.app.TtttApplication
import com.tttt.app.recording.LevelHistory
import com.tttt.app.recording.LivePhrase
import com.tttt.app.recording.RecorderState
import com.tttt.app.recording.RecordingController
import com.tttt.app.recording.RecordingOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Duration

/**
 * Everything the recording screen draws.
 *
 * @property phrases the live transcript; a phrase without text is still queued.
 * @property isTranscribing false when there's no model, so no phrases will come.
 * @property exit where to go once the recording is over; null while the screen stays.
 */
data class RecordingUiState(
    val phase: RecordingPhase = RecordingPhase.STARTING,
    val elapsed: Duration = Duration.ZERO,
    val levels: LevelHistory = LevelHistory.EMPTY,
    val phrases: List<LivePhrase> = emptyList(),
    val isTranscribing: Boolean = true,
    val exit: RecordingExit? = null,
)

enum class RecordingPhase {
    STARTING,
    RECORDING,

    /** Stop was pressed; the files are being completed. */
    STOPPING,
    MICROPHONE_BUSY,
    FAILED,
}

sealed interface RecordingExit {
    /** The recording was saved: open its note. */
    data class ToNote(val noteId: Long) : RecordingExit

    /** Nothing to show (too short, or the recording ended while the app was gone). */
    data object Back : RecordingExit
}

/**
 * Starts a recording when the screen opens and shows it until it's stopped. If a recording is
 * already going on (the app was reopened from the notification), it shows that one instead.
 */
class RecordingViewModel(
    private val recorder: RecordingController,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val uiState: StateFlow<RecordingUiState>

    init {
        val state = recorder.state.value
        val isGoingOn = state is RecorderState.Starting || state is RecorderState.Recording
        val startedBefore = savedStateHandle.get<Boolean>(KEY_STARTED) == true
        uiState = if (!isGoingOn && startedBefore) {
            // The screen is restored after the app was killed; its recording is over.
            MutableStateFlow(RecordingUiState(exit = RecordingExit.Back))
        } else {
            if (!isGoingOn) recorder.start()
            savedStateHandle[KEY_STARTED] = true
            recorder.state
                .map { it.toUiState() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), recorder.state.value.toUiState())
        }
    }

    /** The stop button and Back both stop the recording. */
    fun onStopClick() = recorder.stop()

    companion object {
        private const val KEY_STARTED = "started"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TtttApplication).container
                RecordingViewModel(container.recorder, createSavedStateHandle())
            }
        }
    }
}

internal fun RecorderState.toUiState(): RecordingUiState = when (this) {
    RecorderState.Idle, RecorderState.Starting -> RecordingUiState(phase = RecordingPhase.STARTING)
    is RecorderState.Recording -> RecordingUiState(
        phase = if (isStopping) RecordingPhase.STOPPING else RecordingPhase.RECORDING,
        elapsed = elapsed,
        levels = levels,
        phrases = phrases,
        isTranscribing = isTranscribing,
    )
    is RecorderState.Ended -> when (outcome) {
        is RecordingOutcome.Saved -> RecordingUiState(
            phase = RecordingPhase.STOPPING,
            exit = RecordingExit.ToNote(outcome.noteId),
        )
        RecordingOutcome.TooShort -> RecordingUiState(phase = RecordingPhase.STOPPING, exit = RecordingExit.Back)
        RecordingOutcome.MicrophoneBusy -> RecordingUiState(phase = RecordingPhase.MICROPHONE_BUSY)
        RecordingOutcome.Failed -> RecordingUiState(phase = RecordingPhase.FAILED)
    }
}
