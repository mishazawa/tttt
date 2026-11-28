package com.tttt.app.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTranscriptTest {
    @Test
    fun queuedPhraseHasNoTextYet() {
        val transcript = LiveTranscript().queued(id = 0)
        assertEquals(listOf(LivePhrase(0, null)), transcript.phrases)
        assertTrue(transcript.hasQueuedPhrases)
        assertEquals("", transcript.text)
    }

    @Test
    fun textJoinsTranscribedPhrasesInRecordingOrder() {
        val transcript = LiveTranscript()
            .queued(id = 16_000)
            .queued(id = 0)
            .transcribed(id = 16_000, text = "друга")
            .transcribed(id = 0, text = " Перша, ")
        assertEquals("Перша, друга", transcript.text)
        assertFalse(transcript.hasQueuedPhrases)
    }

    @Test
    fun phraseWithoutWordsIsDropped() {
        val transcript = LiveTranscript().queued(id = 0).queued(id = 10).transcribed(id = 0, text = "  ")
        assertEquals(listOf(LivePhrase(10, null)), transcript.phrases)
    }

    @Test
    fun failureDropsThePhraseAndMarksTheTranscript() {
        val transcript = LiveTranscript()
            .queued(id = 0)
            .queued(id = 10)
            .transcribed(id = 0, text = "раз")
            .failedOn(id = 10)
        assertEquals("раз", transcript.text)
        assertTrue(transcript.failed)
    }
}
