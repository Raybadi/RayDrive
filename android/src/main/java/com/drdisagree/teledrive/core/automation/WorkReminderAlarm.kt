package com.drdisagree.teledrive.core.automation

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class WorkReminderAlarm(private val context: Context) : ReminderAlarm {

    override fun setFor(millis: Long?) {
        val workManager = WorkManager.getInstance(context)
        if (millis == null) {
            workManager.cancelUniqueWork(ReminderWorker.UNIQUE_NAME)
            return
        }
        val delay = (millis - System.currentTimeMillis()).coerceAtLeast(0)
        workManager.enqueueUniqueWork(
            ReminderWorker.UNIQUE_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
        )
    }
}
