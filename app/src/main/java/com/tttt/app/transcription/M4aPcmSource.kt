package com.tttt.app.transcription

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/**
 * Decodes a recording's m4a (AAC) into the PCM the VAD and the model take, with the platform's
 * [MediaExtractor] and decoder ([MediaCodec] in synchronous mode). [SpeechPcmConverter] turns
 * whatever the decoder outputs into 16 kHz mono.
 *
 * Opening it reads the file, so create it off the main thread. Throws [IOException] if the file
 * has no audio track or can't be decoded. Not thread-safe; [close] it when done.
 */
class M4aPcmSource(file: File) : PcmSource {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val outputInfo = MediaCodec.BufferInfo()
    private var converter: SpeechPcmConverter

    private var inputEnded = false
    private var outputEnded = false

    /** Decoder polls in a row that gave nothing; too many means the decoder is stuck. */
    private var idlePolls = 0

    /** Converted samples not yet handed out by [read]. */
    private var pending = ShortArray(0)
    private var pendingOffset = 0

    init {
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track in $file")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            converter = converterFor(format)
            codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(format, null, null, 0)
                codec.start()
            } catch (e: Exception) {
                codec.release()
                throw e
            }
        } catch (e: Exception) {
            extractor.release()
            throw e as? IOException ?: IOException("Can't decode $file", e)
        }
    }

    override fun read(buffer: ShortArray): Int {
        while (pendingOffset == pending.size) {
            if (outputEnded) return -1
            decodeMore()
        }
        val count = minOf(buffer.size, pending.size - pendingOffset)
        pending.copyInto(buffer, startIndex = pendingOffset, endIndex = pendingOffset + count)
        pendingOffset += count
        return count
    }

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        extractor.release()
    }

    /** Feeds the decoder one AAC frame (if it has room) and takes one block of PCM (if ready). */
    private fun decodeMore() {
        if (!inputEnded) queueInput()
        val index = codec.dequeueOutputBuffer(outputInfo, TIMEOUT_US)
        when {
            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> converter = converterFor(codec.outputFormat)
            index >= 0 -> {
                idlePolls = 0
                takeOutput(index)
                if (outputInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputEnded = true
            }
            // Nothing ready yet; the caller asks again.
            ++idlePolls > MAX_IDLE_POLLS -> throw IOException("The decoder is stuck")
        }
    }

    private fun queueInput() {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return
        val buffer = checkNotNull(codec.getInputBuffer(index))
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputEnded = true
        } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }

    private fun takeOutput(index: Int) {
        try {
            if (outputInfo.size <= 0) return
            val buffer = checkNotNull(codec.getOutputBuffer(index))
            buffer.position(outputInfo.offset)
            buffer.limit(outputInfo.offset + outputInfo.size)
            val shorts = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
            val samples = ShortArray(shorts.remaining())
            shorts.get(samples)
            pending = converter.convert(samples)
            pendingOffset = 0
        } finally {
            codec.releaseOutputBuffer(index, false)
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L

        /** 10 ms each: give up after 5 s without output. */
        const val MAX_IDLE_POLLS = 500

        fun converterFor(format: MediaFormat): SpeechPcmConverter {
            val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }
            if (encoding != AudioFormat.ENCODING_PCM_16BIT) throw IOException("Unsupported PCM encoding $encoding")
            return SpeechPcmConverter(
                sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
            )
        }
    }
}
