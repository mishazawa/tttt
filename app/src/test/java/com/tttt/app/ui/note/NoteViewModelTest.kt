package com.tttt.app.ui.note

import com.tttt.app.data.model.ModelState
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.testing.FakeNoteDao
import com.tttt.app.testing.MainDispatcherRule
import com.tttt.app.transcription.BackgroundTranscription
import com.tttt.app.transcription.TranscriptionRequest
import com.tttt.app.ui.common.NotePreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private val modelState = MutableStateFlow<ModelState>(ModelState.Ready)
    private val scheduled = mutableListOf<TranscriptionRequest>()
    private lateinit var repository: NoteRepository
    private lateinit var audioFile: File

    /** A view model for a new note with [transcript] and [status], followed by the test. */
    private suspend fun TestScope.noteScreen(
        transcript: String = "",
        status: TranscriptionStatus = TranscriptionStatus.DONE,
    ): Pair<NoteViewModel, Long> {
        val recordings = temporaryFolder.newFolder()
        repository = NoteRepository(FakeNoteDao(), recordings, ioDispatcher = mainDispatcherRule.dispatcher)
        audioFile = File(recordings, "note.m4a").apply { writeText("m4a") }
        val id = repository.createNote(
            createdAt = Instant.parse("2026-11-28T10:00:00Z"),
            duration = Duration.ofSeconds(5),
            audioFile = audioFile,
            transcriptionStatus = status,
            transcript = transcript,
        )
        val transcription = BackgroundTranscription(
            noteRepository = repository,
            modelState = modelState,
            isRecordingComplete = { true },
            transcribeRecording = { "Новый текст" },
            schedule = { scheduled += it },
        )
        val viewModel = NoteViewModel(repository, transcription, id)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel to id
    }

    private suspend fun stored(id: Long) = repository.getNote(id)!!

    @Test
    fun followsTheNote() = runTest {
        val (viewModel, id) = noteScreen(status = TranscriptionStatus.TRANSCRIBING)
        assertEquals(NotePreview.Transcribing, viewModel.uiState.value.note?.text)

        repository.saveTranscription(id, "Готово", TranscriptionStatus.DONE)
        assertEquals(NotePreview.Text("Готово"), viewModel.uiState.value.note?.text)
    }

    @Test
    fun editingSavesTheTextAndKeepsTheStatus() = runTest {
        val (viewModel, id) = noteScreen(transcript = "Купить молоко", status = TranscriptionStatus.ERROR)

        viewModel.onEditClick()
        assertTrue(viewModel.uiState.value.isEditing)
        assertEquals("Купить молоко", viewModel.uiState.value.draft)

        viewModel.onDraftChange("Купить молоко і хліб ")
        viewModel.onDoneClick()

        assertFalse(viewModel.uiState.value.isEditing)
        assertEquals("Купить молоко і хліб", stored(id).transcript)
        assertEquals(TranscriptionStatus.ERROR, stored(id).transcriptionStatus)
    }

    @Test
    fun noEditingWhileTranscribing() = runTest {
        val (viewModel, _) = noteScreen(status = TranscriptionStatus.TRANSCRIBING)

        assertFalse(viewModel.uiState.value.canEdit)
        viewModel.onEditClick()
        assertFalse(viewModel.uiState.value.isEditing)
    }

    @Test
    fun aDraftIsDroppedWhenTranscriptionStartsMeanwhile() = runTest {
        val (viewModel, id) = noteScreen(transcript = "Старый", status = TranscriptionStatus.WAITING_FOR_MODEL)
        viewModel.onEditClick()
        viewModel.onDraftChange("Черновик")

        repository.updateTranscriptionStatus(id, TranscriptionStatus.TRANSCRIBING)
        assertFalse(viewModel.uiState.value.canEdit)
        viewModel.onDoneClick()

        assertFalse(viewModel.uiState.value.isEditing)
        assertEquals("Старый", stored(id).transcript)
    }

    @Test
    fun deletesAfterConfirmationAndCloses() = runTest {
        val (viewModel, id) = noteScreen(transcript = "Текст")

        viewModel.onDeleteClick()
        assertEquals(NoteDialog.CONFIRM_DELETE, viewModel.uiState.value.dialog)
        viewModel.onDeleteConfirm()

        assertNull(viewModel.uiState.value.dialog)
        assertTrue(viewModel.uiState.value.isClosed)
        assertNull(repository.getNote(id))
        assertFalse(audioFile.exists())
    }

    @Test
    fun cancellingTheDeleteKeepsTheNote() = runTest {
        val (viewModel, id) = noteScreen(transcript = "Текст")

        viewModel.onDeleteClick()
        viewModel.onDialogDismiss()

        assertNull(viewModel.uiState.value.dialog)
        assertFalse(viewModel.uiState.value.isClosed)
        assertEquals("Текст", stored(id).transcript)
    }

    @Test
    fun retryWithoutTextStartsAtOnce() = runTest {
        val (viewModel, id) = noteScreen(status = TranscriptionStatus.ERROR)
        assertTrue(viewModel.uiState.value.canRetry)

        viewModel.onRetryClick()

        assertNull(viewModel.uiState.value.dialog)
        assertEquals(TranscriptionStatus.TRANSCRIBING, stored(id).transcriptionStatus)
        assertEquals(listOf(TranscriptionRequest.OneNote(id)), scheduled)
        assertFalse(viewModel.uiState.value.canRetry)
    }

    @Test
    fun retryWithTextAsksFirst() = runTest {
        val (viewModel, id) = noteScreen(transcript = "Набрано руками", status = TranscriptionStatus.ERROR)

        viewModel.onRetryClick()
        assertEquals(NoteDialog.CONFIRM_REPLACE_TEXT, viewModel.uiState.value.dialog)
        assertTrue(scheduled.isEmpty())

        viewModel.onReplaceTextConfirm()
        assertNull(viewModel.uiState.value.dialog)
        assertEquals(TranscriptionStatus.TRANSCRIBING, stored(id).transcriptionStatus)
        assertEquals(listOf(TranscriptionRequest.OneNote(id)), scheduled)
    }

    @Test
    fun retryWithTextCanBeCancelled() = runTest {
        val (viewModel, id) = noteScreen(transcript = "Набрано руками", status = TranscriptionStatus.ERROR)

        viewModel.onRetryClick()
        viewModel.onDialogDismiss()

        assertTrue(scheduled.isEmpty())
        assertEquals(TranscriptionStatus.ERROR, stored(id).transcriptionStatus)
    }

    @Test
    fun retryWithoutTheModelWaitsForItAndSaysSo() = runTest {
        modelState.value = ModelState.Missing
        val (viewModel, id) = noteScreen(status = TranscriptionStatus.ERROR)

        viewModel.onRetryClick()

        assertEquals(TranscriptionStatus.WAITING_FOR_MODEL, stored(id).transcriptionStatus)
        assertEquals(NoteMessage.RETRY_WAITS_FOR_MODEL, viewModel.uiState.value.message)
        viewModel.onMessageShown()
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun closesWhenTheNoteIsGone() = runTest {
        val (viewModel, id) = noteScreen()
        assertFalse(viewModel.uiState.value.isClosed)

        repository.delete(id)

        assertTrue(viewModel.uiState.value.isClosed)
    }
}
