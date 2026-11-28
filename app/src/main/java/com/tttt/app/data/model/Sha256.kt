package com.tttt.app.data.model

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/** Lowercase hex SHA-256 of everything [input] still has to read. */
fun sha256Of(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
    }
    return digest.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it) }
}

fun sha256Of(file: File): String = file.inputStream().use(::sha256Of)
