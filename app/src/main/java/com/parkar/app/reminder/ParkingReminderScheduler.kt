package com.parkar.app.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Schedules the "paid parking ends soon" notification with WorkManager (survives app close and reboot). */
@Singleton
class ParkingReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun schedule(paidUntil: Long) {
        val fireAt = paidUntil - REMIND_BEFORE_MS
        val delay = (fireAt - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ParkingReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ParkingReminderWorker.KEY_PAID_UNTIL to paidUntil))
            .build()
        // REPLACE: there is only ever one active spot, so only one reminder.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    companion object {
        const val REMIND_BEFORE_MS = 10 * 60 * 1000L // 10 minutes before the end
        private const val WORK_NAME = "paid_parking_reminder"
    }
}
