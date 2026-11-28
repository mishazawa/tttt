package com.tttt.app.transcription

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechPcmConverterTest {
    @Test
    fun passesSpeechFormatThrough() {
        val input = shortArrayOf(0, 100, -200, 32767, -32768)

        assertArrayEquals(input, SpeechPcmConverter(SPEECH_SAMPLE_RATE, channels = 1).convert(input))
    }

    @Test
    fun averagesChannels() {
        val stereo = shortArrayOf(100, 300, -1000, 0, 32767, 32767)

        val mono = SpeechPcmConverter(SPEECH_SAMPLE_RATE, channels = 2).convert(stereo)

        assertArrayEquals(shortArrayOf(200, -500, 32767), mono)
    }

    @Test
    fun downsamplesByInterpolating() {
        // 32 kHz to 16 kHz keeps every other sample.
        val input = ShortArray(10) { (it * 10).toShort() }

        val output = SpeechPcmConverter(sampleRate = 32_000, channels = 1).convert(input)

        assertArrayEquals(shortArrayOf(0, 20, 40, 60, 80), output)
    }

    @Test
    fun upsamplesByInterpolating() {
        // 8 kHz to 16 kHz puts a sample halfway between each pair.
        val output = SpeechPcmConverter(sampleRate = 8_000, channels = 1).convert(shortArrayOf(0, 100, 200))

        assertArrayEquals(shortArrayOf(0, 50, 100, 150), output)
    }

    @Test
    fun resultDoesNotDependOnHowTheAudioIsCut() {
        val input = ShortArray(4_410) { (it % 300 * 50).toShort() }
        val whole = SpeechPcmConverter(sampleRate = 44_100, channels = 1).convert(input)

        val converter = SpeechPcmConverter(sampleRate = 44_100, channels = 1)
        val pieces = listOf(0..<1, 1..<1_000, 1_000..<1_001, 1_001..<4_410)
            .flatMap { range -> converter.convert(input.copyOfRange(range.first, range.last + 1)).toList() }

        assertEquals(whole.toList(), pieces)
        // 0.1 s of audio.
        assertEquals(1_600, whole.size)
    }
}
