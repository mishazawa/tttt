package com.tttt.app.transcription

/** Sample rate of the mono PCM that the VAD and the model expect, in Hz. */
const val SPEECH_SAMPLE_RATE = 16_000

/** Longest phrase: speech without a pause is cut here. */
const val MAX_PHRASE_SECONDS = 20f

/**
 * A piece of the recording from one pause to the next, at most [MAX_PHRASE_SECONDS] long.
 *
 * @property startSample where the phrase starts, counted in samples from the start of the audio.
 * @property samples mono PCM at [SPEECH_SAMPLE_RATE], floats in -1..1.
 */
class Phrase(val startSample: Long, val samples: FloatArray)

/** Converts the first [count] 16-bit PCM samples to the floats in -1..1 that the VAD and the model take. */
fun ShortArray.toSpeechFloats(count: Int = size): FloatArray = FloatArray(count) { this[it] / 32768f }
