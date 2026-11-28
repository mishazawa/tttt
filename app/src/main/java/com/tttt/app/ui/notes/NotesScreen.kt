package com.tttt.app.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tttt.app.R
import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.ui.common.TranscriptionStatusChip
import com.tttt.app.ui.common.formatDuration
import com.tttt.app.ui.common.rememberNoteDateFormatter
import com.tttt.app.ui.theme.TtttTheme
import java.time.Duration
import java.time.Instant

/** Connects the [NotesViewModel] to the screen. Navigation is passed in by the caller. */
@Composable
fun NotesRoute(
    onRecordClick: () -> Unit,
    onNoteClick: (noteId: Long) -> Unit,
    viewModel: NotesViewModel = viewModel(factory = NotesViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NotesScreen(
        uiState = uiState,
        onRecordClick = onRecordClick,
        onNoteClick = onNoteClick,
        onDownloadModelClick = viewModel::onDownloadModelClick,
    )
}

/** The list of notes, newest first, with the model banner on top and the "Record" button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    uiState: NotesUiState,
    onRecordClick: () -> Unit,
    onNoteClick: (noteId: Long) -> Unit,
    onDownloadModelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.notes_title)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onRecordClick,
                icon = { Icon(painterResource(R.drawable.ic_mic), contentDescription = null) },
                text = { Text(stringResource(R.string.record)) },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            uiState.modelState?.let { ModelBanner(it, onDownloadClick = onDownloadModelClick) }
            when {
                uiState.isLoading -> Unit
                uiState.notes.isEmpty() -> EmptyNotes()
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(uiState.notes, key = { it.id }) { note ->
                        NoteRow(note, onClick = { onNoteClick(note.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteRow(note: NoteListItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dateFormatter = rememberNoteDateFormatter()
    ListItem(
        onClick = onClick,
        modifier = modifier,
        overlineContent = {
            Text(
                stringResource(
                    R.string.note_date_and_duration,
                    dateFormatter.format(note.createdAt),
                    formatDuration(note.duration),
                ),
            )
        },
        trailingContent = { TranscriptionStatusChip(note.transcriptionStatus) },
    ) {
        val isPlaceholder = note.preview !is NotePreview.Text
        Text(
            text = previewText(note.preview),
            color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun previewText(preview: NotePreview): String = when (preview) {
    is NotePreview.Text -> preview.text
    NotePreview.WaitingForModel -> stringResource(R.string.note_preview_waiting_for_model)
    NotePreview.Transcribing -> stringResource(R.string.note_preview_transcribing)
    NotePreview.Failed -> stringResource(R.string.note_preview_error)
    NotePreview.Silence -> stringResource(R.string.note_preview_silence)
}

@Composable
private fun EmptyNotes(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.notes_empty),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotesScreenPreview() {
    val now = Instant.parse("2026-11-28T12:00:00Z")
    TtttTheme {
        NotesScreen(
            uiState = NotesUiState(
                isLoading = false,
                modelState = ModelState.Downloading(downloadedBytes = 40_000_000, totalBytes = 102_261_698),
                notes = listOf(
                    NoteListItem(
                        id = 1,
                        createdAt = now,
                        duration = Duration.ofSeconds(74),
                        preview = NotePreview.WaitingForModel,
                        transcriptionStatus = TranscriptionStatus.WAITING_FOR_MODEL,
                    ),
                    NoteListItem(
                        id = 2,
                        createdAt = now.minusSeconds(3 * 3600),
                        duration = Duration.ofSeconds(212),
                        preview = NotePreview.Text(
                            "Короче, треба завтра подзвонити в банк насчёт картки. Не забыть купить молоко і хліб.",
                        ),
                        transcriptionStatus = TranscriptionStatus.DONE,
                    ),
                    NoteListItem(
                        id = 3,
                        createdAt = now.minusSeconds(26 * 3600),
                        duration = Duration.ofSeconds(38),
                        preview = NotePreview.Failed,
                        transcriptionStatus = TranscriptionStatus.ERROR,
                    ),
                ),
            ),
            onRecordClick = {},
            onNoteClick = {},
            onDownloadModelClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotesScreenEmptyPreview() {
    TtttTheme {
        NotesScreen(
            uiState = NotesUiState(isLoading = false, modelState = ModelState.Missing),
            onRecordClick = {},
            onNoteClick = {},
            onDownloadModelClick = {},
        )
    }
}
