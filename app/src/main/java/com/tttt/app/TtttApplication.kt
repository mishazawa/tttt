package com.tttt.app

import android.app.Application

class TtttApplication : Application() {
    /** App-wide objects, created on first use. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // A recording cut off by the app being killed becomes a note now.
        container.recorder.recoverInterruptedRecordings()
    }
}
