package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Folder ids belong to one drive, so a rule does too. */
@Entity(tableName = "file_rules")
data class FileRuleEntity(
    @PrimaryKey val id: String,
    val chatId: Long?,
    val condition: String,
    val targetFolderId: String?,
    val tags: String,
    val favorite: Boolean,
    val enabled: Boolean,
    /** Files added up to this moment were already looked at. */
    val handledThrough: Long,
    val createdAt: Long
)
