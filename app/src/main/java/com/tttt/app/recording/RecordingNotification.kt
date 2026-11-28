package com.tttt.app.recording

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tttt.app.MainActivity
import com.tttt.app.R
import java.time.Instant

/** The ongoing notification of [RecordingService]. */
internal class RecordingNotification(private val context: Context) {

    /** "Recording" with a running timer since [startedAt] (once known), and a Stop button. */
    fun recording(startedAt: Instant?): Notification = builder()
        .setContentTitle(context.getString(R.string.recording_notification_title))
        .apply {
            if (startedAt != null) {
                setWhen(startedAt.toEpochMilli())
                setShowWhen(true)
                setUsesChronometer(true)
            }
        }
        .addAction(0, context.getString(R.string.recording_stop), stopIntent())
        .build()

    /** After stop, while the queued phrases are being transcribed. */
    fun transcribing(): Notification = builder()
        .setContentTitle(context.getString(R.string.recording_notification_transcribing))
        .build()

    private fun builder(): NotificationCompat.Builder {
        createChannel()
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
    }

    /** Brings the app's task to the front, like the launcher icon; it shows the recording. */
    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        context,
        0,
        RecordingService.stopIntent(context),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createChannel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.recording_notification_channel))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    companion object {
        const val NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "recording"
    }
}
