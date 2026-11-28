package com.tttt.app.recording

import android.util.Log
import com.tttt.app.transcription.Phrase
import com.tttt.app.transcription.PhraseDetector
import com.tttt.app.transcription.toSpeechFloats
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * The audio pipeline of one recording. The microphone is read on its own and never waits for
 * anything else; each piece of audio then goes two ways, each with its own queue:
 * - to the [writer], which keeps it on disk (PCM) and encodes it (m4a);
 * - to the [phraseDetector], which cuts it into phrases for the model. It's null when the
 *   model isn't downloaded.
 *
 * @param onAudio called on the reading thread after each piece, with the total number of
 *   samples recorded and the levels the piece completed.
 * @param onPhrase called for each phrase the detector cuts, in order.
 */
internal class RecordingSession(
    private val input: AudioInput,
    private val writer: RecordingWriter,
    private val phraseDetector: PhraseDetector?,
    private val ioDispatcher: CoroutineDispatcher,
    private val cpuDispatcher: CoroutineDispatcher,
    private val onAudio: (samples: Long, levels: List<Float>) -> Unit,
    private val onPhrase: suspend (Phrase) -> Unit,
) {
    @Volatile
    private var stopRequested = false

    /** Ends the recording soon after; [run] then completes the files and returns. */
    fun stop() {
        stopRequested = true
    }

    /**
     * Records until [stop], a phone call, a microphone failure or full storage. Returns once
     * all audio is written and every phrase has been passed to [onPhrase].
     */
    suspend fun run(): SessionResult = coroutineScope {
        val toWriter = Channel<ShortArray>(Channel.UNLIMITED)
        val toDetector = phraseDetector?.let { Channel<ShortArray>(Channel.UNLIMITED) }

        val writing = launch(ioDispatcher) {
            var storageFull = false
            for (piece in toWriter) {
                if (storageFull) continue
                try {
                    writer.write(piece)
                } catch (e: IOException) {
                    Log.w(TAG, "Storage is full, stopping the recording", e)
                    storageFull = true
                    stop()
                }
            }
        }
        val detecting = if (phraseDetector != null && toDetector != null) {
            launch(cpuDispatcher) {
                for (piece in toDetector) {
                    phraseDetector.accept(piece.toSpeechFloats()).forEach { onPhrase(it) }
                }
                phraseDetector.flush().forEach { onPhrase(it) }
            }
        } else {
            null
        }

        withContext(ioDispatcher) {
            readMicrophone { piece ->
                toWriter.trySend(piece)
                toDetector?.trySend(piece)
            }
        }
        toWriter.close()
        toDetector?.close()
        writing.join()
        detecting?.join()

        val audioComplete = withContext(ioDispatcher) { writer.finish() }
        SessionResult(samples = writer.samplesWritten, audioComplete = audioComplete)
    }

    private fun readMicrophone(send: (ShortArray) -> Unit) {
        val levelMeter = LevelMeter()
        var samples = 0L
        var samplesSinceCheck = 0
        while (!stopRequested) {
            val buffer = ShortArray(READ_SAMPLES)
            val count = input.read(buffer)
            if (count < 0) {
                Log.w(TAG, "The microphone stopped delivering audio")
                break
            }
            if (count == 0) continue
            val piece = if (count == buffer.size) buffer else buffer.copyOf(count)
            send(piece)
            samples += count
            onAudio(samples, levelMeter.add(piece))

            samplesSinceCheck += count
            if (samplesSinceCheck >= INTERRUPTION_CHECK_SAMPLES) {
                samplesSinceCheck = 0
                if (input.isInterrupted()) {
                    Log.i(TAG, "Interrupted (phone call or microphone taken), stopping")
                    break
                }
            }
        }
    }

    private companion object {
        const val TAG = "RecordingSession"

        /** 80 ms per read, one wave level each. */
        const val READ_SAMPLES = LevelMeter.SAMPLES_PER_LEVEL

        /** Half a second. */
        const val INTERRUPTION_CHECK_SAMPLES = 8000
    }
}

/**
 * @property samples how much audio is safely in the PCM file.
 * @property audioComplete whether the m4a was completed; if not, the PCM file has to be kept.
 */
internal data class SessionResult(val samples: Long, val audioComplete: Boolean)
