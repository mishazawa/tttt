package com.tttt.app.ui.firstrun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tttt.app.R
import com.tttt.app.ui.theme.TtttTheme

/**
 * Shown once, on the first launch: offers to download the model or to skip it.
 * It has no state of its own, so it needs no ViewModel; the app's root handles the clicks.
 */
@Composable
fun FirstRunScreen(
    modelMegabytes: Int,
    onDownloadClick: () -> Unit,
    onSkipClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.first_run_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.first_run_message, modelMegabytes),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            Button(onClick = onDownloadClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.first_run_download, modelMegabytes))
            }
            TextButton(onClick = onSkipClick) {
                Text(stringResource(R.string.first_run_skip))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FirstRunScreenPreview() {
    TtttTheme {
        FirstRunScreen(modelMegabytes = 98, onDownloadClick = {}, onSkipClick = {})
    }
}
