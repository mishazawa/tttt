package com.tttt.app.testing

import com.tttt.app.recording.AudioInput
import com.tttt.app.recording.Microphone
import com.tttt.app.recording.MicrophoneResult
import com.tttt.app.recording.PcmFileWriter
import com.tttt.app.recording.RecordingFiles
import com.tttt.app.recording.RecordingStorage
import com.tttt.app.recording.RecordingWriter
import java.io.IOException

/**
 * Microphone audio from a script: [samples] samples of a quiet tone, then the end (-1).
 *
 * @param onRead called before each read with the number of samples delivered so far, e.g. to
 *   press stop in the middle of the recording.
 * @param interruptAfterSamples [isInterrupted] turns true from here on, like a phone call.
 */
class FakeAudioInput(
    private val samples: Int,
    private val onRead: (delivered: Int) -> Unit = {},
    private val interruptAfterSamples: Int = Int.MAX_VALUE,
) : AudioInput {
    var delivered = 0
        private set
    var closed = false
        private set

    override fun read(buffer: ShortArray): Int {
        onRead(delivered)
        val count = minOf(buffer.size, samples - delivered)
        if (count <= 0) return -1
        for (i in 0 until count) buffer[i] = if ((delivered + i) % 20 < 10) 1000 else -1000
        delivered += count
        return count
    }

    override fun isInterrupted(): Boolean = delivered >= interruptAfterSamples

    override fun close() {
        closed = true
    }
}

class FakeMicrophone(private val result: () -> MicrophoneResult) : Microphone {
    override fun open(): MicrophoneResult = result()
}

/**
 * Writes the real PCM file; "encodes" by writing a few bytes into the m4a.
 *
 * @param liveEncodingWorks whether the m4a is complete at the end of a recording.
 * @param encodeFromPcmWorks whether making the m4a from the PCM works.
 * @param storageFullAfterSamples writing more than this throws, as when storage is full.
 */
class FakeRecordingStorage(
    var liveEncodingWorks: Boolean = true,
    var encodeFromPcmWorks: Boolean = true,
    private val storageFullAfterSamples: Long = Long.MAX_VALUE,
) : RecordingStorage {
    val encodedFromPcm = mutableListOf<RecordingFiles>()

    override fun startWriting(files: RecordingFiles): RecordingWriter = object : RecordingWriter {
        private val pcm = PcmFileWriter(files.pcm)
        override var samplesWritten = 0L

        override fun write(samples: ShortArray) {
            if (samplesWritten + samples.size > storageFullAfterSamples) throw IOException("No space left")
            pcm.write(samples)
            samplesWritten += samples.size
        }

        override fun finish(): Boolean {
            pcm.close()
            if (liveEncodingWorks) files.audio.writeText("m4a")
            return liveEncodingWorks
        }
    }

    override fun encodeFromPcm(files: RecordingFiles): Boolean {
        encodedFromPcm += files
        if (encodeFromPcmWorks) files.audio.writeText("m4a")
        return encodeFromPcmWorks
    }
}
