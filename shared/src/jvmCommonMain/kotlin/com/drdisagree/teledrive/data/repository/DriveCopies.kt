package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.crypto.DriveKeys
import com.drdisagree.teledrive.core.crypto.KeyUnavailableException
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.telegram.ReadOnlyDrives
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.remote.telegram.ManifestCodec
import com.drdisagree.teledrive.data.remote.telegram.RemoteFileManifest
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Puts copies of files into another drive. Telegram makes the copy itself where it can, so nothing has
 * to be fetched or sent again; only encrypted, split and not yet uploaded files go through this device.
 */
class DriveCopies(
    private val telegram: TelegramClient,
    private val fileDao: FileDao,
    private val fetcher: FileFetcher,
    private val codec: ManifestCodec,
    private val driveKeys: DriveKeys,
    private val streamCrypto: StreamCrypto,
    private val channels: ChannelRepository,
    private val paths: AppStoragePaths
) {

    data class Progress(val done: Int, val total: Int, val name: String)

    data class Result(val copied: Int, val failed: Int)

    data class Album(val drive: DriveChannel, val link: String, val result: Result)

    suspend fun copy(fileIds: List<String>, toChatId: Long, onProgress: (Progress) -> Unit): AppResult<Result> {
        val encrypt = driveKeys.encryptsUploads(toChatId)
        if (encrypt && !driveKeys.exists(toChatId)) return AppResult.Failure(AppError.KeyUnreadable)
        val rows = fileIds.chunked(BATCH).flatMap { fileDao.byIds(it) }
        var copied = 0
        var failure: AppError? = null
        for ((index, row) in rows.withIndex()) {
            onProgress(Progress(index, rows.size, row.name))
            try {
                if (copyOne(row, toChatId, encrypt)) copied++
            } catch (e: TelegramException) {
                SafeLog.w(TAG, "A file could not be copied to another drive", e)
                failure = AppError.TelegramError(e.code, e.message)
                // Nothing after this one would go through either.
                if (e.code == ReadOnlyDrives.REFUSED) return AppResult.Failure(AppError.ReadOnlyDrive)
                if (e.isRateLimit) {
                    failure = AppError.RateLimited(e.retryAfterSeconds ?: 0)
                    break
                }
            } catch (e: KeyUnavailableException) {
                SafeLog.w(TAG, "A file needs a key that is not here", e)
                failure = AppError.KeyUnreadable
            } catch (e: IOException) {
                SafeLog.w(TAG, "A file could not be read for another drive", e)
            }
        }
        onProgress(Progress(rows.size, rows.size, ""))
        if (copied == 0 && failure != null) return AppResult.Failure(failure)
        return AppResult.Success(Result(copied, rows.size - copied))
    }

    /** A drive of its own, so whoever gets the link sees these files and nothing else. */
    suspend fun shareAlbum(name: String, fileIds: List<String>, onProgress: (Progress) -> Unit): AppResult<Album> {
        val drive = when (val made = channels.create(name)) {
            is AppResult.Success -> made.value
            is AppResult.Failure -> return made
        }
        val result = when (val copy = copy(fileIds, drive.chatId, onProgress)) {
            is AppResult.Success -> copy.value
            is AppResult.Failure -> {
                channels.deleteRemotely(drive.chatId)
                return copy
            }
        }
        return when (val link = channels.inviteLink(drive.chatId)) {
            is AppResult.Success -> AppResult.Success(Album(drive, link.value, result))
            is AppResult.Failure -> link
        }
    }

    private suspend fun copyOne(row: FileEntity, toChatId: Long, encrypt: Boolean): Boolean {
        val copy = row.copy(id = UUID.randomUUID().toString(), chatId = toChatId, isEncrypted = encrypt)
        val caption = captionOf(copy, toChatId)
        val remoteId = row.remoteFileId
        if (remoteId != null && !encrypt && !row.isEncrypted && row.partCount <= 1) {
            telegram.copyDocument(toChatId, remoteId, row.name, row.mimeType, caption)
            return true
        }
        if (encrypt.sizeOf(row.sizeBytes) > telegram.getLimits().maxFileBytes) return false
        return fetcher.withFile(row.toDomain()) { file ->
            if (encrypt) sealed(copy, file, toChatId) { send(copy, it, toChatId, caption) } else send(copy, file, toChatId, caption)
        } ?: false
    }

    private fun Boolean.sizeOf(bytes: Long): Long = if (this) streamCrypto.storedSize(bytes) else bytes

    private suspend fun sealed(copy: FileEntity, file: File, chatId: Long, use: suspend (File) -> Boolean): Boolean {
        val target = File(paths.cacheDir.apply { mkdirs() }, "${copy.id}.tde")
        return try {
            withContext(Dispatchers.IO) {
                file.inputStream().buffered().use { input ->
                    target.outputStream().buffered().use { streamCrypto.encryptStream(driveKeys.forEncryption(chatId), input, it) }
                }
            }
            use(target)
        } finally {
            target.delete()
        }
    }

    private suspend fun send(copy: FileEntity, file: File, chatId: Long, caption: String): Boolean {
        var arrived = false
        telegram.uploadDocument(
            chatId = chatId,
            localPath = file.absolutePath,
            fileName = if (copy.isEncrypted) "${copy.id}.tde" else copy.name,
            mimeType = if (copy.isEncrypted) "application/octet-stream" else copy.mimeType,
            caption = caption
        ).collect { if (it is TelegramUploadEvent.Completed) arrived = true }
        return arrived
    }

    /** Folders, stars, tags and notes to oneself stay behind; the other drive has its own. */
    private fun captionOf(copy: FileEntity, chatId: Long): String = codec.encode(
        RemoteFileManifest(
            fileId = copy.id,
            name = copy.name,
            folderPath = "",
            folderId = null,
            mimeType = copy.mimeType,
            sizeBytes = copy.sizeBytes,
            contentHash = copy.contentHash,
            encrypted = copy.isEncrypted,
            createdAt = copy.createdAt,
            modifiedAt = copy.modifiedAt,
            width = copy.width,
            height = copy.height,
            durationMs = copy.durationMs
        ),
        copy.isEncrypted,
        chatId
    )

    private companion object {
        const val TAG = "DriveCopies"
        const val BATCH = 500
    }
}
