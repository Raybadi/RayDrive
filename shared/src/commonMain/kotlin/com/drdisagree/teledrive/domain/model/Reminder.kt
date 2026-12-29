package com.drdisagree.teledrive.domain.model


data class Reminder(
    val id: String,
    val fileId: String,
    val fileName: String,
    val note: String,
    val dueAt: Long,
    val daysBefore: Int,
    val repeats: ReminderRepeat
)
