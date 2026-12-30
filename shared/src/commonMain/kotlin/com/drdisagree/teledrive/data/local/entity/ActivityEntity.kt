package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.drdisagree.teledrive.domain.model.ActivityKind

/** One thing the user did to their files, kept so it can be looked up and taken back. */
@Entity(tableName = "activities", indices = [Index("chatId", "createdAt")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chatId: Long?,
    val kind: ActivityKind,
    /** The file or folder, or the first of [count]. */
    val title: String,
    /** Where it went or what it was called, depending on [kind]. */
    val detail: String?,
    val count: Int,
    /** What is needed to take it back, or null when that is impossible. */
    val undo: String?,
    val undoneAt: Long? = null,
    val createdAt: Long
)
