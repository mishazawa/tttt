package com.tttt.app.recording

/** Opens the microphone. */
fun interface Microphone {
    fun open(): MicrophoneResult
}

sealed interface MicrophoneResult {
    data class Opened(val input: AudioInput) : MicrophoneResult

    /** Another app (or a phone call) is using the microphone. */
    data object Busy : MicrophoneResult

    /** The microphone can't be used for another reason, e.g. the permission is missing. */
    data object Failed : MicrophoneResult
}

/** Audio coming in from the microphone: 16-bit mono PCM at the speech sample rate. */
interface AudioInput : AutoCloseable {
    /**
     * Blocks until audio is there, fills [buffer] from the start and returns how many samples
     * it got, or -1 if the microphone stopped delivering audio.
     */
    fun read(buffer: ShortArray): Int

    /**
     * True when recording has to stop: a phone call started, or the system took the microphone
     * away from the app. Asked about twice a second.
     */
    fun isInterrupted(): Boolean
}
