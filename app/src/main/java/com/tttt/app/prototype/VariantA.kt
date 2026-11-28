// PROTOTYPE, throwaway. Variant A "Экраны": classic list -> full-screen recording -> separate note screen.
// Delete asks for confirmation in a dialog. Editing is an explicit mode with a "Готово" button.
package com.tttt.app.prototype

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface ScreenA {
    data object List : ScreenA
    data object Recording : ScreenA
    data class Note(val note: FakeNote) : ScreenA
}

@Composable
fun VariantA(controller: PrototypeController) {
    var screen by remember { mutableStateOf<ScreenA>(if (controller.recording != null) ScreenA.Recording else ScreenA.List) }
    when (val current = screen) {
        ScreenA.List -> ListA(
            controller,
            onRecord = {
                controller.startRecording()
                screen = ScreenA.Recording
            },
            onOpen = { screen = ScreenA.Note(it) },
        )
        ScreenA.Recording -> RecordingA(controller) {
            val note = controller.stopRecording()
            screen = if (note != null) ScreenA.Note(note) else ScreenA.List
        }
        is ScreenA.Note -> NoteA(controller, current.note) { screen = ScreenA.List }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListA(controller: PrototypeController, onRecord: () -> Unit, onOpen: (FakeNote) -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Заметки") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onRecord, text = { Text("Записать") }, icon = { Text("●", color = MaterialTheme.colorScheme.error) })
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            ModelBanner(controller)
            LazyColumn(Modifier.fillMaxSize()) {
                items(controller.notes, key = { it.id }) { note ->
                    ListItem(
                        modifier = Modifier.clickable { onOpen(note) },
                        overlineContent = { Text("${note.dateLabel()} · ${formatDuration(note.durationSec)}") },
                        headlineContent = { Text(note.preview(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { StatusChip(note.status) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun RecordingA(controller: PrototypeController, onStop: () -> Unit) {
    val recording = controller.recording ?: return
    BackHandler(onBack = onStop)
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("● Идёт запись", color = MaterialTheme.colorScheme.error)
        Text(formatDuration(recording.elapsedSec), fontSize = 48.sp)
        Spacer(Modifier.height(8.dp))
        RecordingWave(recording, Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        LivePhrases(
            recording,
            modelReady = controller.model == ModelState.Ready,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        )
        Button(
            onClick = onStop,
            shape = CircleShape,
            modifier = Modifier.size(80.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("■", fontSize = 28.sp) }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteA(controller: PrototypeController, note: FakeNote, onBack: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(note.text) }
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(note.dateLabel()) },
                navigationIcon = { TextButton(onClick = onBack) { Text("←") } },
                actions = {
                    if (editing) {
                        TextButton(onClick = {
                            note.text = draft
                            editing = false
                        }) { Text("Готово") }
                    } else {
                        TextButton(onClick = {
                            draft = note.text
                            editing = true
                        }, enabled = note.status != Status.Transcribing) { Text("Править") }
                        TextButton(onClick = { confirmDelete = true }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp),
        ) {
            FakePlayer(note.durationSec, Modifier.fillMaxWidth())
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { StatusChip(note.status) }
            if (editing) {
                OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxSize())
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(note.preview(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить заметку?") },
            text = { Text("Аудио и текст удалятся навсегда.") },
            confirmButton = {
                TextButton(onClick = {
                    controller.delete(note)
                    confirmDelete = false
                    onBack()
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}
