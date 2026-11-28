package com.tttt.app.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelHistoryTest {
    @Test
    fun appendingLeavesTheOldHistoryAsItWas() {
        val one = LevelHistory.EMPTY + 0.1f
        val two = one + 0.2f
        assertEquals(1, one.size)
        assertEquals(2, two.size)
        assertEquals(0.2f, two[1])
    }

    @Test
    fun appendingToAnOlderHistoryDoesNotOverwriteANewerOne() {
        val base = LevelHistory.of(0.1f)
        val first = base + 0.2f
        val second = base + 0.9f
        assertEquals(0.2f, first[1])
        assertEquals(0.9f, second[1])
    }

    @Test
    fun growsPastItsCapacity() {
        var history = LevelHistory.EMPTY
        repeat(5000) { history += it.toFloat() }
        assertEquals(5000, history.size)
        assertEquals(4999f, history[4999])
        assertEquals(0f, history[0])
    }

    @Test
    fun equalsComparesTheLevels() {
        assertEquals(LevelHistory.of(0.1f, 0.2f), LevelHistory.of(0.1f, 0.2f))
        assertNotEquals(LevelHistory.of(0.1f), LevelHistory.of(0.1f, 0.2f))
        assertTrue(LevelHistory.EMPTY.isEmpty())
    }

    @Test(expected = IndexOutOfBoundsException::class)
    fun readingPastTheEndFails() {
        val base = LevelHistory.of(0.1f)
        base + 0.2f
        base[1]
    }
}
