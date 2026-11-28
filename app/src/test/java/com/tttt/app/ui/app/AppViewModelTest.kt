package com.tttt.app.ui.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.tttt.app.data.settings.AppSettings
import com.tttt.app.testing.FakeModelManager
import com.tttt.app.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
        val viewModel = AppViewModel(settings, modelManager)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(AppUiState.FIRST_RUN, viewModel.uiState.first { it != AppUiState.LOADING })
    }

    @Test
    fun downloadStartsDownloadAndRemembersChoice() = runTest {
        val viewModel = AppViewModel(settings, modelManager)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onDownloadModelClick()

        assertEquals(1, modelManager.downloadsStarted)
        assertEquals(AppUiState.NOTES, viewModel.uiState.first { it == AppUiState.NOTES })
        assertEquals(true, settings.firstRunCompleted.first())
    }

    @Test
    fun skipRemembersChoiceWithoutDownloading() = runTest {
        val viewModel = AppViewModel(settings, modelManager)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onSkipModelClick()

        assertEquals(AppUiState.NOTES, viewModel.uiState.first { it == AppUiState.NOTES })
        assertEquals(0, modelManager.downloadsStarted)
    }
}
