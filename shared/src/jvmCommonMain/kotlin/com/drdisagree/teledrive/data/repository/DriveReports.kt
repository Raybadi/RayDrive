package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.AddedFile
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveReport
import com.drdisagree.teledrive.domain.model.MonthReport
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
class DriveReports(
    private val fileDao: FileDao,
    private val activeChannel: ActiveChannel,
    private val zone: () -> ZoneId = ZoneId::systemDefault
) {

    fun observe(): Flow<DriveReport> = activeChannel.observe()
        .flatMapLatest(fileDao::observeAdded)
        .map { of(it, YearMonth.now(zone()), zone()) }
        .flowOn(Dispatchers.Default)

    companion object {
        const val MONTHS = 12

        internal fun of(files: List<AddedFile>, current: YearMonth, zone: ZoneId): DriveReport {
            val first = current.minusMonths(MONTHS - 1L)
            val from = first.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val grouped = files.filter { it.addedAt >= from }
                .groupBy { YearMonth.from(Instant.ofEpochMilli(it.addedAt).atZone(zone)) }
            return DriveReport(
                months = List(MONTHS) { index ->
                    val month = first.plusMonths(index.toLong())
                    val added = grouped[month].orEmpty()
                    MonthReport(
                        month = month.toString(),
                        files = added.size,
                        bytes = added.sumOf { it.sizeBytes },
                        byCategory = added.groupingBy { it.category }.eachCount()
                    )
                },
                totalFiles = files.size,
                totalBytes = files.sumOf { it.sizeBytes },
                notBackedUp = files.count { it.backupState != BackupState.BACKED_UP }
            )
        }
    }
}
