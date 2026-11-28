package com.tttt.app.ui.note

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tttt.app.R
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.ui.common.NotePreview
import com.tttt.app.ui.common.TranscriptionStatusChip
import com.tttt.app.ui.common.formatDuration
import com.tttt.app.ui.common.notePreviewText
import com.tttt.app.ui.common.rememberNoteDateFormatter
import com.tttt.app.ui.theme.TtttTheme
import java.time.Duration
import java.time.Instant

/** Connects the [NoteViewModel] and the audio player to the screen. */
@Composable
fun NoteRoute(onBack: () -> Unit, viewModel: NoteViewModel = viewModel(factory = NoteViewModel.Factory)) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isClosed) {
        if (uiState.isClosed) onBack()
    }
    // "Back" while editing ends editing and keeps the text, like "Готово".
    BackHandler(enabled = uiState.isEditing, onBack = viewModel::onDoneClick)

    val note = uiState.note
    val player = note?.let { rememberNotePlayer(it.audioPath) }
    val playerState = player?.state?.collectAsStateWithLifecycle()?.value ?: PlayerState()

    NoteScreen(
        uiState = uiState,
        playerState = playerState,
        events = NoteScreenEvents(
            onBack = onBack,
            onPlayPauseClick = { player?.togglePlayback() },
            onSeek = { player?.seekTo(it) },
            onEditClick = viewModel::onEditClick,
            onDraftChange = viewModel::onDraftChange,
            onDoneClick = viewModel::onDoneClick,
            onDeleteClick = viewModel::onDeleteClick,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onRetryClick = viewModel::onRetryClick,
            onReplaceTextConfirm = viewModel::onReplaceTextConfirm,
            onDialogDismiss = viewModel::onDialogDismiss,
            onMessageShown = viewModel::onMessageShown,
        ),
    )
}

/** What the note screen reports back; one lambda per user action. */
class NoteScreenEvents(
    val onBack: () -> Unit,
    val onPlayPauseClick: () -> Unit,
    val onSeek: (positionMillis: Long) -> Unit,
    val onEditClick: () -> Unit,
    val onDraftChange: (String) -> Unit,
    val onDoneClick: () -> Unit,
    val onDeleteClick: () -> Unit,
    val onDeleteConfirm: () -> Unit,
    val onRetryClick: () -> Unit,
    val onReplaceTextConfirm: () -> Unit,
    val onDialogDismiss: () -> Unit,
    val onMessageShown: () -> Unit,
)

