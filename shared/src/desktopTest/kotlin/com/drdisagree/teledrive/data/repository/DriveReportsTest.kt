package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.AddedFile
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DriveReportsTest {

    private val zone = ZoneId.of("Asia/Jakarta")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `files count in the month they were added and empty months stay`() {
        val report = DriveReports.of(
            listOf(
                AddedFile(at("2026-12-01T00:10:00"), 100, FileCategory.IMAGE, BackupState.BACKED_UP),
                AddedFile(at("2026-11-30T23:50:00"), 50, FileCategory.IMAGE, BackupState.BACKED_UP),
                AddedFile(at("2026-11-02T10:00:00"), 25, FileCategory.VIDEO, BackupState.NONE),
                AddedFile(at("2024-01-01T10:00:00"), 9, FileCategory.VIDEO, BackupState.BACKED_UP)
            ),
            YearMonth.of(2026, 12), zone
        )
        assertEquals(12, report.months.size)
        assertEquals("2026-01", report.months.first().month)
        assertEquals(1 to 100L, report.months[11].let { it.files to it.bytes })
        assertEquals(2 to 75L, report.months[10].let { it.files to it.bytes })
        assertEquals(mapOf(FileCategory.IMAGE to 1, FileCategory.VIDEO to 1), report.months[10].byCategory)
        assertEquals(0, report.months[5].files)
        assertEquals(4, report.totalFiles)
        assertEquals(1, report.notBackedUp)
    }
}
