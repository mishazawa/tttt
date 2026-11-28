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
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.ui.app.NoteDestination
import com.tttt.app.ui.notes.NoteListItem
import com.tttt.app.ui.notes.toListItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The note screen's state. A placeholder until the real note screen (player, editing,
 * deleting) replaces it.
 *
 * @property note null while loading, and after the note is deleted.
 */
data class NoteUiState(val note: NoteListItem? = null)

class NoteViewModel(noteRepository: NoteRepository, noteId: Long) : ViewModel() {
    val uiState: StateFlow<NoteUiState> = noteRepository.note(noteId)
        .map { NoteUiState(it?.toListItem()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUiState())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TtttApplication).container
                val destination = createSavedStateHandle().toRoute<NoteDestination>()
                NoteViewModel(container.noteRepository, destination.noteId)
            }
        }
    }
}
