package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.drdisagree.teledrive.domain.model.FileCheckResult

@Entity(tableName = "file_checks")
data class FileCheckEntity(
    @PrimaryKey val fileId: String,
    val result: FileCheckResult,
    val checkedAt: Long
)
