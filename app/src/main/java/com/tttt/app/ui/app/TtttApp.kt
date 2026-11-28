package com.tttt.app.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tttt.app.data.model.AsrModel
import com.tttt.app.data.model.megabytes
import com.tttt.app.ui.firstrun.FirstRunScreen
import com.tttt.app.ui.note.NoteRoute
import com.tttt.app.ui.notes.NotesRoute
import com.tttt.app.ui.recording.RecordingRoute
import com.tttt.app.ui.recording.rememberRecordPermissionRequest
import kotlinx.serialization.Serializable

/** The app's root: the first-run screen once, then the notes. */
@Composable
fun TtttApp(viewModel: AppViewModel = viewModel(factory = AppViewModel.Factory)) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    when (uiState) {
        AppUiState.LOADING -> Unit
        AppUiState.FIRST_RUN -> FirstRunScreen(
            modelMegabytes = megabytes(AsrModel.spec.archiveBytes),
            onDownloadClick = viewModel::onDownloadModelClick,
            onSkipClick = viewModel::onSkipModelClick,
        )
        AppUiState.NOTES -> AppNavHost(isRecording)
    }
}

@Serializable
data object NotesDestination

@Serializable
data object RecordingDestination

@Serializable
data class NoteDestination(val noteId: Long)

/** Notes list → recording → the new note, and list → note. */
@Composable
private fun AppNavHost(isRecording: Boolean) {
    val navController = rememberNavController()

    // A recording keeps going while the app is closed. Reopening the app (from the
    // notification or the launcher) shows it again.
    LaunchedEffect(isRecording) {
        if (isRecording && !navController.isAt<RecordingDestination>()) {
            navController.navigate(RecordingDestination) { launchSingleTop = true }
        }
    }

    NavHost(navController = navController, startDestination = NotesDestination) {
        composable<NotesDestination> {
            val requestRecording = rememberRecordPermissionRequest(
                onGranted = { navController.navigate(RecordingDestination) { launchSingleTop = true } },
            )
            NotesRoute(
                onRecordClick = requestRecording,
                onNoteClick = { noteId -> navController.navigate(NoteDestination(noteId)) },
            )
        }
        composable<RecordingDestination> {
            RecordingRoute(
                onSaved = { noteId ->
                    navController.navigate(NoteDestination(noteId)) {
                        popUpTo<RecordingDestination> { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onBack = { navController.popBackStack<RecordingDestination>(inclusive = true) },
            )
        }
        composable<NoteDestination> {
            NoteRoute(onBack = { navController.popBackStack<NoteDestination>(inclusive = true) })
        }
    }
}

private inline fun <reified T : Any> NavController.isAt(): Boolean = currentDestination?.hasRoute<T>() == true
