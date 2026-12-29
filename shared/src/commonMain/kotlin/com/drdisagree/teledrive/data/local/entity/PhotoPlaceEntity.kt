package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Null coordinates mean the photo was read and holds none. */
@Entity(tableName = "photo_places")
data class PhotoPlaceEntity(
    @PrimaryKey val fileId: String,
    val latitude: Double?,
    val longitude: Double?,
    val readAt: Long
)
