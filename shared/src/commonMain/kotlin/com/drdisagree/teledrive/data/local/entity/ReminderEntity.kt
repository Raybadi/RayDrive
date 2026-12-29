package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.drdisagree.teledrive.domain.model.ReminderRepeat

@Entity(tableName = "reminders", indices = [Index("fileId")])
data class ReminderEntity(
    @PrimaryKey val id: String,
    val fileId: String,
    val note: String,
    /** Start of the day in the time zone it was set in. */
    val dueAt: Long,
    val daysBefore: Int,
    val repeats: ReminderRepeat,
    /** The due date the last notification was about, so each one is sent once. */
    val notifiedFor: Long?,
    val createdAt: Long
)
