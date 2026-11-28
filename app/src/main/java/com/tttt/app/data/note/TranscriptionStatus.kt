package com.tttt.app.data.note

/** Where a note's transcript stands. Editing the text by hand never changes it. */
enum class TranscriptionStatus {
    /** Recorded while the model wasn't downloaded. Transcribed once the model arrives. */
    WAITING_FOR_MODEL,

    /** Phrases are being transcribed: during recording and while the queue finishes after stop. */
    TRANSCRIBING,

    /** The transcript is complete. It can still be empty if the recording had no phrases. */
    DONE,

    /** Transcription failed. The note screen offers a retry. */
    ERROR,
}
