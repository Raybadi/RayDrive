package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.drdisagree.teledrive.domain.model.FileCategory

@Entity(tableName = "smart_folders")
data class SmartFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val query: String,
    val category: FileCategory?,
    val tag: String?,
    val createdAt: Long
)
