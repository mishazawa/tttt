package com.tttt.app.data.note

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.Duration

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY created_at DESC")
    fun observeAll(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observe(id: Long): Flow<Note?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: Long): Note?

    @Query("SELECT * FROM notes WHERE transcription_status = :status ORDER BY created_at")
    suspend fun getWithStatus(status: TranscriptionStatus): List<Note>

    @Insert
    suspend fun insert(note: Note): Long

    @Query("UPDATE notes SET duration = :duration WHERE id = :id")
    suspend fun updateDuration(id: Long, duration: Duration)

    @Query("UPDATE notes SET transcript = :transcript WHERE id = :id")
    suspend fun updateTranscript(id: Long, transcript: String)

    @Query("UPDATE notes SET transcription_status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: TranscriptionStatus)

    @Query("UPDATE notes SET transcript = :transcript, transcription_status = :status WHERE id = :id")
    suspend fun updateTranscriptAndStatus(id: Long, transcript: String, status: TranscriptionStatus)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)
}
