package com.tttt.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

class TimeFormattingTest {
    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:07", formatDuration(Duration.ofSeconds(7)))
        assertEquals("12:34", formatDuration(Duration.ofSeconds(12 * 60 + 34)))
    }

    @Test
    fun formatsHours() {
        assertEquals("1:02:03", formatDuration(Duration.ofSeconds(3723)))
    }

    @Test
    fun dropsFractionsOfASecond() {
        assertEquals("0:01", formatDuration(Duration.ofMillis(1_999)))
    }
}
