package com.tttt.app.transcription

/** Regroups audio that arrives in pieces of any length into windows of exactly [size] samples. */
class SampleWindows(private val size: Int) {
    private val buffer = FloatArray(size)
    private var buffered = 0

    /** Adds [samples] and calls [onWindow] for every window that is now full. */
    fun add(samples: FloatArray, onWindow: (FloatArray) -> Unit) {
        var offset = 0
        while (offset < samples.size) {
            val count = minOf(size - buffered, samples.size - offset)
            samples.copyInto(buffer, destinationOffset = buffered, startIndex = offset, endIndex = offset + count)
            buffered += count
            offset += count
            if (buffered == size) {
                onWindow(buffer.copyOf())
                buffered = 0
            }
        }
    }

    /** Returns the samples of the last, not yet full window (or null) and empties the buffer. */
    fun remainder(): FloatArray? {
        if (buffered == 0) return null
        val rest = buffer.copyOf(buffered)
        buffered = 0
        return rest
    }
}
