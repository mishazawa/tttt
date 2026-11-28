// PROTOTYPE, throwaway. Variant B "Диктофон": one screen. A big record button is always on top;
// while recording, live text replaces the list. A note opens in a bottom sheet where the text is
// always editable (saved as you type). Delete happens at once, with "Отменить" in a snackbar.
package com.tttt.app.prototype

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VariantB(controller: PrototypeController) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var opened by remember { mutableStateOf<FakeNote?>(null) }
    val recording = controller.recording

    fun deleteWithUndo(note: FakeNote) {
        val index = controller.delete(note)
        scope.launch {
            val result = snackbar.showSnackbar("Заметка удалена", actionLabel = "Отменить", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) controller.restore(note, index)
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.padding(padding)) {
            ModelBanner(controller)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = {
                        if (recording == null) {
                            controller.startRecording()
                        } else {
                            controller.stopRecording()
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.size(120.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(if (recording == null) "●" else "■", fontSize = 40.sp) }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (recording == null) "Нажми, чтобы записать" else "● ${formatDuration(recording.elapsedSec)}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (recording != null) {
                Card(
                    Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                ) {
                    LivePhrases(
                        recording,
                        modelReady = controller.model == ModelState.Ready,
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    items(controller.notes, key = { it.id }) { note ->
                        Card(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { opened = note }, onLongClick = { deleteWithUndo(note) }),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${note.dateLabel()} · ${formatDuration(note.durationSec)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatusChip(note.status)
                                }
                                Text(note.preview(), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    item { Text("Долгое нажатие на заметку удаляет её", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
    }

    opened?.let { note ->
        ModalBottomSheet(onDismissRequest = { opened = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(note.dateLabel(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusChip(note.status)
                    TextButton(onClick = {
                        opened = null
                        deleteWithUndo(note)
                    }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
                FakePlayer(note.durationSec, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note.text,
                    onValueChange = { note.text = it },
                    enabled = note.status != Status.Transcribing,
                    placeholder = { Text(note.preview()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp),
                )
            }
        }
    }
}
