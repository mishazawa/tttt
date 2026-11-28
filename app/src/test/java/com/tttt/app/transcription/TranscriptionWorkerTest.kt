package com.tttt.app.transcription

import com.tttt.app.testing.FakeTranscriber
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranscriptionWorkerTest {
    private val created = mutableListOf<FakeTranscriber>()
    private var paused = false

    private fun TestScope.worker(texts: List<String> = listOf("раз", "два"), failOn: Set<Int> = emptySet()) =
        TranscriptionWorker(
            // Only the first model loaded fails, so a reloaded one works.
            createTranscriber = {
                FakeTranscriber(texts, if (created.isEmpty()) failOn else emptySet()).also { created += it }
            },
            gate = { paused },
            dispatcher = StandardTestDispatcher(testScheduler),
            pauseCheckMillis = 1_000,
        )

    @Test
    fun loadsTheModelOnceForAllPhrases() = runTest {
        val worker = worker()
        worker.acquire()
        assertTrue(created.isEmpty())

        assertEquals("раз", worker.transcribe(FloatArray(10)))
        assertEquals("два", worker.transcribe(FloatArray(10)))
        assertEquals(1, created.size)
    }

    @Test
    fun freesTheModelWhenTheLastUserIsDone() = runTest {
        val worker = worker()
        worker.acquire()
        worker.acquire()
        worker.transcribe(FloatArray(10))

        worker.release()
        assertFalse(created.single().closed)
        worker.release()
        assertTrue(created.single().closed)
    }

    @Test
    fun waitsWithoutTheModelWhileThePhoneIsUnderPressure() = runTest {
        val worker = worker()
        worker.acquire()
        worker.transcribe(FloatArray(10))
        paused = true
        val text = async { worker.transcribe(FloatArray(10)) }

        advanceTimeBy(5_000)
        runCurrent()
        assertFalse(text.isCompleted)
        assertTrue(created.single().closed)

        paused = false
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals("раз", text.await())
        assertEquals(2, created.size)
    }

    @Test
    fun reloadsTheModelAfterAFailure() = runTest {
        val worker = worker(failOn = setOf(0))
        worker.acquire()

        val failure = runCatching { worker.transcribe(FloatArray(10)) }
        assertTrue(failure.isFailure)
        assertTrue(created.single().closed)

        worker.transcribe(FloatArray(10))
        assertEquals(2, created.size)
    }

    @Test
    fun recordingPhrasesWaitForAtMostOneBackgroundPhrase() = runTest {
        val worker = worker(texts = listOf("1", "2", "3", "4"))
        worker.acquire()

        // Three phrases of old notes ask first; the recording's phrase asks last.
        val background = List(3) { async { worker.transcribe(FloatArray(10), TranscriptionPriority.BACKGROUND) } }
        val recording = async { worker.transcribe(FloatArray(10), TranscriptionPriority.RECORDING) }

        // Only the background phrase already running goes before it.
        assertEquals("2", recording.await())
        assertEquals(listOf("1", "3", "4"), background.awaitAll())
    }
}
