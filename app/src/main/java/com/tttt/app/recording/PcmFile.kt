package com.tttt.app.recording

import com.tttt.app.transcription.PcmSource
import com.tttt.app.transcription.SPEECH_SAMPLE_RATE
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Bytes per sample of 16-bit PCM. */
private const val BYTES_PER_SAMPLE = 2

/** Number of complete samples in a raw PCM file. */
fun pcmSampleCount(file: File): Long = file.length() / BYTES_PER_SAMPLE

/**
 * Appends 16-bit little-endian PCM to [file]. Each [write] goes straight to the operating
 * system, so the audio is safe if the app's process dies. Every [syncEverySamples] it also
 * asks the system to put it on the flash, against the phone switching off.
 */
class PcmFileWriter(
    file: File,
    private val syncEverySamples: Long = SYNC_EVERY_SAMPLES,
) : AutoCloseable {
    private val output = FileOutputStream(file, true)
    private var bytes = ByteArray(0)
    private var samplesSinceSync = 0L

    /** Throws [IOException] when the storage is full. */
    fun write(samples: ShortArray, count: Int = samples.size) {
        if (bytes.size < count * BYTES_PER_SAMPLE) bytes = ByteArray(count * BYTES_PER_SAMPLE)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples, 0, count)
        output.write(bytes, 0, count * BYTES_PER_SAMPLE)
        samplesSinceSync += count
        if (samplesSinceSync >= syncEverySamples) {
            output.fd.sync()
            samplesSinceSync = 0
        }
    }

    override fun close() = output.close()

    private companion object {
        const val SYNC_EVERY_SAMPLES = 5L * SPEECH_SAMPLE_RATE
    }
}

/** Reads a raw PCM file written by [PcmFileWriter]. */
class PcmFileReader(file: File) : PcmSource {
    private val input = FileInputStream(file).buffered()
    private var bytes = ByteArray(0)

    override fun read(buffer: ShortArray): Int {
        val wanted = buffer.size * BYTES_PER_SAMPLE
        if (bytes.size < wanted) bytes = ByteArray(wanted)
        var filled = 0
        while (filled < wanted) {
            val read = input.read(bytes, filled, wanted - filled)
            if (read < 0) break
            filled += read
        }
        val samples = filled / BYTES_PER_SAMPLE
        if (samples == 0) return -1
        ByteBuffer.wrap(bytes, 0, samples * BYTES_PER_SAMPLE).order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer().get(buffer, 0, samples)
        return samples
    }

    override fun close() = input.close()
}
