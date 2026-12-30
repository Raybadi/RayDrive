package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A fact the user wants the assistant to know in every chat. */
@Entity(tableName = "assistant_memories")
data class AssistantMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Long
)
