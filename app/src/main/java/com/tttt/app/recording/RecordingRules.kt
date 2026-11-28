package com.tttt.app.recording

import com.tttt.app.data.note.TranscriptionStatus
import com.tttt.app.transcription.SPEECH_SAMPLE_RATE
import java.time.Duration

/** A recording shorter than one second is thrown away rather than becoming a note. */
const val MIN_RECORDING_SAMPLES = SPEECH_SAMPLE_RATE.toLong()

fun isTooShort(samples: Long): Boolean = samples < MIN_RECORDING_SAMPLES

/** The length of [samples] samples of speech audio. */
fun durationOfSamples(samples: Long): Duration = Duration.ofMillis(samples * 1000 / SPEECH_SAMPLE_RATE)

/** A note's status once its phrases are all transcribed. */
fun finalStatus(transcript: LiveTranscript): TranscriptionStatus =
    if (transcript.failed) TranscriptionStatus.ERROR else TranscriptionStatus.DONE
