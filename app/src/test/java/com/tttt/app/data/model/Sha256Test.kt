package com.tttt.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class Sha256Test {
    @Test
    fun matchesKnownDigest() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Of("abc".byteInputStream()),
        )
    }
}
