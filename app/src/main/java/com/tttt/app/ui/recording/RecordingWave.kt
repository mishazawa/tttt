package com.tttt.app.ui.recording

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tttt.app.recording.LevelHistory
import com.tttt.app.ui.common.formatDuration
import com.tttt.app.ui.theme.TtttTheme
import java.time.Duration
import kotlin.math.sin

/**
 * The live wave, as in the iPhone's Voice Memos: thin red bars (one per microphone level)
 * scroll left past a fixed red playhead, with a seconds ruler under them. Below it, an
 * overview strip of the whole recording with a thick red marker at the current position.
 */
@Composable
fun RecordingWave(levels: LevelHistory, modifier: Modifier = Modifier) {
    val colors = WaveColors(
        bar = MaterialTheme.colorScheme.error,
        background = MaterialTheme.colorScheme.surfaceVariant,
        beforeStart = MaterialTheme.colorScheme.surfaceContainerLowest,
        ruler = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
    )
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = colors.ruler)

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(200.dp),
        ) {
            drawScrollingWave(levels, colors, textMeasurer, labelStyle)
        }
        Spacer(Modifier.height(16.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(40.dp),
        ) {
            drawOverview(levels, colors)
        }
    }
}

private data class WaveColors(val bar: Color, val background: Color, val beforeStart: Color, val ruler: Color)

private fun DrawScope.drawScrollingWave(
    levels: LevelHistory,
    colors: WaveColors,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val geometry = WaveGeometry(size.width, levels.size)
    val waveHeight = size.height - 24.dp.toPx()

    // Lighter before the recording started.
    drawRect(colors.beforeStart, size = Size(size.width, waveHeight))
    val recordedLeft = geometry.startX.coerceAtLeast(0f)
    drawRect(
        colors.background,
        topLeft = Offset(recordedLeft, 0f),
        size = Size(size.width - recordedLeft, waveHeight),
    )

    val centerY = waveHeight / 2
    val maxBarHeight = waveHeight * 0.85f
    val minBarHeight = 2.dp.toPx()
    for (index in geometry.visibleBars) {
        val x = geometry.barX(index)
        val barHeight = (levels[index] * maxBarHeight).coerceAtLeast(minBarHeight)
        drawLine(
            colors.bar,
            Offset(x, centerY - barHeight / 2),
            Offset(x, centerY + barHeight / 2),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    for (tick in geometry.rulerTicks()) {
        val tickHeight = if (tick.second != null) 8.dp.toPx() else 4.dp.toPx()
        drawLine(
            colors.ruler,
            Offset(tick.x, waveHeight),
            Offset(tick.x, waveHeight + tickHeight),
            strokeWidth = 1.dp.toPx(),
        )
        tick.second?.let { second ->
            drawText(
                textMeasurer,
                formatDuration(Duration.ofSeconds(second.toLong())),
                topLeft = Offset(tick.x + 2.dp.toPx(), waveHeight + 9.dp.toPx()),
                style = labelStyle,
            )
        }
    }

    // The playhead: a red line with a dot at each end.
    val dotRadius = 4.dp.toPx()
    drawLine(
        colors.bar,
        Offset(geometry.playheadX, dotRadius),
        Offset(geometry.playheadX, waveHeight),
        strokeWidth = 1.5.dp.toPx(),
    )
    drawCircle(colors.bar, radius = dotRadius, center = Offset(geometry.playheadX, dotRadius))
    drawCircle(colors.bar, radius = dotRadius, center = Offset(geometry.playheadX, waveHeight))
}

private fun DrawScope.drawOverview(levels: LevelHistory, colors: WaveColors) {
    drawRoundRect(colors.background, size = size, cornerRadius = CornerRadius(6.dp.toPx()))
    val geometry = OverviewGeometry(size.width, levels.size)
    val centerY = size.height / 2
    val maxBarHeight = size.height * 0.5f
    val minBarHeight = 1.dp.toPx()
    for (index in 0 until levels.size step geometry.barStep(minBarSpacing = 2.dp.toPx())) {
        val x = geometry.xOfSecond(index * SECONDS_PER_LEVEL)
        val barHeight = (levels[index] * maxBarHeight).coerceAtLeast(minBarHeight)
        drawLine(
            colors.bar,
            Offset(x, centerY - barHeight / 2),
            Offset(x, centerY + barHeight / 2),
            strokeWidth = 1.dp.toPx(),
        )
    }
    drawLine(
        colors.bar,
        Offset(geometry.markerX, -4.dp.toPx()),
        Offset(geometry.markerX, size.height + 4.dp.toPx()),
        strokeWidth = 5.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

/** Speech-like levels for previews. */
internal fun previewLevels(count: Int): LevelHistory =
    (0 until count).fold(LevelHistory.EMPTY) { levels, i ->
        levels + (0.35f + 0.3f * sin(i * 0.7f) * sin(i * 0.13f)).coerceIn(0.05f, 1f)
    }

@Preview(showBackground = true)
@Composable
private fun RecordingWavePreview() {
    TtttTheme {
        RecordingWave(previewLevels(count = 90))
    }
}
