package com.tttt.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tttt.app.TtttApplication
import com.tttt.app.data.model.ModelManager
import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.Instant

/**
 * Everything the notes list needs to draw itself.
 *
 * @property modelState drives the model banner; null until it's known, so no banner flashes.
 */
data class NotesUiState(
    val isLoading: Boolean = true,
    val notes: List<NoteListItem> = emptyList(),
    val modelState: ModelState? = null,
)

/** One row of the list. */
data class NoteListItem(
    val id: Long,
    val createdAt: Instant,
    val duration: Duration,
    val preview: NotePreview,
    val transcriptionStatus: TranscriptionStatus,
)

/** What the row shows under the date: the start of the text, or why there is none. */
sealed interface NotePreview {
    data class Text(val text: String) : NotePreview
    data object WaitingForModel : NotePreview
    data object Transcribing : NotePreview
    data object Failed : NotePreview

    /** Transcribed, but the recording had no speech. */
    data object Silence : NotePreview
}

class NotesViewModel(
    noteRepository: NoteRepository,
    private val modelManager: ModelManager,
) : ViewModel() {

    val uiState: StateFlow<NotesUiState> =
        combine(noteRepository.notes, modelManager.state) { notes, modelState ->
            NotesUiState(
                isLoading = false,
                notes = notes.map { it.toListItem() },
                modelState = modelState,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState())

    /** "Download" when the model is missing, and "Retry" after a failure. */
    fun onDownloadModelClick() = modelManager.startDownload()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TtttApplication).container
                NotesViewModel(container.noteRepository, container.modelManager)
            }
        }
    }
}

internal fun Note.toListItem() = NoteListItem(
    id = id,
    createdAt = createdAt,
    duration = duration,
    preview = previewOf(this),
    transcriptionStatus = transcriptionStatus,
)

internal fun previewOf(note: Note): NotePreview = when {
    note.transcript.isNotBlank() -> NotePreview.Text(note.transcript.trim())
    else -> when (note.transcriptionStatus) {
        TranscriptionStatus.WAITING_FOR_MODEL -> NotePreview.WaitingForModel
        TranscriptionStatus.TRANSCRIBING -> NotePreview.Transcribing
        TranscriptionStatus.ERROR -> NotePreview.Failed
        TranscriptionStatus.DONE -> NotePreview.Silence
    }
}
