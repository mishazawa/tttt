package com.tttt.app.testing

import com.tttt.app.transcription.Phrase
import com.tttt.app.transcription.PhraseDetector
import com.tttt.app.transcription.Transcriber

/** Cuts a phrase every [phraseSamples] samples; [flush] returns the rest as a last phrase. */
class FakePhraseDetector(private val phraseSamples: Int) : PhraseDetector {
    private var pending = FloatArray(0)
    private var pendingStart = 0L
    var closed = false
        private set

    override fun accept(samples: FloatArray): List<Phrase> {
        pending += samples
        return buildList {
            while (pending.size >= phraseSamples) {
                add(Phrase(pendingStart, pending.copyOf(phraseSamples)))
                pending = pending.copyOfRange(phraseSamples, pending.size)
                pendingStart += phraseSamples
            }
        }
    }

    override fun flush(): List<Phrase> {
        if (pending.isEmpty()) return emptyList()
        val last = Phrase(pendingStart, pending)
        pendingStart += pending.size
        pending = FloatArray(0)
        return listOf(last)
    }

    override fun close() {
        closed = true
    }
}

/**
 * Returns [texts] in order, one per phrase (then empty strings). Throws for the phrase numbers
 * (0-based) in [failOn]. Transcribers that share a [counter] continue each other's numbering.
 */
class FakeTranscriber(
    private val texts: List<String>,
    private val failOn: Set<Int> = emptySet(),
    private val counter: Counter = Counter(),
) : Transcriber {
    var closed = false
        private set

    override fun transcribe(samples: FloatArray): String {
        val phrase = counter.next++
        if (phrase in failOn) throw IllegalStateException("Model failed on phrase $phrase")
        return texts.getOrElse(phrase) { "" }
    }

    override fun close() {
        closed = true
    }

    class Counter {
        var next = 0
    }
}
