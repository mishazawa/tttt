package com.tttt.app.data.model

import kotlin.math.roundToInt

/** Whether the speech recognition model is on the phone. */
sealed interface ModelState {
    /** Not downloaded and not downloading. Recording works, transcription doesn't. */
    data object Missing : ModelState

    /** Downloading, or waiting for the network to continue. */
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : ModelState

    /** Downloaded, verified and extracted. */
    data object Ready : ModelState

    data class Failed(val reason: ModelFailure) : ModelState
}

enum class ModelFailure {
    /** Not enough free space to download and extract the model. */
    NO_SPACE,

    /** The download or the extraction failed, including the one automatic retry. */
    DOWNLOAD_FAILED,
}

/** Bytes as whole megabytes (MiB), the way the UI shows sizes: 102 261 698 bytes is 98. */
fun megabytes(bytes: Long): Int = (bytes / BYTES_PER_MEGABYTE).roundToInt()

private const val BYTES_PER_MEGABYTE = 1024.0 * 1024.0
