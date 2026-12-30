package com.drdisagree.teledrive.core.transfer

interface MaintenanceScheduler {

    fun scheduleUpdateCheck(enabled: Boolean)

    /** Reading words in photos; only Android can. */
    fun schedulePhotoText(enabled: Boolean) = Unit

    /** Naming what photos show; only Android can. */
    fun schedulePhotoLabels(enabled: Boolean) = Unit

    /** Looking for faces in photos. */
    fun schedulePeople(enabled: Boolean) = Unit

    fun scheduleAll(
        backupEnabled: Boolean,
        backupIntervalHours: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        instantBackup: Boolean = false,
        updateChecks: Boolean = true
    )
}
