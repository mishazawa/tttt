package com.tttt.app.ui.note

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tttt.app.R
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.ui.common.TranscriptionStatusChip
import com.tttt.app.ui.common.formatDuration
import com.tttt.app.ui.common.rememberNoteDateFormatter
import com.tttt.app.ui.notes.NoteListItem
import com.tttt.app.ui.notes.NotePreview
import com.tttt.app.ui.theme.TtttTheme
import java.time.Duration
import java.time.Instant

/** Connects the [NoteViewModel] to the screen. */
@Composable
fun NoteRoute(onBack: () -> Unit, viewModel: NoteViewModel = viewModel(factory = NoteViewModel.Factory)) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NoteScreen(uiState = uiState, onBack = onBack)
}

/**
 * A placeholder note screen: date, length, status and text. The real one (player, editing,
 * deleting, retry) replaces it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScreen(uiState: NoteUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val note = uiState.note
    val dateFormatter = rememberNoteDateFormatter()
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(note?.let { dateFormatter.format(it.createdAt) } ?: stringResource(R.string.note_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (note == null) return@Scaffold
        Column(
            Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(formatDuration(note.duration), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            TranscriptionStatusChip(note.transcriptionStatus)
            Spacer(Modifier.height(16.dp))
            when (val preview = note.preview) {
                is NotePreview.Text -> Text(preview.text, style = MaterialTheme.typography.bodyLarge)
                else -> Unit
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NoteScreenPreview() {
    TtttTheme {
        NoteScreen(
            uiState = NoteUiState(
                NoteListItem(
                    id = 1,
                    createdAt = Instant.parse("2026-11-28T12:00:00Z"),
                    duration = Duration.ofSeconds(74),
                    preview = NotePreview.Text("Короче, треба завтра подзвонити в банк насчёт картки."),
                    transcriptionStatus = TranscriptionStatus.TRANSCRIBING,
                ),
            ),
            onBack = {},
        )
    }
}
