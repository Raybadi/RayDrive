package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** What is seen in a photo, packed between bars with every language's word; empty when nothing was sure. */
@Entity(tableName = "photo_labels")
data class PhotoLabelEntity(
    @PrimaryKey val fileId: String,
    val labels: String,
    val readAt: Long
)
