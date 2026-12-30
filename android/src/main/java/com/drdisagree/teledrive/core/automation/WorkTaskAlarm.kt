package com.drdisagree.teledrive.core.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.drdisagree.teledrive.core.ai.TaskAlarm
import java.util.concurrent.TimeUnit

class WorkTaskAlarm(private val context: Context) : TaskAlarm {

    override fun setFor(millis: Long?) {
        val workManager = WorkManager.getInstance(context)
        if (millis == null) {
            workManager.cancelUniqueWork(TaskWorker.UNIQUE_NAME)
            return
        }
        workManager.enqueueUniqueWork(
            TaskWorker.UNIQUE_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TaskWorker>()
                .setInitialDelay((millis - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        )
    }
}
