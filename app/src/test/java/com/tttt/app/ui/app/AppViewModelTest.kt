package com.tttt.app.ui.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.tttt.app.data.settings.AppSettings
import com.tttt.app.recording.RecorderState
import com.tttt.app.recording.RecordingOutcome
import com.tttt.app.testing.FakeModelManager
import com.tttt.app.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val settings by lazy {
        AppSettings(
            PreferenceDataStoreFactory.create(scope = dataStoreScope) {
                temporaryFolder.newFile("settings.preferences_pb").apply { delete() }
            },
        )
    }
    private val modelManager = FakeModelManager()

    @After
    fun closeDataStore() = dataStoreScope.cancel()

    @Test
    fun firstLaunchShowsFirstRunScreen() = runTest {
        val viewModel = AppViewModel(settings, modelManager, MutableStateFlow(RecorderState.Idle))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(AppUiState.FIRST_RUN, viewModel.uiState.first { it != AppUiState.LOADING })
    }

    @Test
    fun downloadStartsDownloadAndRemembersChoice() = runTest {
        val viewModel = AppViewModel(settings, modelManager, MutableStateFlow(RecorderState.Idle))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onDownloadModelClick()

        assertEquals(1, modelManager.downloadsStarted)
        assertEquals(AppUiState.NOTES, viewModel.uiState.first { it == AppUiState.NOTES })
        assertEquals(true, settings.firstRunCompleted.first())
    }

    @Test
    fun skipRemembersChoiceWithoutDownloading() = runTest {
        val viewModel = AppViewModel(settings, modelManager, MutableStateFlow(RecorderState.Idle))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onSkipModelClick()

        assertEquals(AppUiState.NOTES, viewModel.uiState.first { it == AppUiState.NOTES })
        assertEquals(0, modelManager.downloadsStarted)
    }

    @Test
    fun knowsWhenARecordingIsGoingOn() = runTest {
        val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
        val viewModel = AppViewModel(settings, modelManager, recorderState)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.isRecording.collect {} }
        assertEquals(false, viewModel.isRecording.value)

        recorderState.value = RecorderState.Recording(1, Instant.parse("2026-11-28T10:00:00Z"), isTranscribing = true)
        assertEquals(true, viewModel.isRecording.value)

        recorderState.value = RecorderState.Ended(RecordingOutcome.Saved(1))
        assertEquals(false, viewModel.isRecording.value)
    }
}
