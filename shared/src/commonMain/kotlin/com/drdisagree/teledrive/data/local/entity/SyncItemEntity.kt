package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/** What both sides looked like when they last agreed about [path]. */
@Entity(tableName = "sync_items", primaryKeys = ["pairId", "path"], indices = [Index("fileId")])
data class SyncItemEntity(
    val pairId: String,
    /** Relative to the folder, with forward slashes. */
    val path: String,
    val fileId: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val contentHash: String
)
