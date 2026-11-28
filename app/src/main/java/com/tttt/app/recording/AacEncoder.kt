package com.tttt.app.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.tttt.app.transcription.SPEECH_SAMPLE_RATE
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/**
 * Encodes 16-bit mono PCM at [SPEECH_SAMPLE_RATE] into an AAC m4a file with the platform's
 * encoder ([MediaCodec] in synchronous mode) and [MediaMuxer].
 *
 * The file is only playable after [finish]: the muxer writes the index at the end. Not
 * thread-safe: call it from one thread at a time.
 */
class AacEncoder(output: File) : AutoCloseable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer: MediaMuxer
    private val outputInfo = MediaCodec.BufferInfo()
    private var track = NO_TRACK
    private var samplesQueued = 0L

    init {
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SPEECH_SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT_BYTES)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            codec.release()
            throw IOException("Can't start the AAC encoder", e)
        }
    }

    /** Encodes the first [count] samples. */
    fun encode(samples: ShortArray, count: Int = samples.size) {
        var offset = 0
        while (offset < count) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) {
                drain(endOfStream = false)
                continue
            }
            val buffer = checkNotNull(codec.getInputBuffer(index))
            buffer.clear()
            val n = minOf(count - offset, buffer.remaining() / BYTES_PER_SAMPLE)
            buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(samples, offset, n)
            codec.queueInputBuffer(index, 0, n * BYTES_PER_SAMPLE, presentationTimeUs(), 0)
            samplesQueued += n
            offset += n
        }
        drain(endOfStream = false)
    }

    /** Encodes what's left and completes the file. Throws [IOException] if there is no audio. */
    fun finish() {
        var index: Int
        do {
            index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) drain(endOfStream = false)
        } while (index < 0)
        codec.queueInputBuffer(index, 0, 0, presentationTimeUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(endOfStream = true)
        if (track == NO_TRACK) throw IOException("No audio was encoded")
        muxer.stop()
    }

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        runCatching { muxer.release() }
    }

    private fun presentationTimeUs() = samplesQueued * MICROS_PER_SECOND / SPEECH_SAMPLE_RATE

    /**
     * Moves the encoded frames to the muxer. Without [endOfStream] it takes what's ready and
     * returns; with it, it waits for the encoder's last frame.
     */
    private fun drain(endOfStream: Boolean) {
        var waits = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(outputInfo, if (endOfStream) TIMEOUT_US else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return
                    if (++waits > MAX_END_WAITS) throw IOException("The encoder didn't finish")
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }
                index >= 0 -> {
                    writeFrame(index)
                    if (outputInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private fun writeFrame(index: Int) {
        val isConfig = outputInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        // The codec config is already in the track's format, which the muxer got in addTrack.
        if (!isConfig && outputInfo.size > 0 && track != NO_TRACK) {
            val frame = checkNotNull(codec.getOutputBuffer(index))
            frame.position(outputInfo.offset)
            frame.limit(outputInfo.offset + outputInfo.size)
            muxer.writeSampleData(track, frame, outputInfo)
        }
        codec.releaseOutputBuffer(index, false)
    }

    private companion object {
        const val NO_TRACK = -1
        const val BYTES_PER_SAMPLE = 2
        const val MICROS_PER_SECOND = 1_000_000L

        /** Plenty for speech in mono at 16 kHz: about 14 MB per hour. */
        const val BIT_RATE = 32_000
        const val MAX_INPUT_BYTES = 16 * 1024
        const val TIMEOUT_US = 10_000L

        /** 10 ms each: give up after 5 s of waiting for the last frame. */
        const val MAX_END_WAITS = 500
    }
}
