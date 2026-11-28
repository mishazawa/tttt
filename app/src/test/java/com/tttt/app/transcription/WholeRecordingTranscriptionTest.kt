package com.tttt.app.transcription

import com.tttt.app.testing.FakePhraseDetector
import com.tttt.app.testing.FakeTranscriber
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WholeRecordingTranscriptionTest {
    /** [total] samples of silence, read in pieces of up to [pieceSize]. */
    private class SilentSource(private var total: Int) : PcmSource {
        override fun read(buffer: ShortArray): Int {
            if (total == 0) return -1
            val count = minOf(total, buffer.size)
            buffer.fill(0, 0, count)
            total -= count
            return count
        }

        override fun close() = Unit
    }

    @Test
    fun transcribesEveryPhraseAndJoinsTheText() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val worker = TranscriptionWorker(
            createTranscriber = { FakeTranscriber(listOf("Перша фраза.", "", "Третя.")) },
            gate = { false },
            dispatcher = dispatcher,
        )
        worker.acquire()

        // 2.5 s cut every second: two phrases and the half-second rest at the end.
        val text = transcribeWholeRecording(
            source = SilentSource(total = 40_000),
            phraseDetector = FakePhraseDetector(phraseSamples = 16_000),
            worker = worker,
            ioDispatcher = dispatcher,
        )

        assertEquals("Перша фраза. Третя.", text)
    }
}
