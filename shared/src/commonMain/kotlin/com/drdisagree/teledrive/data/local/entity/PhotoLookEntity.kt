package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A fingerprint of how a photo looks; [sharpness] is null when it cannot be told. */
@Entity(tableName = "photo_looks")
data class PhotoLookEntity(
    @PrimaryKey val fileId: String,
    val hash: Long,
    val sharpness: Double?,
    val readAt: Long
)
