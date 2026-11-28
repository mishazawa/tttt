package com.tttt.app.data.note

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Duration
import java.time.Instant

@Database(entities = [Note::class], version = 1)
@TypeConverters(TimeConverters::class)
abstract class NoteDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    companion object {
        fun create(context: Context): NoteDatabase =
            Room.databaseBuilder(context, NoteDatabase::class.java, "notes.db").build()
    }
}

/** Stores times as epoch milliseconds and durations as milliseconds. */
class TimeConverters {
    @TypeConverter
    fun instantToMillis(instant: Instant): Long = instant.toEpochMilli()

    @TypeConverter
    fun millisToInstant(millis: Long): Instant = Instant.ofEpochMilli(millis)

    @TypeConverter
    fun durationToMillis(duration: Duration): Long = duration.toMillis()

    @TypeConverter
    fun millisToDuration(millis: Long): Duration = Duration.ofMillis(millis)
}
