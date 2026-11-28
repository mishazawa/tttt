package com.tttt.app.data.model

import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelStateTest {
    private val total = 1_000L

    private fun stateOf(work: DownloadWork?, installed: Boolean = false, bytesOnDisk: Long = 0) =
        modelState(installed = installed, work = work, bytesOnDisk = bytesOnDisk, totalBytes = total)

    @Test
    fun installedModelIsReadyWhateverTheWorkSays() {
        val failed = DownloadWork(WorkInfo.State.FAILED, downloadedBytes = null, failure = ModelFailure.NO_SPACE)
        assertEquals(ModelState.Ready, stateOf(failed, installed = true))
    }

    @Test
    fun noWorkMeansMissing() {
        assertEquals(ModelState.Missing, stateOf(work = null))
    }

    @Test
    fun cancelledWorkMeansMissing() {
        assertEquals(ModelState.Missing, stateOf(DownloadWork(WorkInfo.State.CANCELLED, null, null)))
    }

    @Test
    fun runningWorkReportsItsProgress() {
        val running = DownloadWork(WorkInfo.State.RUNNING, downloadedBytes = 300, failure = null)
        assertEquals(ModelState.Downloading(300, total), stateOf(running, bytesOnDisk = 200))
    }

    @Test
    fun workWaitingForNetworkShowsWhatIsAlreadyOnDisk() {
        val waiting = DownloadWork(WorkInfo.State.ENQUEUED, downloadedBytes = null, failure = null)
        assertEquals(ModelState.Downloading(200, total), stateOf(waiting, bytesOnDisk = 200))
    }

    @Test
    fun failedWorkKeepsItsReason() {
        val failed = DownloadWork(WorkInfo.State.FAILED, downloadedBytes = null, failure = ModelFailure.NO_SPACE)
        assertEquals(ModelState.Failed(ModelFailure.NO_SPACE), stateOf(failed))
    }

    @Test
    fun failedWorkWithoutReasonIsADownloadFailure() {
        val failed = DownloadWork(WorkInfo.State.FAILED, downloadedBytes = null, failure = null)
        assertEquals(ModelState.Failed(ModelFailure.DOWNLOAD_FAILED), stateOf(failed))
    }

    @Test
    fun megabytesRoundLikeTheUi() {
        assertEquals(98, megabytes(102_261_698))
        assertEquals(0, megabytes(0))
        assertEquals(250, megabytes(250L * 1024 * 1024))
    }
}
