package com.drdisagree.teledrive.domain.model


/** What was added to the drive in one month; [month] looks like 2026-12. */
data class MonthReport(
    val month: String,
    val files: Int,
    val bytes: Long,
    val byCategory: Map<FileCategory, Int> = emptyMap()
)
