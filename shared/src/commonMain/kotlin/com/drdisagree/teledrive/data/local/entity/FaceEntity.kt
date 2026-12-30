package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One face in a photo. The box is in parts of the picture; [print] is what makes it comparable. */
@Entity(tableName = "faces", indices = [Index("fileId"), Index("personId")])
class FaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileId: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val print: ByteArray,
    val personId: Long?
)
