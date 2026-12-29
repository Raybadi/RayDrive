package com.drdisagree.teledrive.data.local.dao

import androidx.room.Embedded
import com.drdisagree.teledrive.data.local.entity.ReminderEntity

data class ReminderRow(@Embedded val reminder: ReminderEntity, val fileName: String)
