package com.tttt.app.recording

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PcmFileTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun readsBackWhatWasWritten() {
        val file = temporaryFolder.newFile("a.pcm")
        PcmFileWriter(file, syncEverySamples = 2).use { writer ->
            writer.write(shortArrayOf(1, -2, 3))
            writer.write(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE, 9), count = 2)
        }
        assertEquals(5L, pcmSampleCount(file))

        val buffer = ShortArray(3)
        PcmFileReader(file).use { reader ->
            assertEquals(3, reader.read(buffer))
            assertArrayEquals(shortArrayOf(1, -2, 3), buffer)
            assertEquals(2, reader.read(buffer))
            assertArrayEquals(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE), buffer.copyOf(2))
            assertEquals(-1, reader.read(buffer))
        }
    }

    @Test
    fun writingAppendsToAnExistingFile() {
        val file = temporaryFolder.newFile("b.pcm")
        PcmFileWriter(file).use { it.write(shortArrayOf(1, 2)) }
        PcmFileWriter(file).use { it.write(shortArrayOf(3)) }
        assertEquals(3L, pcmSampleCount(file))
    }

    @Test
    fun workFilesSitNextToTheAudio() {
        val files = RecordingFiles(temporaryFolder.root.resolve("20261128-101530.m4a"))
        assertEquals("20261128-101530.pcm", files.pcm.name)
        assertEquals("20261128-101530.m4a.part", files.partialAudio.name)
    }
}
