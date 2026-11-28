package com.tttt.app.data.model

import android.content.Context
import android.os.storage.StorageManager
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.tttt.app.TtttApplication
import java.io.IOException

/**
 * Downloads, verifies and extracts the model, showing progress in a notification.
 *
 * A network failure makes WorkManager run the worker again once the network is back, and the
 * download continues where it stopped. A bad archive (wrong checksum, broken extraction) is
 * deleted and downloaded once more; if that fails too, the work fails with [ModelFailure].
 */
class ModelDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val spec = AsrModel.spec
    private val model = (context.applicationContext as TtttApplication).container.installedModel
    private val downloader = ModelDownloader(spec, model)
    private val installer = ModelInstaller(spec, model)
    private val notification = ModelDownloadNotification(context)
    private var shownMegabytes = -1

    override suspend fun getForegroundInfo(): ForegroundInfo =
        notification.foregroundInfo(downloader.downloadedBytes(), spec.archiveBytes)

    override suspend fun doWork(): Result {
        if (model.isInstalled()) return Result.success()

        if (!downloader.hasEnoughSpace(freeBytes())) {
            return failure(ModelFailure.NO_SPACE)
        }

        repeat(INSTALL_ATTEMPTS) {
            try {
                downloader.download(::reportProgress)
            } catch (e: DownloadRejectedException) {
                model.archiveFile.delete()
                return failure(ModelFailure.DOWNLOAD_FAILED)
            } catch (e: IOException) {
                return if (runAttemptCount < MAX_RETRIES) Result.retry() else failure(ModelFailure.DOWNLOAD_FAILED)
            }
            if (installer.install() == ModelInstaller.Result.INSTALLED) return Result.success()
        }
        return failure(ModelFailure.DOWNLOAD_FAILED)
    }

    /** Updates the app (via WorkManager progress) and the notification, once per megabyte. */
    private suspend fun reportProgress(downloadedBytes: Long) {
        val downloadedMegabytes = megabytes(downloadedBytes)
        if (downloadedMegabytes == shownMegabytes) return
        shownMegabytes = downloadedMegabytes

        setProgress(workDataOf(KEY_DOWNLOADED_BYTES to downloadedBytes))
        try {
            setForeground(notification.foregroundInfo(downloadedBytes, spec.archiveBytes))
        } catch (e: IllegalStateException) {
            // Android doesn't let a foreground service start while the app is in the background
            // (e.g. when the worker resumes after the network comes back). The download goes on
            // without the notification.
        }
    }

    /** Free space for the model, counting cached files that Android would clear for us. */
    private fun freeBytes(): Long {
        val directory = model.rootDirectory.apply { mkdirs() }
        val storage = applicationContext.getSystemService(StorageManager::class.java)
        return try {
            storage.getAllocatableBytes(storage.getUuidForPath(directory))
        } catch (e: IOException) {
            directory.usableSpace
        }
    }

    private fun failure(reason: ModelFailure) = Result.failure(workDataOf(KEY_FAILURE to reason.name))

    companion object {
        const val WORK_NAME = "model-download"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_FAILURE = "failure"

        /** The first download plus one automatic retry after a bad archive. */
        private const val INSTALL_ATTEMPTS = 2

        /** Network retries before giving up; each waits for the network and backs off. */
        private const val MAX_RETRIES = 10
    }
}
