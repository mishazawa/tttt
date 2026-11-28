package com.tttt.app.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelMeterTest {
    @Test
    fun silenceIsZero() {
        val levels = LevelMeter(samplesPerLevel = 4).add(ShortArray(8))
        assertEquals(listOf(0f, 0f), levels)
    }

    @Test
    fun fullScaleIsOne() {
        val loud = ShortArray(4) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        val level = LevelMeter(samplesPerLevel = 4).add(loud).single()
        assertEquals(1f, level, 0.001f)
    }

    @Test
    fun levelsSpanPiecesOfAudio() {
        val meter = LevelMeter(samplesPerLevel = 4)
        assertEquals(emptyList<Float>(), meter.add(ShortArray(3)))
        assertEquals(1, meter.add(ShortArray(3)).size)
        assertEquals(1, meter.add(ShortArray(2)).size)
    }

    @Test
    fun onlyCountsTheGivenSamples() {
        val levels = LevelMeter(samplesPerLevel = 4).add(ShortArray(10), count = 4)
        assertEquals(1, levels.size)
    }

    @Test
    fun decibelsMapLinearlyAboveTheFloor() {
        assertEquals(0f, LevelMeter.levelOf(0.0), 0f)
        // -55 dBFS and quieter is silence.
        assertEquals(0f, LevelMeter.levelOf(0.0001), 0f)
        // -27.5 dBFS is half way.
        assertEquals(0.5f, LevelMeter.levelOf(Math.pow(10.0, -27.5 / 20)).toFloat(), 0.001f)
    }
}
