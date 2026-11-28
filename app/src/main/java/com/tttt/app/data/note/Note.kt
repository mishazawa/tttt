package com.tttt.app.data.note

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Duration
import java.time.Instant

/**
 * One dictated thought: its recording and the transcript of it.
 *
 * @property createdAt when the recording started.
 * @property audioPath absolute path of the m4a recording in the app's internal storage.
 * @property transcript the whole text in one piece; empty until something is transcribed.
 */
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    val duration: Duration,
    @ColumnInfo(name = "audio_path") val audioPath: String,
    val transcript: String = "",
    @ColumnInfo(name = "transcription_status") val transcriptionStatus: TranscriptionStatus,
)
