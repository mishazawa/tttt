package com.tttt.app.recording

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Turns microphone audio into loudness levels for the wave: one level per [samplesPerLevel]
 * samples, from 0 (silence) to 1 (as loud as 16-bit audio gets).
 *
 * The level is the RMS in decibels, mapped linearly from [FLOOR_DB]..0 dBFS to 0..1, which
 * looks like what the ear hears better than raw amplitude does.
 */
class LevelMeter(private val samplesPerLevel: Int = SAMPLES_PER_LEVEL) {
    private var sumOfSquares = 0.0
    private var counted = 0

    /** Adds the next piece of audio and returns the levels of the windows completed by it. */
    fun add(samples: ShortArray, count: Int = samples.size): List<Float> {
        val levels = ArrayList<Float>(1)
        for (i in 0 until count) {
            val sample = samples[i] / FULL_SCALE
            sumOfSquares += sample * sample
            counted++
            if (counted == samplesPerLevel) {
                levels += levelOf(sqrt(sumOfSquares / counted))
                sumOfSquares = 0.0
                counted = 0
            }
        }
        return levels
    }

    companion object {
        /** 80 ms at 16 kHz: 12.5 levels per second. */
        const val SAMPLES_PER_LEVEL = 1280

        /** Quieter than this is drawn as silence. */
        const val FLOOR_DB = -55.0

        private const val FULL_SCALE = 32768.0

        /** Maps an RMS amplitude (0..1) to a level (0..1). */
        fun levelOf(rms: Double): Float {
            if (rms <= 0.0) return 0f
            val decibels = 20 * log10(rms)
            return ((decibels - FLOOR_DB) / -FLOOR_DB).coerceIn(0.0, 1.0).toFloat()
        }
    }
}
