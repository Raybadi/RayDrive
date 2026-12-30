package com.drdisagree.teledrive.domain.model

data class DriveChannel(
    val chatId: Long,
    val title: String,
    val fileCount: Int,
    val remoteFileCount: Int,
    val storedBytes: Long,
    val backupFolders: Set<String>,
    val pausedBackupFolders: Set<String> = emptySet(),
    val replacingBackupFolders: Set<String> = emptySet(),
    val backupPaused: Boolean = false,
    val ownKey: Boolean = false,
    val keyReady: Boolean = false,
    val encryptUploads: Boolean = false,
    val photoPath: String?,
    val isActive: Boolean,
    val isIndexed: Boolean,
    val lastOpenedAt: Long,
    val lockedFiles: Int = 0,
    val role: DriveRole = DriveRole.OWNER,
    /** Zero until Telegram was asked. */
    val memberCount: Int = 0,
    /** Encrypted with the key that also opens the account's other drives. */
    val usesAccountKey: Boolean = false
) {

    val isOwn: Boolean get() = role == DriveRole.OWNER

    val isShared: Boolean get() = !isOwn || memberCount > 1

    /** The part the user chose, empty for a drive that was never named. */
    val label: String
        get() = title.removePrefix(DRIVE_PREFIX).trim()

    val activeBackupFolders: Set<String>
        get() = backupFolders - pausedBackupFolders

    val backingUpFolders: Set<String>
        get() = if (backupPaused) emptySet() else activeBackupFolders

    val displayName: String
        get() = displayNameOf(title)

    companion object {
        /** Channels on Telegram already carry this title, and discovery looks for it. */
        const val DRIVE_PREFIX = "TeleDrive"
        private const val UNNAMED_DRIVE = "RayDrive"

        fun displayNameOf(title: String): String =
            title.removePrefix(DRIVE_PREFIX).trim().ifEmpty { UNNAMED_DRIVE }
    }
}
