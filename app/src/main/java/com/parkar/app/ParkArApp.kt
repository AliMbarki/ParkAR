package com.parkar.app

import android.app.Application
import com.parkar.app.indoor.MarkerRepository
import com.parkar.app.reminder.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** Application entry point. Hilt builds the dependency graph from here. */
@HiltAndroidApp
class ParkArApp : Application() {

    @Inject lateinit var markerRepository: MarkerRepository

    override fun onCreate() {
        super.onCreate()
        // The notification channel must exist before the first reminder fires.
        NotificationHelper.createChannel(this)
        // Decode the pillar markers + parking layout in the background, ready for the AR session.
        markerRepository.preload()
    }
}
