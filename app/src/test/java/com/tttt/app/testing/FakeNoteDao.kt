package com.tttt.app.testing

import com.tttt.app.data.note.Note
import com.tttt.app.data.note.NoteDao
import com.tttt.app.data.note.TranscriptionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Duration

/** In-memory [NoteDao] that behaves like the Room one. */
class FakeNoteDao : NoteDao {
    private val notes = MutableStateFlow<List<Note>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<Note>> = notes.map { all -> all.sortedByDescending { it.createdAt } }

    override fun observe(id: Long): Flow<Note?> = notes.map { all -> all.find { it.id == id } }

    override suspend fun get(id: Long): Note? = notes.value.find { it.id == id }

    override suspend fun getWithStatus(status: TranscriptionStatus): List<Note> =
        notes.value.filter { it.transcriptionStatus == status }.sortedBy { it.createdAt }

    override suspend fun insert(note: Note): Long {
        val id = nextId++
        notes.update { it + note.copy(id = id) }
        return id
    }

    override suspend fun updateDuration(id: Long, duration: Duration) = change(id) { it.copy(duration = duration) }

    override suspend fun updateTranscript(id: Long, transcript: String) =
        change(id) { it.copy(transcript = transcript) }

    override suspend fun updateStatus(id: Long, status: TranscriptionStatus) =
        change(id) { it.copy(transcriptionStatus = status) }

    override suspend fun updateTranscriptAndStatus(id: Long, transcript: String, status: TranscriptionStatus) =
        change(id) { it.copy(transcript = transcript, transcriptionStatus = status) }

    override suspend fun delete(id: Long) = notes.update { all -> all.filterNot { it.id == id } }

    private fun change(id: Long, transform: (Note) -> Note) =
        notes.update { all -> all.map { if (it.id == id) transform(it) else it } }
}
