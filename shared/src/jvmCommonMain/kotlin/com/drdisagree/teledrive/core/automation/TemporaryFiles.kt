package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FileExpiryDao
import com.drdisagree.teledrive.data.local.entity.FileExpiryEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.data.repository.ActivityLog
import com.drdisagree.teledrive.domain.model.ActivityKind
import com.drdisagree.teledrive.domain.model.TemporaryFile
import com.drdisagree.teledrive.domain.repository.TrashRepository
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/** Files that go to the trash by themselves; there they wait like anything else thrown away. */
@OptIn(ExperimentalCoroutinesApi::class)
class TemporaryFiles(
    private val dao: FileExpiryDao,
    private val fileDao: FileDao,
    /** Without the diary, which gets a line of its own for this. */
    private val trash: TrashRepository,
    private val log: ActivityLog,
    private val activeChannel: ActiveChannel,
    private val now: () -> Long = System::currentTimeMillis
) {

    fun observe(): Flow<List<TemporaryFile>> = activeChannel.observe().flatMapLatest { dao.observe(it) }.map { rows ->
        val files = rows.map { it.fileId }.chunked(BATCH).flatMap { fileDao.byIds(it) }.associateBy { it.id }
        rows.mapNotNull { row -> files[row.fileId]?.let { TemporaryFile(it.toDomain(), row.expiresAt) } }
    }

    fun observeOf(fileId: String): Flow<Long?> = dao.observeOf(fileId)

    suspend fun set(fileIds: List<String>, expiresAt: Long) {
        fileIds.chunked(BATCH).forEach { ids -> dao.put(ids.map { FileExpiryEntity(it, expiresAt, now()) }) }
    }

    suspend fun keep(fileIds: List<String>) = fileIds.chunked(BATCH).forEach { dao.forget(it) }

    fun start(scope: CoroutineScope): Job = scope.launch {
        while (true) {
            try {
                sweep()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w(TAG, "Temporary files could not be cleared", e)
            }
            delay(LOOK_EVERY)
        }
    }

    suspend fun sweep(): Int {
        dao.forgetGone()
        val due = dao.due(now())
        val files = due.chunked(BATCH).flatMap { fileDao.byIds(it) }
        // One drive at a time, because the trash and the diary both work on the open one.
        val open = files.filter { it.chatId == activeChannel.id() }
        if (open.isEmpty()) return 0
        if (trash.moveFilesToTrash(open.map { it.id }) is AppResult.Failure) return 0
        dao.forgetGone()
        log.add(
            ActivityKind.EXPIRED, open.first().name, open.size, folderId = open.first().folderId,
            undo = ActivityLog.Undo(open.map { it.id })
        )
        return open.size
    }

    private companion object {
        const val TAG = "TemporaryFiles"
        const val BATCH = 500
        val LOOK_EVERY = 10.minutes
    }
}
