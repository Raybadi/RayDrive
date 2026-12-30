package com.drdisagree.teledrive.core.cloud

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.core.common.AppNotifications
import com.drdisagree.teledrive.domain.model.CloudProgress
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters,
    private val engine: CloudSyncEngine,
    private val scheduler: WorkCloudScheduler,
    private val settingsRepository: SettingsRepository,
    private val appNotifications: AppNotifications
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!engine.hasWork()) return Result.success()
        appNotifications.createChannels()
        runCatching { setForeground(getForegroundInfo()) }
        val result = coroutineScope {
            val shown = launch {
                engine.progress.filterNotNull().conflate().collect { progress ->
                    runCatching { setForeground(foregroundInfo(notification(progress))) }
                    delay(PROGRESS_INTERVAL_MS.milliseconds)
                }
            }
            engine.run().also { shown.cancel() }
        }
        return when (result) {
            CloudSyncResult.DONE -> Result.success()
            CloudSyncResult.RETRY -> Result.retry()
            CloudSyncResult.HELD -> {
                val prefs = settingsRepository.preferences.first()
                scheduler.resumeWhen(prefs.backupWifiOnly, prefs.backupChargingOnly)
                Result.success()
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(notification(null))

    private fun notification(progress: CloudProgress?): Notification {
        val title = when (progress?.provider) {
            CloudProvider.GOOGLE_DRIVE -> R.string.notification_cloud_google
            CloudProvider.ONEDRIVE -> R.string.notification_cloud_onedrive
            null -> R.string.notification_cloud_active
        }
        val percent = ((progress?.fraction ?: 0f) * 100).toInt()
        return NotificationCompat.Builder(applicationContext, AppNotifications.CHANNEL_TRANSFERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(applicationContext.getString(title))
            .setContentText(progress?.name)
            .setProgress(100, percent, progress == null || progress.totalBytes <= 0)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun foregroundInfo(notification: Notification): ForegroundInfo {
        val id = AppNotifications.NOTIFICATION_ID_CLOUD
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    companion object {
        const val UNIQUE_NAME = "cloud_sync"
        const val HELD_NAME = "cloud_sync_held"
        private const val PROGRESS_INTERVAL_MS = 1_000L
    }
}
