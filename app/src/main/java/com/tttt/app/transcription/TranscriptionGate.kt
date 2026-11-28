package com.tttt.app.transcription

/**
 * Says when transcription has to wait because the phone is too hot or short of memory.
 * Recording never waits for it; only the model does.
 */
fun interface TranscriptionGate {
    /** True while the model should not run. Asked before every phrase. */
    fun shouldPause(): Boolean
}
