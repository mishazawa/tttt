package com.tttt.app.transcription

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * Pauses transcription while the phone is overheating (thermal status severe or worse, on
 * Android 10+) or the system says memory is low. The model is the heavy part of recording, so
 * stopping it is what helps; the audio keeps being recorded.
 */
class DevicePressureGate(context: Context) : TranscriptionGate {
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private val activityManager = context.getSystemService(ActivityManager::class.java)

    override fun shouldPause(): Boolean = isOverheating() || isMemoryLow()

    private fun isOverheating(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE

    private fun isMemoryLow(): Boolean {
        val memory = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memory)
        return memory.lowMemory
    }
}
