package com.tttt.app.recording

import java.time.Duration
import java.time.Instant

/** What the recorder is doing, for the recording screen and the notification. */
sealed interface RecorderState {
    /** Nothing has been recorded since the app started. */
    data object Idle : RecorderState

    /** Opening the microphone. */
    data object Starting : RecorderState

    /**
     * Recording into note [noteId].
     *
     * @property startedAt wall-clock time the recording started, for the notification's timer.
     * @property elapsed how much audio has been recorded.
     * @property levels microphone levels so far, [LevelMeter.SAMPLES_PER_LEVEL] samples each.
     * @property phrases transcribed and queued phrases, empty if [isTranscribing] is false.
     * @property isTranscribing false when the model isn't downloaded: only audio is recorded.
     * @property isStopping stop was asked for and the files are being completed.
     */
    data class Recording(
        val noteId: Long,
        val startedAt: Instant,
        val elapsed: Duration = Duration.ZERO,
        val levels: LevelHistory = LevelHistory.EMPTY,
        val phrases: List<LivePhrase> = emptyList(),
        val isTranscribing: Boolean,
        val isStopping: Boolean = false,
    ) : RecorderState

    /** The last recording is over. Its queue may still be transcribing in the background. */
    data class Ended(val outcome: RecordingOutcome) : RecorderState
}

sealed interface RecordingOutcome {
    /** The recording is note [noteId]. */
    data class Saved(val noteId: Long) : RecordingOutcome

    /** Shorter than [MIN_RECORDING_SAMPLES]: thrown away. */
    data object TooShort : RecordingOutcome

    /** Another app or a call holds the microphone; nothing was recorded. */
    data object MicrophoneBusy : RecordingOutcome

    /** Recording couldn't start (no permission, no storage, …). */
    data object Failed : RecordingOutcome
}
