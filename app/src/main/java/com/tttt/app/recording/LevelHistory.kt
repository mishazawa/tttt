package com.tttt.app.recording

/**
 * All levels of a recording so far, oldest first. Immutable for its readers: [plus] returns a
 * new history and leaves this one as it was.
 *
 * Recordings can be long (12.5 levels a second), so [plus] doesn't copy the whole list each
 * time. Histories share one growing array, and appending to the newest history only writes past
 * the end that older histories can see.
 */
class LevelHistory private constructor(private val buffer: Buffer, val size: Int) {

    operator fun get(index: Int): Float {
        if (index !in 0 until size) throw IndexOutOfBoundsException("$index of $size")
        return buffer.values[index]
    }

    fun isEmpty(): Boolean = size == 0

    /** Returns this history with [level] appended. */
    operator fun plus(level: Float): LevelHistory {
        val target = if (buffer.filled == size && size < buffer.values.size) {
            buffer
        } else {
            // Either the array is full, or a newer history has already appended to it.
            Buffer(buffer.values.copyOf(maxOf(MIN_CAPACITY, size * 2)), filled = size)
        }
        target.values[size] = level
        target.filled = size + 1
        return LevelHistory(target, size + 1)
    }

    override fun equals(other: Any?): Boolean =
        other is LevelHistory && other.size == size && (other.buffer === buffer || contentEquals(other))

    override fun hashCode(): Int = size

    override fun toString(): String = (0 until size).joinToString(prefix = "[", postfix = "]") { get(it).toString() }

    private fun contentEquals(other: LevelHistory): Boolean = (0 until size).all { get(it) == other[it] }

    private class Buffer(val values: FloatArray, var filled: Int)

    companion object {
        private const val MIN_CAPACITY = 1024

        val EMPTY = LevelHistory(Buffer(FloatArray(0), filled = 0), size = 0)

        fun of(vararg levels: Float): LevelHistory = levels.fold(EMPTY) { history, level -> history + level }
    }
}