/**
 * One note: the date on top with "Править" and "Удалить", the player, the status, the
 * "couldn't transcribe" banner with "Повторить", and the text (or a field while editing).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScreen(
    uiState: NoteUiState,
    playerState: PlayerState,
    events: NoteScreenEvents,
    modifier: Modifier = Modifier,
) {
    val note = uiState.note
    val dateFormatter = rememberNoteDateFormatter()
    val snackbarHostState = remember { SnackbarHostState() }

    val message = uiState.message?.let { noteMessageText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            events.onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(note?.let { dateFormatter.format(it.createdAt) } ?: stringResource(R.string.note_title)) },
                navigationIcon = {
                    IconButton(onClick = events.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (note == null) return@TopAppBar
                    if (uiState.isEditing) {
                        TextButton(onClick = events.onDoneClick, enabled = uiState.canEdit) {
                            Text(stringResource(R.string.note_done))
                        }
                    } else {
                        TextButton(onClick = events.onEditClick, enabled = uiState.canEdit) {
                            Text(stringResource(R.string.note_edit))
                        }
                        TextButton(onClick = events.onDeleteClick) {
                            Text(stringResource(R.string.note_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (note == null) return@Scaffold
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioPlayer(
                state = playerState,
                noteDuration = note.duration,
                onPlayPauseClick = events.onPlayPauseClick,
                onSeek = events.onSeek,
            )
            TranscriptionStatusChip(note.transcriptionStatus)
            if (uiState.canRetry) TranscriptionFailedBanner(onRetryClick = events.onRetryClick)
            if (uiState.isEditing) {
                OutlinedTextField(
                    value = uiState.draft,
                    onValueChange = events.onDraftChange,
                    enabled = uiState.canEdit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 16.dp),
                )
            } else {
                NoteText(note.text, Modifier.weight(1f))
            }
        }
    }

    when (uiState.dialog) {
        NoteDialog.CONFIRM_DELETE -> ConfirmDialog(
            title = stringResource(R.string.note_delete_title),
            text = stringResource(R.string.note_delete_message),
            confirmLabel = stringResource(R.string.note_delete),
            onConfirm = events.onDeleteConfirm,
            onDismiss = events.onDialogDismiss,
        )
        NoteDialog.CONFIRM_REPLACE_TEXT -> ConfirmDialog(
            title = stringResource(R.string.note_replace_text_title),
            text = null,
            confirmLabel = stringResource(R.string.note_replace_text_confirm),
            onConfirm = events.onReplaceTextConfirm,
            onDismiss = events.onDialogDismiss,
        )
        null -> Unit
    }
}

/** Play/pause, a slider to move through the recording, and "position / length". */
@Composable
private fun AudioPlayer(
    state: PlayerState,
    noteDuration: Duration,
    onPlayPauseClick: () -> Unit,
    onSeek: (positionMillis: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val durationMillis = if (state.isReady) state.durationMillis else noteDuration.toMillis()
    // While the slider is dragged it shows where it's dragged to; the player seeks on release.
    var draggedMillis by remember { mutableStateOf<Float?>(null) }
    val shownMillis = draggedMillis ?: state.positionMillis.toFloat()

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = onPlayPauseClick, enabled = state.isReady) {
            if (state.isPlaying) {
                Icon(painterResource(R.drawable.ic_pause), contentDescription = stringResource(R.string.player_pause))
            } else {
                Icon(painterResource(R.drawable.ic_play), contentDescription = stringResource(R.string.player_play))
            }
        }
        Slider(
            value = shownMillis.coerceIn(0f, durationMillis.toFloat()),
            onValueChange = { draggedMillis = it },
            onValueChangeFinished = {
                draggedMillis?.let { onSeek(it.toLong()) }
                draggedMillis = null
            },
            valueRange = 0f..durationMillis.coerceAtLeast(1).toFloat(),
            enabled = state.isReady,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        Text(
            text = stringResource(
                R.string.player_position,
                formatDuration(Duration.ofMillis(shownMillis.toLong())),
                formatDuration(Duration.ofMillis(durationMillis)),
            ),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun TranscriptionFailedBanner(onRetryClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.note_preview_error), modifier = Modifier.weight(1f))
            TextButton(onClick = onRetryClick) { Text(stringResource(R.string.note_retry)) }
        }
    }
}

/** The transcript, scrollable; or, without one, why there is none, in a quieter colour. */
@Composable
private fun NoteText(text: NotePreview, modifier: Modifier = Modifier) {
    val isPlaceholder = text !is NotePreview.Text
    Text(
        text = notePreviewText(text),
        style = MaterialTheme.typography.bodyLarge,
        color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = if (text != null) {
            { Text(text) }
        } else {
            null
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun noteMessageText(message: NoteMessage): String = when (message) {
    NoteMessage.RETRY_WAITS_FOR_MODEL -> stringResource(R.string.note_retry_waits_for_model)
}

private val previewEvents = NoteScreenEvents({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

private fun previewNote(text: NotePreview, status: TranscriptionStatus) = NoteDetails(
    createdAt = Instant.parse("2026-11-28T12:00:00Z"),
    duration = Duration.ofSeconds(74),
    audioPath = "",
    transcript = (text as? NotePreview.Text)?.text.orEmpty(),
    text = text,
    transcriptionStatus = status,
)

@Preview(showBackground = true)
@Composable
private fun NoteScreenPreview() {
    TtttTheme {
        NoteScreen(
            uiState = NoteUiState(
                isLoading = false,
                note = previewNote(
                    NotePreview.Text("Короче, треба завтра подзвонити в банк насчёт картки. Не забыть купить молоко і хліб."),
                    TranscriptionStatus.DONE,
                ),
            ),
            playerState = PlayerState(isReady = true, positionMillis = 12_000, durationMillis = 74_000),
            events = previewEvents,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NoteScreenFailedPreview() {
    TtttTheme {
        NoteScreen(
            uiState = NoteUiState(isLoading = false, note = previewNote(NotePreview.Failed, TranscriptionStatus.ERROR)),
            playerState = PlayerState(isReady = true, durationMillis = 74_000),
            events = previewEvents,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NoteScreenEditingPreview() {
    TtttTheme {
        NoteScreen(
            uiState = NoteUiState(
                isLoading = false,
                note = previewNote(NotePreview.Text("Купить молоко"), TranscriptionStatus.DONE),
                isEditing = true,
                draft = "Купить молоко і хліб",
            ),
            playerState = PlayerState(isReady = true, durationMillis = 74_000),
            events = previewEvents,
        )
    }
}
