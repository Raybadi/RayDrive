package com.drdisagree.teledrive.core.automation

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.common.AppNotifications

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters,
    private val reminders: Reminders,
    private val notifications: AppNotifications
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        reminders.takeDue(System.currentTimeMillis()).forEach(notifications::notifyReminder)
        // Last, because the next alarm takes the place of this one.
        reminders.plan()
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "reminders"
    }
}
