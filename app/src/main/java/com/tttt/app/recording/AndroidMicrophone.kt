package com.tttt.app.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.tttt.app.transcription.SPEECH_SAMPLE_RATE

/**
 * The phone's microphone through [AudioRecord].
 *
 * A phone call is recognised without the phone-state permission, in two ways that cover
 * Android 8 to the newest versions:
 * - the audio mode leaves [AudioManager.MODE_NORMAL] while a call rings or is going on
 *   (cellular calls and messenger calls alike);
 * - on Android 10+, the system silences the app's recording when a call or another
 *   privileged app takes the microphone.
 */
class AndroidMicrophone(context: Context) : Microphone {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    override fun open(): MicrophoneResult {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return MicrophoneResult.Failed
        }
        if (isInCall()) return MicrophoneResult.Busy

        val minBufferBytes = AudioRecord.getMinBufferSize(SPEECH_SAMPLE_RATE, CHANNEL, ENCODING)
        if (minBufferBytes <= 0) return MicrophoneResult.Failed
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SPEECH_SAMPLE_RATE,
                CHANNEL,
                ENCODING,
                maxOf(minBufferBytes, BUFFER_BYTES),
            )
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "AudioRecord can't be created", e)
            return MicrophoneResult.Failed
        }
        // Failing to initialise or to start almost always means another app holds the microphone.
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return MicrophoneResult.Busy
        }
        try {
            record.startRecording()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "AudioRecord can't start", e)
            record.release()
            return MicrophoneResult.Busy
        }
        val input = AudioRecordInput(record)
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING || !input.readFirstAudio()) {
            input.close()
            return MicrophoneResult.Busy
        }
        return MicrophoneResult.Opened(input)
    }

    private fun isInCall() = audioManager.mode != AudioManager.MODE_NORMAL

    private inner class AudioRecordInput(private val record: AudioRecord) : AudioInput {
        private var firstAudio: ShortArray? = null

        /**
         * Reads the first piece of audio, which [read] returns later. Only then does Android 10+
         * know whether it silences the app because someone else has the microphone.
         */
        fun readFirstAudio(): Boolean {
            val buffer = ShortArray(FIRST_READ_SAMPLES)
            val count = record.read(buffer, 0, buffer.size)
            if (count <= 0 || isSilenced()) return false
            firstAudio = buffer.copyOf(count)
            return true
        }

        override fun read(buffer: ShortArray): Int {
            firstAudio?.let { first ->
                firstAudio = null
                if (first.size <= buffer.size) {
                    first.copyInto(buffer)
                    return first.size
                }
            }
            val count = record.read(buffer, 0, buffer.size)
            return if (count < 0) -1 else count
        }

        override fun isInterrupted(): Boolean =
            isInCall() || isSilenced() || record.recordingState != AudioRecord.RECORDSTATE_RECORDING

        private fun isSilenced(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                record.activeRecordingConfiguration?.isClientSilenced == true

        override fun close() {
            runCatching { record.stop() }
            record.release()
        }
    }

    private companion object {
        const val TAG = "AndroidMicrophone"
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

        /** Two seconds, so a short stall of the reading thread loses nothing. */
        const val BUFFER_BYTES = SPEECH_SAMPLE_RATE * 2 * 2

        /** 80 ms. */
        const val FIRST_READ_SAMPLES = 1280
    }
}
