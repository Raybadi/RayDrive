package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import com.drdisagree.teledrive.domain.model.CloudProvider

/** A public link the user made, kept so it can be copied again or taken back. */
@Entity(tableName = "share_links", primaryKeys = ["fileId", "provider"])
data class ShareLinkEntity(
    val fileId: String,
    val provider: CloudProvider,
    val remoteId: String,
    val permissionId: String,
    val url: String,
    val createdAt: Long
)
