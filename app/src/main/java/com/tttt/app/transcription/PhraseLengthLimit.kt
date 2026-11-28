package com.tttt.app.transcription

/**
 * Decides when speech without a pause has to be cut into a phrase. Silero VAD only gets more
 * eager to find a pause after its max speech duration; it never cuts by itself.
 */
class PhraseLengthLimit(private val maxSamples: Int) {
    private var speechSamples = 0

    /**
     * Call after each window fed to the VAD. Returns true when the current phrase has reached
     * the limit and must be ended now.
     */
    fun afterWindow(windowSamples: Int, speechGoingOn: Boolean): Boolean {
        if (!speechGoingOn) {
            speechSamples = 0
            return false
        }
        speechSamples += windowSamples
        if (speechSamples < maxSamples) return false
        speechSamples = 0
        return true
    }
}
