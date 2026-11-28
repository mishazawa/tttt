package com.tttt.app.ui.note

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.tttt.app.TtttApplication
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.transcription.BackgroundTranscription
import com.tttt.app.transcription.RetryOutcome
import com.tttt.app.ui.app.NoteDestination
import com.tttt.app.ui.common.NotePreview
import com.tttt.app.ui.common.previewOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Everything the note screen needs to draw itself.
 *
 * @property note null while loading.
 * @property draft the text being edited, while [isEditing].
 * @property isClosed the note is gone (deleted): the screen closes.
 */
data class NoteUiState(
    val isLoading: Boolean = true,
    val note: NoteDetails? = null,
    val isEditing: Boolean = false,
    val draft: String = "",
    val dialog: NoteDialog? = null,
    val message: NoteMessage? = null,
    val isClosed: Boolean = false,
) {
    /** The text can't be edited while the model is writing it. */
    val canEdit: Boolean
        get() = note != null && note.transcriptionStatus != TranscriptionStatus.TRANSCRIBING

    /** After a failed transcription the screen offers to try again. */
    val canRetry: Boolean
        get() = note?.transcriptionStatus == TranscriptionStatus.ERROR && !isEditing
}

/**
 * The note as the screen shows it.
 *
 * @property audioPath the m4a recording, for the player.
 * @property transcript the text as stored, what editing starts from.
 * @property text what the screen shows: the transcript, or why there is none.
 */
data class NoteDetails(
    val createdAt: Instant,
    val duration: Duration,
    val audioPath: String,
    val transcript: String,
    val text: NotePreview,
    val transcriptionStatus: TranscriptionStatus,
)

/** A question the screen asks before doing something that can't be undone. */
enum class NoteDialog {
    /** «Удалить заметку?» */
    CONFIRM_DELETE,

    /** «Текст заменится, продолжить?»: retrying would replace the text the note has. */
    CONFIRM_REPLACE_TEXT,
}

/** A short message shown once. */
enum class NoteMessage {
    /** Retry was asked for without the model: the note is transcribed once the model is there. */
    RETRY_WAITS_FOR_MODEL,
}

/** The note screen: plays, shows and edits one note, retries its transcription, deletes it. */
class NoteViewModel(
    private val noteRepository: NoteRepository,
    private val backgroundTranscription: BackgroundTranscription,
    private val noteId: Long,
) : ViewModel() {

    /** The parts of [NoteUiState] that belong to the screen, not to the stored note. */
    private val screen = MutableStateFlow(NoteUiState())

    val uiState: StateFlow<NoteUiState> = combine(noteRepository.note(noteId), screen) { stored, screen ->
        screen.copy(
            isLoading = false,
            note = stored?.toDetails(),
            isClosed = screen.isClosed || stored == null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUiState())

    fun onEditClick() {
        val state = uiState.value
        if (!state.canEdit || state.note == null) return
        screen.update { it.copy(isEditing = true, draft = state.note.transcript) }
    }

    fun onDraftChange(draft: String) = screen.update { it.copy(draft = draft) }

    /**
     * Ends editing and saves the text ("Готово", or "back" while editing). If the model started
     * transcribing meanwhile, the draft is dropped: the model's text replaces the note's anyway.
     */
    fun onDoneClick() {
        val draft = screen.value.draft
        val canSave = uiState.value.canEdit
        screen.update { it.copy(isEditing = false, draft = "") }
        if (canSave) viewModelScope.launch { noteRepository.updateTranscript(noteId, draft.trim()) }
    }

    fun onDeleteClick() = screen.update { it.copy(dialog = NoteDialog.CONFIRM_DELETE) }

    fun onDeleteConfirm() {
        screen.update { it.copy(dialog = null) }
        viewModelScope.launch {
            noteRepository.delete(noteId)
            screen.update { it.copy(isClosed = true) }
        }
    }

    /** Retry after a failed transcription; asks first if that would replace text the note has. */
    fun onRetryClick() {
        val note = uiState.value.note ?: return
        if (note.transcript.isNotBlank()) {
            screen.update { it.copy(dialog = NoteDialog.CONFIRM_REPLACE_TEXT) }
        } else {
            retry()
        }
    }

    fun onReplaceTextConfirm() {
        screen.update { it.copy(dialog = null) }
        retry()
    }

    fun onDialogDismiss() = screen.update { it.copy(dialog = null) }

    fun onMessageShown() = screen.update { it.copy(message = null) }

    private fun retry() {
        viewModelScope.launch {
            if (backgroundTranscription.retry(noteId) == RetryOutcome.WAITING_FOR_MODEL) {
                screen.update { it.copy(message = NoteMessage.RETRY_WAITS_FOR_MODEL) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TtttApplication).container
                val destination = createSavedStateHandle().toRoute<NoteDestination>()
                NoteViewModel(container.noteRepository, container.backgroundTranscription, destination.noteId)
            }
        }
    }
}

private fun Note.toDetails() = NoteDetails(
    createdAt = createdAt,
    duration = duration,
    audioPath = audioPath,
    transcript = transcript,
    text = previewOf(this),
    transcriptionStatus = transcriptionStatus,
)
