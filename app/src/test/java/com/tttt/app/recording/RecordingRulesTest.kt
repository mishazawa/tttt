package com.tttt.app.recording

import com.tttt.app.data.note.TranscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class RecordingRulesTest {
    @Test
    fun underOneSecondIsTooShort() {
        assertTrue(isTooShort(15_999))
        assertFalse(isTooShort(16_000))
    }

    @Test
    fun durationComesFromTheSampleCount() {
        assertEquals(Duration.ofMillis(2_500), durationOfSamples(40_000))
    }

    @Test
    fun failedTranscriptGetsTheErrorStatus() {
        assertEquals(TranscriptionStatus.DONE, finalStatus(LiveTranscript()))
        assertEquals(TranscriptionStatus.ERROR, finalStatus(LiveTranscript(failed = true)))
    }
}
