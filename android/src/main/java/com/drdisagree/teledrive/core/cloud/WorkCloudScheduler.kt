package com.drdisagree.teledrive.core.cloud

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class WorkCloudScheduler(private val context: Context) : CloudWorkScheduler {

    /** Work added to a running pass is picked up by the one queued behind it. */
    override fun kick() {
        val workManager = WorkManager.getInstance(context)
        val pending = workManager.getWorkInfosForUniqueWork(CloudSyncWorker.UNIQUE_NAME)
        pending.addListener(
            {
                val states = runCatching { pending.get() }.getOrNull().orEmpty().map { it.state }
                enqueue(
                    CloudSyncWorker.UNIQUE_NAME,
                    when {
                        WorkInfo.State.BLOCKED in states -> ExistingWorkPolicy.KEEP
                        WorkInfo.State.RUNNING in states -> ExistingWorkPolicy.APPEND_OR_REPLACE
                        else -> ExistingWorkPolicy.REPLACE
                    },
                    wifiOnly = false,
                    chargingOnly = false
                )
            },
            Runnable::run
        )
    }

    fun resumeWhen(wifiOnly: Boolean, chargingOnly: Boolean) =
        enqueue(CloudSyncWorker.HELD_NAME, ExistingWorkPolicy.REPLACE, wifiOnly, chargingOnly)

    private fun enqueue(
        name: String,
        policy: ExistingWorkPolicy,
        wifiOnly: Boolean,
        chargingOnly: Boolean
    ) {
        val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(
                        if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                    )
                    .setRequiresCharging(chargingOnly)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, policy, request)
    }

    private companion object {
        const val BACKOFF_SECONDS = 30L
    }
}
