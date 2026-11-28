package com.tttt.app.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tttt.app.data.model.AsrModel
import com.tttt.app.data.model.megabytes
import com.tttt.app.ui.firstrun.FirstRunScreen
import com.tttt.app.ui.notes.NotesRoute

/** The app's root: the first-run screen once, then the notes. */
@Composable
fun TtttApp(viewModel: AppViewModel = viewModel(factory = AppViewModel.Factory)) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when (uiState) {
        AppUiState.LOADING -> Unit
        AppUiState.FIRST_RUN -> FirstRunScreen(
            modelMegabytes = megabytes(AsrModel.spec.archiveBytes),
            onDownloadClick = viewModel::onDownloadModelClick,
            onSkipClick = viewModel::onSkipModelClick,
        )
        AppUiState.NOTES -> NotesRoute(
            // Recording and the note screen don't exist yet, so these do nothing for now.
            onRecordClick = {},
            onNoteClick = {},
        )
    }
}
