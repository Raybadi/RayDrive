package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** [items] is the visible conversation as JSON; it only goes into the backup of the app data. */
@Entity(tableName = "assistant_chats")
data class AssistantChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    val pinned: Boolean,
    val updatedAt: Long,
    val items: String
)
