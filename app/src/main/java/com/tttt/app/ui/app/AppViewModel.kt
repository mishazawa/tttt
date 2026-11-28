package com.tttt.app.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tttt.app.TtttApplication
import com.tttt.app.data.model.ModelManager
import com.tttt.app.data.settings.AppSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which top-level screen the app shows. */
enum class AppUiState {
    /** Settings are still loading; nothing is drawn for this short moment. */
    LOADING,

    /** The first-run screen offering to download the model. */
    FIRST_RUN,

    NOTES,
}

/** Decides between the first-run screen and the notes, and handles the first-run choice. */
class AppViewModel(
    private val settings: AppSettings,
    private val modelManager: ModelManager,
) : ViewModel() {

    val uiState: StateFlow<AppUiState> = settings.firstRunCompleted
        .map { completed -> if (completed) AppUiState.NOTES else AppUiState.FIRST_RUN }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState.LOADING)

    fun onDownloadModelClick() {
        modelManager.startDownload()
        completeFirstRun()
    }

    fun onSkipModelClick() = completeFirstRun()

    private fun completeFirstRun() {
        viewModelScope.launch { settings.completeFirstRun() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TtttApplication).container
                AppViewModel(container.settings, container.modelManager)
            }
        }
    }
}
