package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/** An earlier copy of a file, still stored as its own message in the channel. */
@Entity(
    tableName = "file_versions",
    primaryKeys = ["chatId", "messageId"],
    indices = [Index("fileId")]
)
data class FileVersionEntity(
    val chatId: Long,
    val messageId: Long,
    val fileId: String,
    val remoteFileId: String,
    val remoteUniqueId: String?,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentHash: String?,
    val isEncrypted: Boolean,
    val modifiedAt: Long,
    val savedAt: Long,
    /** The message still carries the file's own caption, so the marker is owed to Telegram. */
    val captionPending: Boolean
)
