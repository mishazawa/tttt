package com.tttt.app.data.model

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Thrown when the server answers with an error that a retry won't fix (e.g. 404). */
class DownloadRejectedException(statusCode: Int) : IOException("The server answered HTTP $statusCode")

/**
 * Downloads the model archive over HTTPS. A partial file left by an interrupted download is
 * continued with a `Range` request instead of starting over.
 */
class ModelDownloader(private val spec: ModelSpec, private val model: InstalledModel) {

    /** Bytes already on disk from an earlier, interrupted download. */
    fun downloadedBytes(): Long = model.archiveFile.length()

    /** True if the disk has room for the rest of the download plus the extracted model. */
    fun hasEnoughSpace(usableBytes: Long): Boolean =
        usableBytes + downloadedBytes() >= spec.requiredFreeBytes

    /**
     * Downloads the rest of the archive into [InstalledModel.archiveFile].
     *
     * @param onProgress called now and then with the bytes downloaded so far.
     * @throws DownloadRejectedException for HTTP errors that a retry won't fix.
     * @throws IOException when the network fails; calling again continues from where it stopped.
     */
    suspend fun download(onProgress: suspend (downloadedBytes: Long) -> Unit) {
        val archive = model.archiveFile
        archive.parentFile?.mkdirs()
        var alreadyDownloaded = archive.length()
        if (alreadyDownloaded >= spec.archiveBytes) return

        val connection = URL(spec.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            if (alreadyDownloaded > 0) {
                connection.setRequestProperty("Range", "bytes=$alreadyDownloaded-")
            }
            val append = when (val status = connection.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> true
                HttpURLConnection.HTTP_OK -> false
                in 500..599 -> throw IOException("The server answered HTTP $status")
                else -> throw DownloadRejectedException(status)
            }
            if (!append) alreadyDownloaded = 0

            connection.inputStream.use { input ->
                FileOutputStream(archive, append).use { output ->
                    copyWithProgress(input, output, alreadyDownloaded, onProgress)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun copyWithProgress(
        input: InputStream,
        output: FileOutputStream,
        startBytes: Long,
        onProgress: suspend (Long) -> Unit,
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        var total = startBytes
        var reported = startBytes
        onProgress(total)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            total += read
            if (total - reported >= PROGRESS_STEP_BYTES) {
                reported = total
                onProgress(total)
            }
        }
        onProgress(total)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000
        const val BUFFER_SIZE = 64 * 1024
        const val PROGRESS_STEP_BYTES = 512L * 1024
    }
}
