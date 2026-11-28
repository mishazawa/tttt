package com.tttt.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tttt.app.R
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.ui.theme.TtttTheme

/** A small label with the transcription status. Draws nothing for [TranscriptionStatus.DONE]. */
@Composable
fun TranscriptionStatusChip(status: TranscriptionStatus, modifier: Modifier = Modifier) {
    val label = when (status) {
        TranscriptionStatus.WAITING_FOR_MODEL -> R.string.status_waiting_for_model
        TranscriptionStatus.TRANSCRIBING -> R.string.status_transcribing
        TranscriptionStatus.ERROR -> R.string.status_error
        TranscriptionStatus.DONE -> return
    }
    val colors = MaterialTheme.colorScheme
    val (background, content) = if (status == TranscriptionStatus.ERROR) {
        colors.errorContainer to colors.onErrorContainer
    } else {
        colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Text(
        text = stringResource(label),
        color = content,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Preview
@Composable
private fun TranscriptionStatusChipPreview() {
    TtttTheme {
        TranscriptionStatusChip(TranscriptionStatus.WAITING_FOR_MODEL)
    }
}
