package com.tttt.app.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tttt.app.R
import com.tttt.app.data.model.AsrModel
import com.tttt.app.data.model.ModelFailure
import com.tttt.app.data.model.ModelState
import com.tttt.app.data.model.megabytes
import com.tttt.app.ui.theme.TtttTheme

/**
 * Tells that the model is missing, downloading or failed to download. Draws nothing once the
 * model is ready.
 *
 * @param onDownloadClick starts the download; also used for "Retry".
 */
@Composable
fun ModelBanner(
    modelState: ModelState,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (modelState) {
        ModelState.Ready -> Unit
        ModelState.Missing -> BannerWithButton(
            message = stringResource(R.string.model_missing),
            button = stringResource(R.string.model_download),
            onClick = onDownloadClick,
            modifier = modifier,
        )
        is ModelState.Downloading -> DownloadingBanner(modelState, modifier)
        is ModelState.Failed -> BannerWithButton(
            message = when (modelState.reason) {
                ModelFailure.NO_SPACE ->
                    stringResource(R.string.model_no_space, megabytes(AsrModel.spec.requiredFreeBytes))
                ModelFailure.DOWNLOAD_FAILED -> stringResource(R.string.model_download_failed)
            },
            button = stringResource(R.string.model_retry),
            onClick = onDownloadClick,
            modifier = modifier,
        )
    }
}

@Composable
private fun BannerWithButton(
    message: String,
    button: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) {
                Text(button)
            }
        }
    }
}

@Composable
private fun DownloadingBanner(state: ModelState.Downloading, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.model_downloading,
                    megabytes(state.downloadedBytes),
                    megabytes(state.totalBytes),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(
                progress = { state.downloadedBytes.toFloat() / state.totalBytes },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview
@Composable
private fun ModelBannerMissingPreview() {
    TtttTheme {
        ModelBanner(ModelState.Missing, onDownloadClick = {})
    }
}

@Preview
@Composable
private fun ModelBannerDownloadingPreview() {
    TtttTheme {
        ModelBanner(ModelState.Downloading(downloadedBytes = 40_000_000, totalBytes = 102_261_698), onDownloadClick = {})
    }
}

@Preview
@Composable
private fun ModelBannerNoSpacePreview() {
    TtttTheme {
        ModelBanner(ModelState.Failed(ModelFailure.NO_SPACE), onDownloadClick = {})
    }
}
