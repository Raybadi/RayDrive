package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Something the assistant does by itself at set times. */
@Entity(tableName = "assistant_tasks")
data class AssistantTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val prompt: String,
    val minuteOfDay: Int,
    /** ISO days of the week, such as "1,5"; empty for every day. */
    val days: String,
    val enabled: Boolean,
    val nextRunAt: Long,
    val lastRunAt: Long? = null,
    val chatId: String? = null,
    val createdAt: Long
)
