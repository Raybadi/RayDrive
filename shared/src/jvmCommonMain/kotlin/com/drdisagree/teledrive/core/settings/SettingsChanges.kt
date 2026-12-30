package com.drdisagree.teledrive.core.settings

import com.drdisagree.teledrive.core.network.NetworkMonitor
import com.drdisagree.teledrive.core.power.PowerMonitor
import com.drdisagree.teledrive.core.transfer.BackupGate
import com.drdisagree.teledrive.core.transfer.MaintenanceScheduler
import com.drdisagree.teledrive.core.transfer.TransferScheduler
import com.drdisagree.teledrive.core.transfer.minuteOfDay
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.CacheRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import kotlinx.coroutines.flow.first

/** Changes a setting and everything that hangs on it, such as the backup schedule. */
class SettingsChanges(
    private val settingsRepository: SettingsRepository,
    private val cacheRepository: CacheRepository,
    private val transferRepository: TransferRepository,
    private val backupRepository: BackupRepository,
    private val transferScheduler: TransferScheduler,
    private val maintenanceScheduler: MaintenanceScheduler,
    private val networkMonitor: NetworkMonitor,
    private val powerMonitor: PowerMonitor
) {

    suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        val previous = settingsRepository.preferences.first()
        settingsRepository.update(transform)
        val current = settingsRepository.preferences.first()
        if (current.linkPreviews != previous.linkPreviews) {
            cacheRepository.clearLinkThumbnails()
        }
        if (current.allowMeteredTransfers != previous.allowMeteredTransfers) {
            transferScheduler.rekick(current.allowMeteredTransfers)
        } else if (current.backupChargingOnly != previous.backupChargingOnly ||
            current.backupWifiOnly != previous.backupWifiOnly || current.hoursKey() != previous.hoursKey()
        ) {
            val hold = BackupGate.hold(
                current,
                networkMonitor.currentStatus(),
                powerMonitor.isCharging(),
                minuteOfDay()
            )
            if (hold != null) transferRepository.requeueRunningBackups()
            transferScheduler.kick(current.allowMeteredTransfers)
        }
        if (current.updateCheckEnabled != previous.updateCheckEnabled) {
            maintenanceScheduler.scheduleUpdateCheck(current.updateCheckEnabled)
        }
        if (current.readPhotoText != previous.readPhotoText) {
            maintenanceScheduler.schedulePhotoText(current.readPhotoText)
        }
        if (current.recognizePhotos != previous.recognizePhotos) {
            maintenanceScheduler.schedulePhotoLabels(current.recognizePhotos)
        }
        if (current.groupFaces != previous.groupFaces) {
            maintenanceScheduler.schedulePeople(current.groupFaces)
        }
        backupRepository.syncActiveSessionWithSelection()
        if (current.scheduleKey() != previous.scheduleKey()) reschedule()
    }

    private fun UserPreferences.hoursKey() =
        if (freeHoursEnabled && backupInFreeHours) freeHoursStart to freeHoursEnd else null

    private fun UserPreferences.scheduleKey() = listOf(
        autoBackupEnabled,
        backupIntervalHours,
        backupWifiOnly,
        backupChargingOnly,
        instantBackupEnabled
    )

    suspend fun reschedule() {
        val prefs = settingsRepository.preferences.first()
        maintenanceScheduler.scheduleAll(
            backupEnabled = prefs.autoBackupEnabled && prefs.backupIntervalHours > 0,
            backupIntervalHours = prefs.backupIntervalHours,
            wifiOnly = prefs.backupWifiOnly,
            chargingOnly = prefs.backupChargingOnly,
            instantBackup = prefs.instantBackupEnabled,
            updateChecks = prefs.updateCheckEnabled
        )
    }
}
