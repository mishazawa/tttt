package com.tttt.app.transcription

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.tttt.app.R
import com.tttt.app.TtttApplication

/**
 * Runs one [TranscriptionRequest] of [BackgroundTranscription]. All requests go into one
 * WorkManager queue, so notes are transcribed one after another, and the work survives the app
 * being closed (if the process dies, WorkManager starts the request again).
 *
 * WorkManager stops ordinary work after 10 minutes. When Android allows it (the app is
 * visible), the work runs as a foreground service with a notification instead, without that
 * limit, so long recordings can finish.
 */
class BackgroundTranscriptionWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val container = (context.applicationContext as TtttApplication).container

    override suspend fun doWork(): Result {
        // Recovery may still be finishing notes from a killed app; don't touch them meanwhile.
        container.recovery.join()
        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            // Not allowed while the app is in the background; the work runs without it.
        }
        container.backgroundTranscription.process(requestOf(inputData))
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(applicationContext.getString(R.string.transcription_notification_channel))
            .build()
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(applicationContext.getString(R.string.transcription_notification_title))
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val WORK_NAME = "background-transcription"
        private const val CHANNEL_ID = "transcription"
        private const val NOTIFICATION_ID = 3
        private const val KEY_NOTE_ID = "note_id"

        /** Adds [request] to the end of the queue. */
        fun enqueue(context: Context, request: TranscriptionRequest) {
            val work = OneTimeWorkRequestBuilder<BackgroundTranscriptionWorker>()
                .setInputData(dataOf(request))
                .build()
            // Append keeps the order; "or replace" starts a new queue if an earlier request failed.
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        }

        private fun dataOf(request: TranscriptionRequest): Data = when (request) {
            TranscriptionRequest.WaitingNotes -> Data.EMPTY
            is TranscriptionRequest.OneNote -> workDataOf(KEY_NOTE_ID to request.noteId)
        }

        private fun requestOf(data: Data): TranscriptionRequest =
            if (data.hasKeyWithValueOfType(KEY_NOTE_ID, Long::class.javaObjectType)) {
                TranscriptionRequest.OneNote(data.getLong(KEY_NOTE_ID, 0))
            } else {
                TranscriptionRequest.WaitingNotes
            }
    }
}
