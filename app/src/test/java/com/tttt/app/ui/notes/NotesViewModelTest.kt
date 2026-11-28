package com.tttt.app.ui.notes

import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.testing.FakeModelManager
import com.tttt.app.testing.FakeNoteDao
import com.tttt.app.testing.MainDispatcherRule
import com.tttt.app.ui.common.NotePreview
import com.tttt.app.ui.common.previewOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val modelManager = FakeModelManager(ModelState.Missing)
    private val repository by lazy { NoteRepository(FakeNoteDao(), temporaryFolder.newFolder()) }
    private val createdAt = Instant.parse("2026-11-28T10:00:00Z")

    @Test
    fun startsLoading() {
        val viewModel = NotesViewModel(repository, modelManager)
        assertTrue(viewModel.uiState.value.isLoading)
    }

    @Test
    fun showsNotesNewestFirstWithModelState() = runTest {
        repository.createNote(createdAt, Duration.ofSeconds(74), File("a.m4a"), TranscriptionStatus.WAITING_FOR_MODEL)
        repository.createNote(
            createdAt.plusSeconds(60), Duration.ofSeconds(5), File("b.m4a"), TranscriptionStatus.DONE, "Привіт",
        )
        val viewModel = NotesViewModel(repository, modelManager)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(ModelState.Missing, state.modelState)
        assertEquals(listOf(NotePreview.Text("Привіт"), NotePreview.WaitingForModel), state.notes.map { it.preview })
        assertEquals(Duration.ofSeconds(5), state.notes.first().duration)
    }

    @Test
    fun followsModelStateChanges() = runTest {
        val viewModel = NotesViewModel(repository, modelManager)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        modelManager.state.value = ModelState.Downloading(downloadedBytes = 10, totalBytes = 100)

        assertEquals(ModelState.Downloading(10, 100), viewModel.uiState.value.modelState)
    }

    @Test
    fun downloadClickStartsDownload() {
        val viewModel = NotesViewModel(repository, modelManager)

        viewModel.onDownloadModelClick()

        assertEquals(1, modelManager.downloadsStarted)
    }

    private fun note(transcript: String, status: TranscriptionStatus) = Note(
        createdAt = createdAt,
        duration = Duration.ZERO,
        audioPath = "a.m4a",
        transcript = transcript,
        transcriptionStatus = status,
    )

    @Test
    fun previewShowsTextWheneverThereIsSome() {
        assertEquals(NotePreview.Text("Текст"), previewOf(note(" Текст ", TranscriptionStatus.TRANSCRIBING)))
        assertEquals(NotePreview.Text("Текст"), previewOf(note("Текст", TranscriptionStatus.ERROR)))
    }

    @Test
    fun previewExplainsMissingText() {
        assertEquals(NotePreview.WaitingForModel, previewOf(note("", TranscriptionStatus.WAITING_FOR_MODEL)))
        assertEquals(NotePreview.Transcribing, previewOf(note("", TranscriptionStatus.TRANSCRIBING)))
        assertEquals(NotePreview.Failed, previewOf(note("", TranscriptionStatus.ERROR)))
        assertEquals(NotePreview.Silence, previewOf(note(" ", TranscriptionStatus.DONE)))
    }
}
