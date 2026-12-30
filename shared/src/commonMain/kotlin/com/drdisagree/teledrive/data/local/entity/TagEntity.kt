package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The color lives here; which files carry a tag lives on the files, so it syncs with them. */
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val name: String,
    val color: Int,
    val createdAt: Long
)
