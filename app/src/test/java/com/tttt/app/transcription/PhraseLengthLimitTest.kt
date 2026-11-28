package com.tttt.app.transcription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PhraseLengthLimitTest {
    @Test
    fun cutsSpeechThatReachesTheLimit() {
        val limit = PhraseLengthLimit(maxSamples = 30)

        val cuts = List(7) { limit.afterWindow(windowSamples = 10, speechGoingOn = true) }

        assertEquals(listOf(false, false, true, false, false, true, false), cuts)
    }

    @Test
    fun pauseStartsTheCountAgain() {
        val limit = PhraseLengthLimit(maxSamples = 30)
        limit.afterWindow(10, speechGoingOn = true)
        limit.afterWindow(10, speechGoingOn = true)
        limit.afterWindow(10, speechGoingOn = false)

        assertFalse(limit.afterWindow(10, speechGoingOn = true))
        assertFalse(limit.afterWindow(10, speechGoingOn = true))
    }
}
