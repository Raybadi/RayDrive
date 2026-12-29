package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramConnectionState
import com.drdisagree.teledrive.data.local.dao.FileCheckDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FilePartDao
import com.drdisagree.teledrive.data.local.entity.FileCheckEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCheckResult
import com.drdisagree.teledrive.domain.repository.TransferRepository
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Looks whether the files are really still in Telegram, and sends lost ones again where it can. */
class BackupHealth(
    private val telegram: TelegramClient,
    private val checks: FileCheckDao,
    private val fileDao: FileDao,
    private val partDao: FilePartDao,
    private val fetcher: FileFetcher,
    private val transfers: TransferRepository,
    private val activeChannel: ActiveChannel,
    private val now: () -> Long = System::currentTimeMillis
) {

    data class Progress(val done: Int, val total: Int, val repaired: Int, val lost: Int)

    private val running = Mutex()

    /**
     * Checks at most [limit] files not looked at since [before], and opens the start of up to
     * [samples] of them. Returns null when Telegram cannot be reached, because an unreachable
     * channel would look like a drive full of lost files.
     */
    suspend fun check(
        limit: Int = Int.MAX_VALUE,
        before: Long = now(),
        samples: Int = SAMPLES,
        onProgress: (Progress) -> Unit = {}
    ): Progress? = running.withLock {
        val chatId = activeChannel.id() ?: return null
        if (telegram.connectionState.value != TelegramConnectionState.READY) return null
        if (telegram.chatExists(chatId) != true) return null
        val total = minOf(checks.checkable(chatId), limit)
        val sampleEvery = (total / samples.coerceAtLeast(1)).coerceAtLeast(1)
        var progress = Progress(0, total, 0, 0)
        onProgress(progress)
        var unclearInRow = 0
        val unclear = mutableSetOf<String>()
        while (progress.done < limit) {
            val batch = checks.due(chatId, before, BATCH + unclear.size).filter { it.id !in unclear }
            if (batch.isEmpty()) break
            for (file in batch) {
                if (progress.done >= limit) break
                val healthy = isHealthy(chatId, file, readStart = samples > 0 && progress.done % sampleEvery == 0)
                val result = when (healthy) {
                    true -> FileCheckResult.HEALTHY
                    false -> repair(file)
                    null -> null
                }
                if (result == null) {
                    unclear += file.id
                    // One odd file is skipped; many in a row mean the connection is gone.
                    if (++unclearInRow >= MAX_UNCLEAR) return null
                } else {
                    unclearInRow = 0
                    checks.upsert(listOf(FileCheckEntity(file.id, result, now())))
                }
                progress = progress.copy(
                    done = progress.done + 1,
                    repaired = progress.repaired + if (result == FileCheckResult.REPAIRED) 1 else 0,
                    lost = progress.lost + if (result == FileCheckResult.LOST) 1 else 0
                )
                onProgress(progress)
            }
        }
        progress
    }

    /** Null when it cannot be told. */
    private suspend fun isHealthy(chatId: Long, file: FileEntity, readStart: Boolean): Boolean? {
        val messages = partDao.partsOf(file.id).map { it.messageId }.ifEmpty { listOf(file.messageId) }
        messages.forEach { messageId ->
            when (telegram.messageExists(chatId, messageId ?: return false)) {
                true -> Unit
                false -> return false
                null -> return null
            }
        }
        if (!readStart || file.sizeBytes == 0L) return true
        return try {
            withTimeoutOrNull(READ_TIMEOUT_MS.milliseconds) {
                fetcher.head(file.toDomain().copy(localPath = null), START_BYTES)?.isNotEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, "The start of a file could not be read", e)
            null
        }
    }

    private suspend fun repair(file: FileEntity): FileCheckResult {
        val local = file.localPath?.let(::File)?.takeIf { it.isFile && it.canRead() && it.length() == file.sizeBytes }
            ?: return FileCheckResult.LOST
        fileDao.upsert(
            file.copy(
                localPath = local.absolutePath,
                messageId = null,
                remoteFileId = null,
                remoteUniqueId = null,
                backupState = BackupState.NONE
            )
        )
        return if (transfers.enqueueUpload(file.id) is AppResult.Success) FileCheckResult.REPAIRED else FileCheckResult.LOST
    }

    companion object {
        private const val TAG = "BackupHealth"
        private const val BATCH = 50
        private const val SAMPLES = 20
        private const val MAX_UNCLEAR = 5
        private const val START_BYTES = 4 * 1024
        private const val READ_TIMEOUT_MS = 60_000L
    }
}
