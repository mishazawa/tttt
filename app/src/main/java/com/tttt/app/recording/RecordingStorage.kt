package com.tttt.app.recording

import android.util.Log
import java.io.IOException

/** Writes recordings to their files; see [RecordingFiles] for the layout. */
interface RecordingStorage {
    /** Creates the files of a new recording. Throws [IOException] if it can't. */
    fun startWriting(files: RecordingFiles): RecordingWriter

    /**
     * Makes the m4a from the PCM file, for a recording whose encoding didn't complete.
     * Returns whether the m4a is now complete.
     */
    fun encodeFromPcm(files: RecordingFiles): Boolean
}

/** Writes one recording as it is being made. Not thread-safe: use it from one thread at a time. */
interface RecordingWriter {
    /** Samples that are safely in the PCM file. */
    val samplesWritten: Long

    /** Adds audio. Throws [IOException] when the storage is full. */
    fun write(samples: ShortArray)

    /** Ends the recording and closes the files. Returns whether the m4a is complete. */
    fun finish(): Boolean
}

/** [RecordingStorage] that keeps the raw PCM and encodes it to AAC m4a at the same time. */
class M4aRecordingStorage : RecordingStorage {
    override fun startWriting(files: RecordingFiles): RecordingWriter = M4aRecordingWriter(files)

    override fun encodeFromPcm(files: RecordingFiles): Boolean = try {
        AacEncoder(files.partialAudio).use { encoder ->
            PcmFileReader(files.pcm).use { reader ->
                val buffer = ShortArray(ENCODE_CHUNK_SAMPLES)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    encoder.encode(buffer, count)
                }
            }
            encoder.finish()
        }
        completeAudio(files)
    } catch (e: Exception) {
        Log.w(TAG, "Encoding ${files.pcm} failed", e)
        files.partialAudio.delete()
        false
    }

    private inner class M4aRecordingWriter(private val files: RecordingFiles) : RecordingWriter {
        private val pcm = PcmFileWriter(files.pcm)

        /** Null once the encoder has failed: the m4a is then made from the PCM at the end. */
        private var encoder: AacEncoder? = try {
            AacEncoder(files.partialAudio)
        } catch (e: IOException) {
            Log.w(TAG, "No live encoding, the m4a will be made at the end", e)
            null
        }

        override var samplesWritten = 0L
            private set

        override fun write(samples: ShortArray) {
            pcm.write(samples)
            samplesWritten += samples.size
            encoder?.let { encoder ->
                try {
                    encoder.encode(samples)
                } catch (e: Exception) {
                    Log.w(TAG, "Live encoding failed, the m4a will be made at the end", e)
                    encoder.close()
                    this.encoder = null
                }
            }
        }

        override fun finish(): Boolean {
            pcm.close()
            val encoded = encoder?.let { encoder ->
                try {
                    encoder.finish()
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "Finishing the m4a failed", e)
                    false
                } finally {
                    encoder.close()
                }
            } ?: false
            encoder = null
            if (encoded && completeAudio(files)) return true
            files.partialAudio.delete()
            return encodeFromPcm(files)
        }
    }

    private companion object {
        const val TAG = "M4aRecordingStorage"
        const val ENCODE_CHUNK_SAMPLES = 4096

        fun completeAudio(files: RecordingFiles): Boolean = files.partialAudio.renameTo(files.audio)
    }
}
