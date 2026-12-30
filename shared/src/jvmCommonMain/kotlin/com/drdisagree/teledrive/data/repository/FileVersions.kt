package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.NoteStore
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.core.transfer.PreviewUploader
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FilePartDao
import com.drdisagree.teledrive.data.local.dao.FileVersionDao
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FileVersionEntity
import com.drdisagree.teledrive.data.remote.telegram.ManifestCodec
import com.drdisagree.teledrive.data.remote.telegram.RemoteFileManifest
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileVersion
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * An earlier version stays in the channel as its own message. Its caption starts with [MARKER], so
 * a sync files it under the history of its file instead of listing it as another file.
 */
class FileVersions(
    private val telegramClient: TelegramClient,
    private val manifestCodec: ManifestCodec,
    private val manifestPublisher: FileManifestPublisher,
    private val versionDao: FileVersionDao,
    private val fileDao: FileDao,
    private val filePartDao: FilePartDao,
    private val previewUploader: PreviewUploader,
    private val noteStore: NoteStore
) : FileVersionRepository, VersionKeeper {

    override fun observeVersions(fileId: String): Flow<List<FileVersion>> =
        versionDao.observeOf(fileId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun versions(fileId: String): List<FileVersion> =
        versionDao.of(fileId).map { it.toDomain() }

    override suspend fun canReplace(fileId: String): Boolean =
        fileDao.byId(fileId)?.let { !isSplit(it) && it.trashedAt == null } == true

    private suspend fun isSplit(entity: FileEntity): Boolean =
        entity.partCount > 1 || filePartDao.countOf(entity.id) > 0

    override suspend fun keep(entity: FileEntity): Boolean {
        val chatId = entity.chatId ?: return false
        val messageId = entity.messageId ?: return false
        val remoteFileId = entity.remoteFileId ?: return false
        if (isSplit(entity)) return false
        val version = FileVersionEntity(
            chatId = chatId,
            messageId = messageId,
            fileId = entity.id,
            remoteFileId = remoteFileId,
            remoteUniqueId = entity.remoteUniqueId,
            name = entity.name,
            mimeType = entity.mimeType,
            sizeBytes = entity.sizeBytes,
            contentHash = entity.contentHash,
            isEncrypted = entity.isEncrypted,
            modifiedAt = entity.modifiedAt,
            savedAt = System.currentTimeMillis(),
            captionPending = true
        )
        versionDao.upsert(version)
        publishMarker(version)
        dropOldest(entity.id)
        return true
    }

    /** Captions a dead connection left unwritten. */
    suspend fun publishPending(chatId: Long) {
        versionDao.captionPending(chatId).forEach { publishMarker(it) }
    }

    private suspend fun publishMarker(version: FileVersionEntity) {
        val caption = MARKER + manifestCodec.encode(manifestOf(version), version.isEncrypted, version.chatId)
        val result = manifestPublisher.publishCaption(version.chatId, version.messageId, caption)
        if (result is AppResult.Success) {
            versionDao.captionPublished(version.chatId, version.messageId)
        } else {
            SafeLog.w(TAG, "Version caption still owed: ${result.errorOrNull()}")
        }
    }

    private fun manifestOf(version: FileVersionEntity) = RemoteFileManifest(
        fileId = version.fileId,
        name = version.name,
        folderPath = "",
        mimeType = version.mimeType,
        sizeBytes = version.sizeBytes,
        contentHash = version.contentHash,
        encrypted = version.isEncrypted,
        createdAt = version.savedAt,
        modifiedAt = version.modifiedAt
    )

    private suspend fun dropOldest(fileId: String) {
        versionDao.of(fileId).drop(MAX_VERSIONS).forEach { deleteVersion(fileId, it.messageId) }
    }

    override suspend fun deleteVersion(fileId: String, messageId: Long): AppResult<Unit> {
        val version = versionDao.of(fileId).firstOrNull { it.messageId == messageId }
            ?: return AppResult.Failure(AppError.NotFound)
        return try {
            telegramClient.deleteMessages(version.chatId, listOf(version.messageId))
            versionDao.delete(version.chatId, listOf(version.messageId))
            AppResult.Success(Unit)
        } catch (e: TelegramException) {
            AppResult.Failure(
                if (e.isRateLimit) AppError.RateLimited(e.retryAfterSeconds ?: 0)
                else AppError.TelegramError(e.code, e.message)
            )
        }
    }

    override suspend fun replaceContent(fileId: String, localPath: String): AppResult<Unit> {
        val entity = fileDao.byId(fileId) ?: return AppResult.Failure(AppError.NotFound)
        val source = File(localPath)
        if (!source.isFile) return AppResult.Failure(AppError.NotFound)
        if (isSplit(entity)) return AppResult.Failure(AppError.UnsupportedOperation())
        keep(entity)
        startOver(entity, source)
        return AppResult.Success(Unit)
    }

    private suspend fun startOver(entity: FileEntity, source: File) {
        releaseIcon(entity)
        previewUploader.forgetLocalThumbnail(entity.id)
        fileDao.upsert(
            entity.copy(
                localPath = source.absolutePath,
                sizeBytes = source.length(),
                contentHash = null,
                messageId = null,
                remoteFileId = null,
                remoteUniqueId = null,
                iconFileId = null,
                width = null,
                height = null,
                durationMs = null,
                backupState = BackupState.NONE,
                modifiedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun releaseIcon(entity: FileEntity) {
        val chatId = entity.chatId ?: return
        val icon = entity.iconFileId ?: return
        fileDao.setIconFileId(entity.id, null)
        runCatching { previewUploader.release(chatId, icon) }
    }

    override suspend fun restore(fileId: String, messageId: Long): AppResult<Unit> {
        val entity = fileDao.byId(fileId) ?: return AppResult.Failure(AppError.NotFound)
        val version = versionDao.of(fileId).firstOrNull { it.messageId == messageId }
            ?: return AppResult.Failure(AppError.NotFound)
        // The content on screen has no other copy until its upload lands.
        if (entity.messageId == null) return AppResult.Failure(AppError.NoRemoteCopy)
        // Out of the history first, so trimming it can never drop the version being restored.
        versionDao.delete(version.chatId, listOf(version.messageId))
        if (!keep(entity)) {
            versionDao.upsert(version)
            return AppResult.Failure(AppError.UnsupportedOperation())
        }
        releaseIcon(entity)
        previewUploader.forgetLocalThumbnail(entity.id)
        entity.localPath?.takeIf(noteStore::holds)?.let { File(it).delete() }
        val restored = entity.copy(
            chatId = version.chatId,
            messageId = version.messageId,
            remoteFileId = version.remoteFileId,
            remoteUniqueId = version.remoteUniqueId,
            sizeBytes = version.sizeBytes,
            contentHash = version.contentHash,
            isEncrypted = version.isEncrypted,
            iconFileId = null,
            localPath = null,
            width = null,
            height = null,
            durationMs = null,
            backupState = BackupState.BACKED_UP,
            pendingPublish = true,
            modifiedAt = System.currentTimeMillis()
        )
        fileDao.upsert(restored)
        if (manifestPublisher.publish(restored) is AppResult.Success) {
            fileDao.clearPendingPublish(fileId)
            fileDao.setRemoteBase(fileId, FileBase.of(restored).toText())
        }
        return AppResult.Success(Unit)
    }

    /** True when [document] is an earlier version, so the sync must not list it as a file. */
    suspend fun absorb(document: RemoteDocument): Boolean {
        val known = versionDao.byMessage(document.chatId, document.messageId)
        if (!document.caption.startsWith(MARKER)) {
            if (known == null) return false
            if (known.captionPending) return true
            // Another device made this version current again.
            versionDao.delete(document.chatId, listOf(document.messageId))
            return false
        }
        if (known != null) {
            if (known.captionPending) versionDao.captionPublished(document.chatId, document.messageId)
            return true
        }
        val caption = document.caption.removePrefix(MARKER)
        val manifest = manifestCodec.decode(caption, document.chatId) ?: return true
        // Restored here a moment ago; the new caption is still on its way.
        if (fileDao.byId(manifest.fileId)?.let { it.messageId == document.messageId && it.pendingPublish } == true) {
            return true
        }
        versionDao.upsert(
            FileVersionEntity(
                chatId = document.chatId,
                messageId = document.messageId,
                fileId = manifest.fileId,
                remoteFileId = document.remoteFileId,
                remoteUniqueId = document.uniqueFileId,
                name = manifest.name,
                mimeType = manifest.mimeType,
                sizeBytes = manifest.sizeBytes,
                contentHash = manifest.contentHash,
                isEncrypted = manifest.encrypted,
                modifiedAt = manifest.modifiedAt,
                savedAt = manifest.createdAt,
                captionPending = false
            )
        )
        return true
    }

    suspend fun forgetMissing(chatId: Long, seenMessageIds: Set<Long>, before: Long) {
        val gone = versionDao.messageIdsIn(chatId).filter { it !in seenMessageIds }
            .filter { id -> versionDao.byMessage(chatId, id)?.let { it.savedAt < before } == true }
        gone.chunked(SQL_BATCH).forEach { versionDao.delete(chatId, it) }
    }

    private fun FileVersionEntity.toDomain() =
        FileVersion(fileId, messageId, name, sizeBytes, modifiedAt, savedAt)

    companion object {
        const val MARKER = "#teledrive-version "
        private const val TAG = "FileVersions"
        private const val MAX_VERSIONS = 10
        private const val SQL_BATCH = 500
    }
}
