package com.drdisagree.teledrive.domain.model


/** [months] runs from the oldest to the current one without gaps. */
data class DriveReport(
    val months: List<MonthReport>,
    val totalFiles: Int,
    val totalBytes: Long,
    val notBackedUp: Int
)
