package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A folder that only opens with the PIN, on this device. */
@Entity(tableName = "locked_folders")
data class LockedFolderEntity(
    @PrimaryKey val folderId: String,
    val lockedAt: Long
)
