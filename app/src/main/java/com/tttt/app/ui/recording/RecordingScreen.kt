package com.tttt.app.ui.recording

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tttt.app.R
import com.tttt.app.recording.LivePhrase
import com.tttt.app.ui.common.formatDuration
import com.tttt.app.ui.theme.TtttTheme
import java.time.Duration

/**
 * Connects the [RecordingViewModel] to the screen and leaves the screen when the recording is
 * over: to the new note, or back to the list.
 */
@Composable
fun RecordingRoute(
    onSaved: (noteId: Long) -> Unit,
    onBack: () -> Unit,
    viewModel: RecordingViewModel = viewModel(factory = RecordingViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.exit) {
        when (val exit = uiState.exit) {
            is RecordingExit.ToNote -> onSaved(exit.noteId)
            RecordingExit.Back -> onBack()
            null -> Unit
        }
    }
    RecordingScreen(uiState = uiState, onStopClick = viewModel::onStopClick, onBack = onBack)
}

/** The full-screen recording: status, timer, wave, live phrases and the round stop button. */
@Composable
fun RecordingScreen(
    uiState: RecordingUiState,
    onStopClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cantRecord = uiState.phase == RecordingPhase.MICROPHONE_BUSY || uiState.phase == RecordingPhase.FAILED
    // Back stops the recording, like the stop button; the screen closes once it's saved.
    BackHandler(onBack = if (cantRecord) onBack else onStopClick)

    Scaffold(modifier = modifier) { innerPadding ->
        if (cantRecord) {
            CantRecord(uiState.phase, onBack = onBack, modifier = Modifier.padding(innerPadding))
        } else {
            Recording(uiState, onStopClick = onStopClick, modifier = Modifier.padding(innerPadding))
        }
    }
}

@Composable
private fun Recording(uiState: RecordingUiState, onStopClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.recording_in_progress),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(text = formatDuration(uiState.elapsed), style = MaterialTheme.typography.displayLarge)
        Spacer(Modifier.height(8.dp))
        RecordingWave(uiState.levels, Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        LivePhrases(
            phrases = uiState.phrases,
            isTranscribing = uiState.isTranscribing,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        StopButton(onClick = onStopClick, enabled = uiState.phase == RecordingPhase.RECORDING)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LivePhrases(phrases: List<LivePhrase>, isTranscribing: Boolean, modifier: Modifier = Modifier) {
    if (!isTranscribing) {
        Text(
            text = stringResource(R.string.recording_without_model),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = modifier,
        )
        return
    }
    val listState = rememberLazyListState()
    // Keep the newest phrase in view as phrases arrive.
    LaunchedEffect(phrases.size) {
        if (phrases.isNotEmpty()) listState.animateScrollToItem(phrases.lastIndex)
    }
    LazyColumn(state = listState, modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(phrases, key = { it.id }) { phrase ->
            Text(
                text = phrase.text ?: stringResource(R.string.recording_phrase_queued),
                color = if (phrase.text == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun StopButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.recording_stop)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        modifier = modifier
            .size(80.dp)
            .semantics { contentDescription = description },
    ) {
        Box(
            Modifier
                .size(28.dp)
                .background(MaterialTheme.colorScheme.onError, RoundedCornerShape(4.dp)),
        )
    }
}

@Composable
private fun CantRecord(phase: RecordingPhase, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(
                if (phase == RecordingPhase.MICROPHONE_BUSY) R.string.recording_microphone_busy else R.string.recording_failed,
            ),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
    }
}

@Preview(showBackground = true)
@Composable
private fun RecordingScreenPreview() {
    TtttTheme {
        RecordingScreen(
            uiState = RecordingUiState(
                phase = RecordingPhase.RECORDING,
                elapsed = Duration.ofSeconds(7),
                levels = previewLevels(count = 90),
                phrases = listOf(
                    LivePhrase(id = 0, text = "Короче, треба завтра подзвонити в банк."),
                    LivePhrase(id = 64_000, text = null),
                ),
            ),
            onStopClick = {},
            onBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RecordingScreenMicrophoneBusyPreview() {
    TtttTheme {
        RecordingScreen(
            uiState = RecordingUiState(phase = RecordingPhase.MICROPHONE_BUSY),
            onStopClick = {},
            onBack = {},
        )
    }
}
