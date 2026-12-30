package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A folder on this computer and a folder of the drive that are kept the same. */
@Entity(tableName = "sync_pairs")
data class SyncPairEntity(
    @PrimaryKey val id: String,
    val chatId: Long?,
    val folderId: String,
    val localPath: String,
    val enabled: Boolean = true,
    val createdAt: Long,
    val lastRunAt: Long? = null,
    /** Name of a [com.drdisagree.teledrive.domain.model.SyncProblem]; null while all is well. */
    val problem: String? = null,
    /** Files that wait for the user's yes before they are removed. */
    val heldLocal: Int = 0,
    val heldDrive: Int = 0
)
