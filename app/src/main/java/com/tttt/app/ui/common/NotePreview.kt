package com.tttt.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.tttt.app.R
import com.tttt.app.data.note.Note
import com.tttt.app.data.note.TranscriptionStatus

/** What a note shows as its text: the transcript, or why there is none. */
sealed interface NotePreview {
    data class Text(val text: String) : NotePreview
    data object WaitingForModel : NotePreview
    data object Transcribing : NotePreview
    data object Failed : NotePreview

    /** Transcribed, but the recording had no speech. */
    data object Silence : NotePreview
}

fun previewOf(note: Note): NotePreview = when {
    note.transcript.isNotBlank() -> NotePreview.Text(note.transcript.trim())
    else -> when (note.transcriptionStatus) {
        TranscriptionStatus.WAITING_FOR_MODEL -> NotePreview.WaitingForModel
        TranscriptionStatus.TRANSCRIBING -> NotePreview.Transcribing
        TranscriptionStatus.ERROR -> NotePreview.Failed
        TranscriptionStatus.DONE -> NotePreview.Silence
    }
}

/** The text to show for [preview]; the same wording in the list and on the note screen. */
@Composable
fun notePreviewText(preview: NotePreview): String = when (preview) {
    is NotePreview.Text -> preview.text
    NotePreview.WaitingForModel -> stringResource(R.string.note_preview_waiting_for_model)
    NotePreview.Transcribing -> stringResource(R.string.note_preview_transcribing)
    NotePreview.Failed -> stringResource(R.string.note_preview_error)
    NotePreview.Silence -> stringResource(R.string.note_preview_silence)
}
