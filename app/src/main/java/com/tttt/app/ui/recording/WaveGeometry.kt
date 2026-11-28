package com.tttt.app.ui.recording

import com.tttt.app.recording.LevelMeter
import com.tttt.app.transcription.SPEECH_SAMPLE_RATE
import kotlin.math.ceil
import kotlin.math.floor

/** Seconds of audio per wave bar (one microphone level). */
const val SECONDS_PER_LEVEL = LevelMeter.SAMPLES_PER_LEVEL.toFloat() / SPEECH_SAMPLE_RATE

/**
 * Where things go in the scrolling wave, in pixels: bars move left past a fixed playhead at
 * 3/4 of the width, and [SECONDS_PER_HALF_WIDTH] of audio fill half the width. A new
 * recording starts at the playhead and its start moves left; the area before it is lighter.
 *
 * @param levelCount number of bars so far; the newest one is at the playhead.
 */
class WaveGeometry(private val width: Float, levelCount: Int) {
    val playheadX = width * PLAYHEAD_POSITION
    val pixelsPerSecond = width / 2 / SECONDS_PER_HALF_WIDTH

    /** How much audio has been recorded, as the wave shows it. */
    val elapsedSeconds = levelCount * SECONDS_PER_LEVEL

    /** Where the recording starts; negative once it has scrolled off the left edge. */
    val startX = playheadX - elapsedSeconds * pixelsPerSecond

    fun xOfSecond(second: Float): Float = startX + second * pixelsPerSecond

    fun barX(index: Int): Float = xOfSecond(index * SECONDS_PER_LEVEL)

    /** Indices of the bars that are on screen. */
    val visibleBars: IntRange = run {
        val first = ceil(-startX / pixelsPerSecond / SECONDS_PER_LEVEL).toInt().coerceAtLeast(0)
        first until levelCount
    }

    /** Ruler ticks every quarter second from the left edge to the right one; labels on whole seconds. */
    fun rulerTicks(): List<RulerTick> {
        val firstQuarter = floor(-startX / pixelsPerSecond * QUARTERS_PER_SECOND).toInt().coerceAtLeast(0)
        val lastQuarter = floor((width - startX) / pixelsPerSecond * QUARTERS_PER_SECOND).toInt()
        return (firstQuarter..lastQuarter).map { quarter ->
            RulerTick(
                x = xOfSecond(quarter.toFloat() / QUARTERS_PER_SECOND),
                second = if (quarter % QUARTERS_PER_SECOND == 0) quarter / QUARTERS_PER_SECOND else null,
            )
        }
    }

    companion object {
        const val PLAYHEAD_POSITION = 0.75f
        const val SECONDS_PER_HALF_WIDTH = 4f
        private const val QUARTERS_PER_SECOND = 4
    }
}

/** @property second set on whole seconds, which get a longer tick and a label. */
data class RulerTick(val x: Float, val second: Int?)

/**
 * The overview strip: the whole recording squeezed into [width]. It shows at least a minute and
 * keeps a quarter of free space after the current position, so the marker doesn't sit at the
 * right edge.
 */
class OverviewGeometry(private val width: Float, levelCount: Int) {
    private val elapsedSeconds = levelCount * SECONDS_PER_LEVEL
    private val shownSeconds = maxOf(MIN_SECONDS, elapsedSeconds * 1.25f)

    val markerX = xOfSecond(elapsedSeconds)

    fun xOfSecond(second: Float): Float = second / shownSeconds * width

    /** Every how many levels to draw a bar, so bars are at least [minBarSpacing] pixels apart. */
    fun barStep(minBarSpacing: Float): Int {
        val barSpacing = xOfSecond(SECONDS_PER_LEVEL)
        return maxOf(1, ceil(minBarSpacing / barSpacing).toInt())
    }

    private companion object {
        const val MIN_SECONDS = 60f
    }
}
