package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Words read from a photo or document, so search can find the file by what it says. */
@Entity(tableName = "file_texts")
data class FileTextEntity(
    @PrimaryKey val fileId: String,
    val text: String,
    val readAt: Long
)
