// PROTOTYPE, throwaway. Variant C "Лента": a messenger-style feed, newest note at the bottom like a
// chat. Recording starts from a bottom bar and shows up as a growing bubble. Tapping a bubble expands
// it in place with the player, edit and delete (delete has "Отменить" in a snackbar).
package com.tttt.app.prototype

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun VariantC(controller: PrototypeController) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var expandedId by remember { mutableStateOf<Long?>(null) }
    val recording = controller.recording

    fun deleteWithUndo(note: FakeNote) {
        val index = controller.delete(note)
        scope.launch {
            val result = snackbar.showSnackbar("Заметка удалена", actionLabel = "Отменить", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) controller.restore(note, index)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (recording == null) "Нажми ● и говори" else "Запись ${formatDuration(recording.elapsedSec)}",
                        modifier = Modifier.weight(1f),
                        color = if (recording == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                    FilledIconButton(
                        onClick = { if (recording == null) controller.startRecording() else controller.stopRecording() },
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text(if (recording == null) "●" else "■", fontSize = 28.sp) }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            ModelBanner(controller)
            LazyColumn(
                Modifier.fillMaxSize(),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(12.dp),
            ) {
                if (recording != null) {
                    item(key = "live") {
                        Bubble(highlight = true) {
                            Text("● ${formatDuration(recording.elapsedSec)}", color = MaterialTheme.colorScheme.error)
                            LivePhrases(recording, modelReady = controller.model == ModelState.Ready)
                        }
                    }
                }
                items(controller.notes, key = { it.id }) { note ->
                    val expanded = expandedId == note.id
                    Bubble(
                        onClick = { expandedId = if (expanded) null else note.id },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${note.dateLabel()} · ${formatDuration(note.durationSec)}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.size(8.dp))
                            StatusChip(note.status)
                        }
                        if (expanded) {
                            ExpandedNote(note, onDelete = {
                                expandedId = null
                                deleteWithUndo(note)
                            })
                        } else {
                            Text(note.preview(), maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedNote(note: FakeNote, onDelete: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(note.text) }
    FakePlayer(note.durationSec, Modifier.fillMaxWidth())
    if (editing) {
        OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth())
    } else {
        Text(note.preview())
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (editing) {
            TextButton(onClick = { editing = false }) { Text("Отмена") }
            TextButton(onClick = {
                note.text = draft
                editing = false
            }) { Text("Сохранить") }
        } else {
            TextButton(onClick = {
                draft = note.text
                editing = true
            }, enabled = note.status != Status.Transcribing) { Text("Править") }
            TextButton(onClick = onDelete) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun Bubble(
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp),
            color = if (highlight) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .widthIn(max = 340.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        ) {
            Column(Modifier.padding(12.dp)) { content() }
        }
    }
}
