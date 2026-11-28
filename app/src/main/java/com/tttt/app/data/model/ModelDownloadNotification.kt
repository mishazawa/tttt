package com.tttt.app.data.model

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import com.tttt.app.MainActivity
import com.tttt.app.R

/** The "downloading the model" notification of [ModelDownloadWorker]. */
internal class ModelDownloadNotification(private val context: Context) {

    fun foregroundInfo(downloadedBytes: Long, totalBytes: Long): ForegroundInfo {
        createChannel()
        val percent = (downloadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.model_notification_title))
            .setContentText(
                context.getString(
                    R.string.model_download_progress,
                    megabytes(downloadedBytes),
                    megabytes(totalBytes),
                ),
            )
            .setProgress(100, percent, false)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.model_notification_channel))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "model_download"
        const val NOTIFICATION_ID = 1
    }
}
