// PROTOTYPE, throwaway. Recording feedback in the style the owner asked for ("как на айфоне"):
// thin bars scroll left towards a fixed red playhead, a seconds ruler under them, and an overview
// strip of the whole recording with a thick marker at the current position.
package com.tttt.app.prototype

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Seconds between two level samples; must match the fake level loop in [PrototypeController]. */
private const val SAMPLE_SEC = 0.08f

/** Seconds of audio between the left edge of the recording and the playhead. */
private const val VISIBLE_SEC = 4f

@Composable
fun RecordingWave(recording: Recording, modifier: Modifier = Modifier) {
    val red = MaterialTheme.colorScheme.error
    val background = MaterialTheme.colorScheme.surfaceVariant
    val before = MaterialTheme.colorScheme.surfaceContainerLowest
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = muted)

    Column(modifier) {
        // Main waveform with the fixed playhead and the ruler.
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(200.dp),
        ) {
            val rulerHeight = 24.dp.toPx()
            val waveHeight = size.height - rulerHeight
            val playheadX = size.width * 0.75f
            // VISIBLE_SEC seconds span half the width, so the start of a fresh recording sits at 25 %.
            val pxPerSec = size.width / 2f / VISIBLE_SEC
            val levels = recording.levels
            val nowSec = levels.size * SAMPLE_SEC
            val startX = playheadX - nowSec * pxPerSec

            // Background: lighter before the recording started, grey after.
            drawRect(before, size = Size(size.width, waveHeight))
            val greyLeft = startX.coerceAtLeast(0f)
            drawRect(background, topLeft = Offset(greyLeft, 0f), size = Size(size.width - greyLeft, waveHeight))

            // Bars.
            val centerY = waveHeight / 2
            val barWidth = 1.5.dp.toPx()
            val maxBar = waveHeight * 0.85f
            levels.forEachIndexed { i, level ->
                val x = startX + i * SAMPLE_SEC * pxPerSec
                if (x < 0f) return@forEachIndexed
                val h = (level * maxBar).coerceAtLeast(2.dp.toPx())
                drawLine(red, Offset(x, centerY - h / 2), Offset(x, centerY + h / 2), strokeWidth = barWidth, cap = StrokeCap.Round)
            }

            // Ruler: small ticks every 0.25 s, labels every second.
            val firstQuarter = kotlin.math.floor((0f - startX) / pxPerSec * 4f).toInt().coerceAtLeast(0)
            var q = firstQuarter
            while (true) {
                val x = startX + q / 4f * pxPerSec
                if (x > size.width) break
                val isSecond = q % 4 == 0
                val tickHeight = if (isSecond) 8.dp.toPx() else 4.dp.toPx()
                drawLine(muted, Offset(x, waveHeight), Offset(x, waveHeight + tickHeight), strokeWidth = 1.dp.toPx())
                if (isSecond) {
                    drawText(textMeasurer, formatDuration(q / 4), Offset(x - 2.dp.toPx(), waveHeight + 9.dp.toPx()), labelStyle)
                }
                q++
            }

            // Playhead: a red line with a dot at each end.
            val dot = 4.dp.toPx()
            drawLine(red, Offset(playheadX, dot), Offset(playheadX, waveHeight), strokeWidth = 1.5.dp.toPx())
            drawCircle(red, radius = dot, center = Offset(playheadX, dot))
            drawCircle(red, radius = dot, center = Offset(playheadX, waveHeight))
        }

        Spacer(Modifier.height(16.dp))

        // Overview of the whole recording.
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(40.dp),
        ) {
            drawRoundRect(background, size = size, cornerRadius = CornerRadius(6.dp.toPx()))
            val levels = recording.levels
            val nowSec = levels.size * SAMPLE_SEC
            val windowSec = maxOf(60f, nowSec * 1.25f)
            val pxPerSec = size.width / windowSec
            val centerY = size.height / 2
            val maxBar = size.height * 0.5f
            // Draw at most one bar per 2 px so a long recording stays readable.
            val step = maxOf(1, (2.dp.toPx() / (SAMPLE_SEC * pxPerSec)).toInt())
            for (i in levels.indices step step) {
                val x = i * SAMPLE_SEC * pxPerSec
                val h = (levels[i] * maxBar).coerceAtLeast(1.dp.toPx())
                drawLine(red, Offset(x, centerY - h / 2), Offset(x, centerY + h / 2), strokeWidth = 1.dp.toPx())
            }
            val markerX = nowSec * pxPerSec
            drawLine(red, Offset(markerX, -4.dp.toPx()), Offset(markerX, size.height + 4.dp.toPx()), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
