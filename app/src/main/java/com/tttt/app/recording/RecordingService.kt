package com.tttt.app.recording

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.tttt.app.TtttApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Keeps the app alive while it records (screen off, another app open) and while the queued
 * phrases are transcribed after stop. The recording itself is done by [Recorder]; this
 * service only shows the ongoing notification and stops when the recorder has no more work.
 *
 * It is a microphone foreground service, which Android only allows to start while the app is
 * visible: [Recorder.start] starts it, and recording is only started from the app's screen.
 */
class RecordingService : Service() {
    private val scope = MainScope()
    private var watching: Job? = null

    /** The latest start; stopping with it doesn't stop a start that came in after it. */
    private var lastStartId = 0
    private val recorder get() = (application as TtttApplication).container.recorder

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == ACTION_STOP) {
            recorder.stop()
            if (watching == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        val notification = RecordingNotification(this)
        if (!enterForeground(notification.recording(startedAt = null))) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (watching == null) watching = scope.launch { showProgress(notification) }
        return START_NOT_STICKY
    }

    private suspend fun showProgress(notification: RecordingNotification) {
        combine(recorder.state, recorder.isWorking) { state, working ->
            when {
                !working -> null
                state is RecorderState.Starting -> Content.Recording(startedAt = null)
                state is RecorderState.Recording -> Content.Recording(state.startedAt)
                else -> Content.Transcribing
            }
        }
            .distinctUntilChanged()
            .collect { content ->
                when (content) {
                    null -> {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf(lastStartId)
                    }
                    is Content.Recording -> enterForeground(notification.recording(content.startedAt))
                    Content.Transcribing -> enterForeground(notification.transcribing())
                }
            }
    }

    private fun enterForeground(notification: Notification): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, RecordingNotification.NOTIFICATION_ID, notification, type)
        true
    } catch (e: RuntimeException) {
        // E.g. the app went to the background before the service started. The recording goes on
        // while the app is visible, just without the protection of a foreground service.
        Log.w(TAG, "Can't run in the foreground", e)
        false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** What the notification shows; one value per notification change. */
    private sealed interface Content {
        data class Recording(val startedAt: Instant?) : Content

        data object Transcribing : Content
    }

    companion object {
        private const val TAG = "RecordingService"
        private const val ACTION_STOP = "com.tttt.app.recording.STOP"

        /** Starts the service in the foreground. Only call it while the app is visible. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, RecordingService::class.java))
            } catch (e: IllegalStateException) {
                // Not allowed from the background; the recording still runs while the app is visible.
                Log.w(TAG, "Can't start the recording service", e)
            }
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, RecordingService::class.java).setAction(ACTION_STOP)
    }
}
