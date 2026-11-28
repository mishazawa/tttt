package com.tttt.app.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A recording's length as "0:07", "12:34" or "1:02:03". */
fun formatDuration(duration: Duration): String {
    val totalSeconds = duration.seconds
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

/** Formats a note's date like "28 нояб., 14:05", in the phone's language and time zone. */
@Composable
fun rememberNoteDateFormatter(): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "d MMM HH:mm")
        DateTimeFormatter.ofPattern(pattern, locale).withZone(ZoneId.systemDefault())
    }
}
