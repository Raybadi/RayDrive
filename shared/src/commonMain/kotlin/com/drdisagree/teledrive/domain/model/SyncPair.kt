package com.drdisagree.teledrive.domain.model


data class SyncPair(
    val id: String,
    val folderId: String,
    val folderName: String,
    val localPath: String,
    val enabled: Boolean,
    val lastRunAt: Long?,
    val problem: SyncProblem?,
    /** Files that are gone on the drive and wait for a yes before they leave this computer. */
    val heldLocal: Int,
    /** Files that are gone on this computer and wait for a yes before they go to the trash. */
    val heldDrive: Int
) {
    val needsAnswer: Boolean get() = heldLocal + heldDrive > 0
}

enum class SyncProblem {
    /** The disk is not connected or the folder was moved. */
    LOCAL_FOLDER_GONE,
    DRIVE_FOLDER_GONE,
    READ_ONLY,
    /** Some files did not make it; the next run tries again. */
    SOME_FAILED
}
