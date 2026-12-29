package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import com.drdisagree.teledrive.domain.model.CloudProvider

/** What the second copy held when it was written, so a changed file is noticed and sent again. */
@Entity(tableName = "cloud_mirror", primaryKeys = ["fileId", "provider"])
data class CloudMirrorEntity(
    val fileId: String,
    val provider: CloudProvider,
    val remoteId: String,
    val contentHash: String?,
    val sizeBytes: Long,
    val mirroredAt: Long
)
