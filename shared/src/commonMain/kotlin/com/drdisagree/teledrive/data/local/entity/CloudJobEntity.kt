package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.drdisagree.teledrive.domain.model.CloudJobKind
import com.drdisagree.teledrive.domain.model.CloudProvider

/**
 * [remoteId] is the file to fetch, or for an upload the folder to put it in. [localPath] is only set
 * for uploads, and
 * [targetProvider] only for transfers, where [targetFolderId] is a folder on that drive.
 */
@Entity(tableName = "cloud_jobs", indices = [Index("failed")])
data class CloudJobEntity(
    @PrimaryKey val id: String,
    val kind: CloudJobKind,
    val provider: CloudProvider,
    val remoteId: String,
    val name: String,
    val mimeType: String,
    val exportMimeType: String?,
    val sizeBytes: Long,
    val relativeFolder: String,
    val targetFolderId: String?,
    val targetProvider: CloudProvider?,
    val localPath: String?,
    val failed: Boolean,
    val error: String?,
    val createdAt: Long
)
