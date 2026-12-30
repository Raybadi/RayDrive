package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A file that goes to the trash by itself at [expiresAt]. */
@Entity(tableName = "file_expiries")
data class FileExpiryEntity(
    @PrimaryKey val fileId: String,
    val expiresAt: Long,
    val createdAt: Long
)
