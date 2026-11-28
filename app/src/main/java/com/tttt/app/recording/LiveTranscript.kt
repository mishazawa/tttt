package com.tttt.app.recording

/**
 * One phrase on the recording screen.
 *
 * @property id the phrase's first sample in the recording; it also orders the phrases.
 * @property text the transcribed text, or null while the phrase waits in the queue ("…").
 */
data class LivePhrase(val id: Long, val text: String?)

/**
 * The phrases of one recording while they are transcribed, in recording order. Phrases only
 * live here: once all are done, [text] becomes the note's transcript.
 *
 * @property failed whether the model failed on a phrase; the note then gets the error status.
 */
data class LiveTranscript(
    val phrases: List<LivePhrase> = emptyList(),
    val failed: Boolean = false,
) {
    /** Whether some phrases still wait for the model. */
    val hasQueuedPhrases: Boolean get() = phrases.any { it.text == null }

    /** The transcript so far: the done phrases joined with spaces. */
    val text: String get() = phrases.mapNotNull { it.text }.joinToString(" ")

    /** A phrase was cut from the audio and joins the queue. */
    fun queued(id: Long): LiveTranscript =
        copy(phrases = (phrases + LivePhrase(id, text = null)).sortedBy { it.id })

    /**
     * The model has transcribed phrase [id]. A phrase without words (a cough, noise) is dropped,
     * so it doesn't leave a gap.
     */
    fun transcribed(id: Long, text: String): LiveTranscript {
        val words = text.trim()
        return copy(
            phrases = if (words.isEmpty()) {
                phrases.filterNot { it.id == id }
            } else {
                phrases.map { if (it.id == id) it.copy(text = words) else it }
            },
        )
    }

    /** The model failed on phrase [id]. It is dropped and the whole transcript marked failed. */
    fun failedOn(id: Long): LiveTranscript = copy(phrases = phrases.filterNot { it.id == id }, failed = true)
}
