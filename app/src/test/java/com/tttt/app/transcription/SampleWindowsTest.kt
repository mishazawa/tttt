package com.tttt.app.transcription

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SampleWindowsTest {
    private fun samples(range: IntRange) = FloatArray(range.count()) { (range.first + it).toFloat() }

    @Test
    fun regroupsPiecesIntoFullWindows() {
        val windows = SampleWindows(size = 4)
        val emitted = mutableListOf<FloatArray>()

        windows.add(samples(0..2)) { emitted += it }
        windows.add(samples(3..9)) { emitted += it }

        assertEquals(2, emitted.size)
        assertArrayEquals(samples(0..3), emitted[0], 0f)
        assertArrayEquals(samples(4..7), emitted[1], 0f)
        assertArrayEquals(samples(8..9), windows.remainder(), 0f)
    }

    @Test
    fun remainderIsNullWhenNothingIsLeft() {
        val windows = SampleWindows(size = 2)
        windows.add(samples(0..3)) {}

        assertNull(windows.remainder())
    }
}
