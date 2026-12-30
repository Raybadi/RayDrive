package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A photo that was already looked at for faces, also when it has none. */
@Entity(tableName = "face_scans")
data class FaceScanEntity(@PrimaryKey val fileId: String, val scannedAt: Long)
