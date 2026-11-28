package com.tttt.app.data.model

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/** Knows whether the speech recognition model is on the phone and downloads it. */
interface ModelManager {
    val state: Flow<ModelState>

    /** Starts the download in the background. Does nothing if one is already running. */
    fun startDownload()
}

/** Downloads the model with WorkManager, so it survives the app closing and network loss. */
class WorkManagerModelManager(
    context: Context,
    private val spec: ModelSpec,
    private val model: InstalledModel,
) : ModelManager {
    private val workManager = WorkManager.getInstance(context)

    override val state: Flow<ModelState> = workManager
        .getWorkInfosForUniqueWorkFlow(ModelDownloadWorker.WORK_NAME)
        .map { infos ->
            modelState(
                installed = model.isInstalled(),
                work = infos.lastOrNull()?.toDownloadWork(),
                bytesOnDisk = model.archiveFile.length(),
                totalBytes = spec.archiveBytes,
            )
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    override fun startDownload() {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(ModelDownloadWorker.WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    private fun WorkInfo.toDownloadWork() = DownloadWork(
        state = state,
        downloadedBytes = progress.getLong(ModelDownloadWorker.KEY_DOWNLOADED_BYTES, -1).takeIf { it >= 0 },
        failure = outputData.getString(ModelDownloadWorker.KEY_FAILURE)
            ?.let { name -> ModelFailure.entries.find { it.name == name } },
    )

    private companion object {
        const val BACKOFF_SECONDS = 30L
    }
}

/** The parts of the download worker's status that matter for [ModelState]. */
internal data class DownloadWork(
    val state: WorkInfo.State,
    val downloadedBytes: Long?,
    val failure: ModelFailure?,
)

/**
 * Combines what's on disk with the download worker's status.
 *
 * @param bytesOnDisk size of the partial archive, shown while the download waits for the network.
 */
internal fun modelState(
    installed: Boolean,
    work: DownloadWork?,
    bytesOnDisk: Long,
    totalBytes: Long,
): ModelState {
    if (installed) return ModelState.Ready
    return when (work?.state) {
        null, WorkInfo.State.CANCELLED, WorkInfo.State.SUCCEEDED -> ModelState.Missing
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED, WorkInfo.State.RUNNING ->
            ModelState.Downloading(downloadedBytes = work.downloadedBytes ?: bytesOnDisk, totalBytes = totalBytes)
        WorkInfo.State.FAILED -> ModelState.Failed(work.failure ?: ModelFailure.DOWNLOAD_FAILED)
    }
}
