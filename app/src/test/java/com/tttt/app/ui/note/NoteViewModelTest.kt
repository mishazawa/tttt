package com.tttt.app.ui.note

import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.testing.FakeNoteDao
import com.tttt.app.testing.MainDispatcherRule
import com.tttt.app.ui.notes.NotePreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun followsTheNote() = runTest {
        val repository = NoteRepository(FakeNoteDao(), temporaryFolder.newFolder())
        val id = repository.createNote(
            Instant.parse("2026-11-28T10:00:00Z"),
            Duration.ofSeconds(5),
            File("a.m4a"),
            TranscriptionStatus.TRANSCRIBING,
        )
        val viewModel = NoteViewModel(repository, id)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(NotePreview.Transcribing, viewModel.uiState.value.note?.preview)

        repository.saveTranscription(id, "Готово", TranscriptionStatus.DONE)
        assertEquals(NotePreview.Text("Готово"), viewModel.uiState.value.note?.preview)

        repository.delete(id)
        assertNull(viewModel.uiState.value.note)
    }
}
