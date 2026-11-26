package com.parkar.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.parkar.app.R

object NotificationHelper {
    const val CHANNEL_ID = "parking_reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.notif_channel_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
}
