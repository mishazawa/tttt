package com.tttt.app.transcription

/** A recording's audio as 16-bit mono PCM at [SPEECH_SAMPLE_RATE], read piece by piece. */
interface PcmSource : AutoCloseable {
    /** Fills [buffer] from the start and returns how many samples it got, or -1 at the end. */
    fun read(buffer: ShortArray): Int
}
