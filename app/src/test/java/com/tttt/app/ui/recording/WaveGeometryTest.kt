package com.tttt.app.ui.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaveGeometryTest {
    /** 800 px: the playhead at 600, 100 px per second. */
    private val width = 800f

    @Test
    fun newRecordingStartsAtThePlayhead() {
        val geometry = WaveGeometry(width, levelCount = 0)
        assertEquals(600f, geometry.playheadX)
        assertEquals(100f, geometry.pixelsPerSecond)
        assertEquals(600f, geometry.startX)
        assertEquals(IntRange.EMPTY, geometry.visibleBars)
    }

    @Test
    fun newestBarIsAtThePlayhead() {
        // 25 levels of 80 ms are 2 s.
        val geometry = WaveGeometry(width, levelCount = 25)
        assertEquals(2f, geometry.elapsedSeconds, 0.0001f)
        assertEquals(600f, geometry.barX(25), 0.01f)
        assertEquals(400f, geometry.startX, 0.01f)
    }

    @Test
    fun barsLeftOfTheScreenAreSkipped() {
        // 10 s recorded: the start is 400 px off screen, so the first 4 s (50 bars) are hidden.
        val geometry = WaveGeometry(width, levelCount = 125)
        assertEquals(50 until 125, geometry.visibleBars)
        assertEquals(0f, geometry.barX(50), 0.01f)
    }

    @Test
    fun rulerHasQuarterTicksAndLabelsOnSeconds() {
        // 2 s recorded: from the start at 400 px to the right edge at 800 px are 4 s, 16 quarters.
        val ticks = WaveGeometry(width, levelCount = 25).rulerTicks()
        assertEquals(17, ticks.size)
        assertEquals(400f, ticks.first().x, 0.01f)
        assertEquals(0, ticks.first().second)
        assertNull(ticks[1].second)
        assertEquals(1, ticks[4].second)
        assertEquals(800f, ticks.last().x, 0.01f)
        assertEquals(4, ticks.last().second)
    }

    @Test
    fun overviewShowsAtLeastAMinute() {
        val geometry = OverviewGeometry(width = 600f, levelCount = 125)
        // 10 s of a 60 s strip.
        assertEquals(100f, geometry.markerX, 0.01f)
        assertEquals(1, geometry.barStep(minBarSpacing = 0.5f))
        // A bar every 80 ms is 0.8 px apart; at least 2 px means every third.
        assertEquals(3, geometry.barStep(minBarSpacing = 2f))
    }

    @Test
    fun overviewLeavesRoomAfterALongRecording() {
        // 100 s recorded: the strip shows 125 s, the marker at 80 %.
        val geometry = OverviewGeometry(width = 1000f, levelCount = 1250)
        assertEquals(800f, geometry.markerX, 0.01f)
    }
}
