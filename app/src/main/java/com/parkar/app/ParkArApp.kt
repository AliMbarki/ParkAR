package com.parkar.app

import android.app.Application
import com.parkar.app.reminder.NotificationHelper
import dagger.hilt.android.HiltAndroidApp

/** Application entry point. Hilt builds the dependency graph from here. */
@HiltAndroidApp
class ParkArApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // The notification channel must exist before the first reminder fires.
        NotificationHelper.createChannel(this)
    }
}
