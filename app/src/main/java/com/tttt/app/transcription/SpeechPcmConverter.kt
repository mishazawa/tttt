package com.tttt.app.transcription

import kotlin.math.roundToInt

/**
 * Turns decoded audio into what the VAD and the model take: 16-bit mono at [SPEECH_SAMPLE_RATE].
 * Channels are averaged, and other sample rates are resampled by linear interpolation.
 *
 * Our recordings are already 16 kHz mono, so normally this only passes the samples through;
 * the rest is a safety net in case a decoder outputs stereo or another rate.
 *
 * It remembers where it is between pieces, so the result doesn't depend on how the audio is cut.
 *
 * @param sampleRate the input's sample rate, in Hz.
 * @param channels the input's channel count; samples are interleaved.
 */
class SpeechPcmConverter(private val sampleRate: Int, private val channels: Int) {
    init {
        require(sampleRate > 0 && channels > 0) { "Bad audio format: $sampleRate Hz, $channels channels" }
    }

    /** Index of the first input frame of the next piece, counted from the start of the audio. */
    private var inputFrames = 0L

    /** The last input frame of the previous piece (mono), needed to interpolate across pieces. */
    private var lastFrame = 0f

    /** Index of the next output sample. */
    private var outputSamples = 0L

    /** Converts the first [count] samples of [input] (whole frames). */
    fun convert(input: ShortArray, count: Int = input.size): ShortArray {
        val mono = downmix(input, count / channels)
        if (sampleRate == SPEECH_SAMPLE_RATE) return ShortArray(mono.size) { mono[it].toPcm16() }
        return resample(mono)
    }

    private fun downmix(input: ShortArray, frames: Int): FloatArray = FloatArray(frames) { frame ->
        var sum = 0f
        for (channel in 0 until channels) sum += input[frame * channels + channel]
        sum / channels
    }

    private fun resample(mono: FloatArray): ShortArray {
        val output = ArrayList<Short>(mono.size * SPEECH_SAMPLE_RATE / sampleRate + 1)
        val lastAvailable = inputFrames + mono.size - 1
        while (true) {
            // The output sample lies at this many input frames from the start, as a fraction.
            val position = outputSamples * sampleRate
            val before = position / SPEECH_SAMPLE_RATE
            if (before + 1 > lastAvailable) break
            val fraction = (position % SPEECH_SAMPLE_RATE).toFloat() / SPEECH_SAMPLE_RATE
            val a = frameAt(before, mono)
            val b = frameAt(before + 1, mono)
            output += (a + (b - a) * fraction).toPcm16()
            outputSamples++
        }
        if (mono.isNotEmpty()) lastFrame = mono.last()
        inputFrames += mono.size
        return output.toShortArray()
    }

    /** Input frame [index]: from this piece, or the last one of the previous piece. */
    private fun frameAt(index: Long, mono: FloatArray): Float =
        if (index < inputFrames) lastFrame else mono[(index - inputFrames).toInt()]

    private fun Float.toPcm16(): Short =
        roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
}
