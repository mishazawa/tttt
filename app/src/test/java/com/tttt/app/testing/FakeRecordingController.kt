package com.tttt.app.testing

import com.tttt.app.recording.RecorderState
import com.tttt.app.recording.RecordingController
import kotlinx.coroutines.flow.MutableStateFlow

/** Records the calls; tests move [state] by hand. */
class FakeRecordingController(initialState: RecorderState = RecorderState.Idle) : RecordingController {
    override val state = MutableStateFlow(initialState)
    var starts = 0
        private set
    var stops = 0
        private set

    override fun start() {
        starts++
        state.value = RecorderState.Starting
    }

    override fun stop() {
        stops++
    }
}
