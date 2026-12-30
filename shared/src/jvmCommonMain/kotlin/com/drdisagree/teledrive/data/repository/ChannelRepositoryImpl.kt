package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.crypto.DriveKeys
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.media.ChannelPhotoPreparer
import com.drdisagree.teledrive.core.telegram.DriveInvite
import com.drdisagree.teledrive.core.telegram.DriveSharing
import com.drdisagree.teledrive.core.telegram.InvitedDrive
import com.drdisagree.teledrive.core.telegram.StorageChannel
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.data.local.dao.StorageChannelDao
import com.drdisagree.teledrive.data.local.entity.StorageChannelEntity
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.model.DriveMember
import com.drdisagree.teledrive.domain.model.DriveRole
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.ExclusionRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Switching only points the app at another chat id; nothing is deleted or downloaded again. */
class ChannelRepositoryImpl(
    private val channelDao: StorageChannelDao,
    private val telegramClient: TelegramClient,
    private val settingsRepository: SettingsRepository,
    private val syncRepository: SyncRepository,
    private val channelOwnership: ChannelOwnership,
    private val exclusionRepository: ExclusionRepository,
    private val photoPreparer: ChannelPhotoPreparer,
    private val storagePaths: AppStoragePaths,
    private val driveKeys: DriveKeys,
    private val sharing: DriveSharing,
    /** Takes the user's own app data out of a drive before other people can read it. */
    private val clearAppData: suspend (Long) -> AppResult<Unit>
) : ChannelRepository {

    override fun observeChannels(): Flow<List<DriveChannel>> = combine(
        channelDao.observeAll(),
        settingsRepository.preferences.map { it.storageChatId },
        syncRepository.lockedFileCounts,
        driveKeys.changes
    ) { channels, activeId, locked, _ ->
        channels.map { channel -> channel.toDomain(activeId, locked[channel.chatId] ?: 0) }
    }

    override suspend fun refresh(): AppResult<List<DriveChannel>> = runTelegram {
        val remote = discoverChannels()
            ?: return@runTelegram AppResult.Failure(
                AppError.TelegramError(DISCOVERY_TIMEOUT_CODE, "Telegram did not respond")
            )
        val now = System.currentTimeMillis()
        for (channel in remote) {
            val known = channelDao.byId(channel.chatId)
            if (known == null) {
                channelDao.upsert(
                    StorageChannelEntity(
                        chatId = channel.chatId,
                        title = channel.title,
                        remoteFileCount = channel.documentCount,
                        encryptUploads = false,
                        role = channel.role,
                        memberCount = channel.memberCount,
                        addedAt = now,
                        lastOpenedAt = 0
                    )
                )
                driveKeys.markOthers(channel.chatId, channel.role != DriveRole.OWNER)
            } else {
                noteStanding(known, channel.role, channel.memberCount)
                if (known.title != channel.title) {
                    channelDao.setTitle(channel.chatId, channel.title)
                }
                if (known.remoteFileCount != channel.documentCount) {
                    channelDao.setRemoteFileCount(channel.chatId, channel.documentCount)
                }
            }
            seedDefaultsOnce(channel.chatId)
            refreshPhoto(channel.chatId)
        }
        val activeId = settingsRepository.preferences.first().storageChatId
        if (activeId != null && channelDao.byId(activeId)?.lastOpenedAt == 0L) {
            channelDao.touch(activeId, now)
        }
        val remoteIds = remote.map { it.chatId }.toSet()
        channelDao.all()
            .filter { it.chatId !in remoteIds && it.chatId != activeId }
            .forEach { stale ->
                if (telegramClient.chatExists(stale.chatId) == false) {
                    SafeLog.w(TAG, "Dropping a drive no longer on the account #${stale.chatId}")
                    forget(stale.chatId)
                }
            }
        AppResult.Success(channelDao.all().map { it.toDomain(activeId) })
    }

    /**
     * Right after sign in TDLib has not loaded the chat list, so discovery retries until every
     * known drive is found.
     */
    private suspend fun discoverChannels(): List<StorageChannel>? {
        val knownIds = channelDao.all().map { it.chatId }
        val found = withTimeoutOrNull(DISCOVERY_BUDGET_MS.milliseconds) {
            var pass: List<StorageChannel> = emptyList()
            repeat(DISCOVERY_ATTEMPTS) { attempt ->
                pass = telegramClient.listStorageChannels(knownIds)
                if (pass.isNotEmpty() && pass.map { it.chatId }.containsAll(knownIds)) {
                    return@withTimeoutOrNull pass
                }
                if (attempt < DISCOVERY_ATTEMPTS - 1) delay(DISCOVERY_RETRY_MS.milliseconds)
            }
            pass
        }
        if (found == null) {
            SafeLog.w(TAG, "Drive discovery ran out of time")
            return null
        }
        if (found.isEmpty()) SafeLog.d(TAG, "No drive channels found on this account")
        return found
    }

    override suspend fun refreshKnown(): AppResult<Unit> = runTelegram {
        for (channel in channelDao.all()) {
            seedDefaultsOnce(channel.chatId)
            refreshPhoto(channel.chatId)
            refreshStanding(channel)
        }
        AppResult.Success(Unit)
    }

    /** Someone may have been made an editor, or lost it, since the last look. */
    private suspend fun refreshStanding(channel: StorageChannelEntity) {
        val standing = try {
            sharing.standing(channel.chatId) ?: return
        } catch (_: TelegramException) {
            return
        }
        noteStanding(channel, standing.role, standing.memberCount)
    }

    private suspend fun noteStanding(known: StorageChannelEntity, role: DriveRole, memberCount: Int) {
        if (known.role == role && known.memberCount == memberCount) return
        channelDao.setStanding(known.chatId, role, memberCount)
        driveKeys.markOthers(known.chatId, role != DriveRole.OWNER)
    }

    override suspend fun activeDriveMissing(): Boolean {
        val activeId = settingsRepository.preferences.first().storageChatId ?: return false
        return runCatching { telegramClient.chatExists(activeId) }.getOrNull() == false
    }

    override suspend fun pruneDeleted(): AppResult<Int> = runTelegram {
        var removed = 0
        for (channel in channelDao.all()) {
            if (telegramClient.chatExists(channel.chatId) == false) {
                forget(channel.chatId)
                removed++
                SafeLog.d(TAG, "Dropped a drive whose channel is gone")
            }
        }
        val activeId = settingsRepository.preferences.first().storageChatId
        if (removed > 0 && activeId != null && channelDao.fileCount(activeId) == 0) {
            channelDao.touch(activeId, System.currentTimeMillis())
            seedDefaultsOnce(activeId)
            syncRepository.fullResync()
        }
        AppResult.Success(removed)
    }

    override suspend fun create(label: String): AppResult<DriveChannel> = runTelegram {
        val created = telegramClient.createStorageChannel(label)
        val now = System.currentTimeMillis()
        channelDao.upsert(
            StorageChannelEntity(
                chatId = created.chatId,
                title = created.title,
                encryptUploads = false,
                addedAt = now,
                lastOpenedAt = 0
            )
        )
        seedDefaultsOnce(created.chatId)
        SafeLog.d(TAG, "Registered a new drive channel")
        AppResult.Success(channelDao.byId(created.chatId)!!.toDomain(activeId = null))
    }

    override suspend fun switchTo(chatId: Long, index: Boolean): AppResult<Unit> {
        val current = settingsRepository.preferences.first().storageChatId
        if (current == chatId) return AppResult.Success(Unit)

        val known = channelDao.byId(chatId) ?: return AppResult.Failure(AppError.NotFound)
        settingsRepository.update { it.copy(storageChatId = chatId) }
        channelDao.touch(chatId, System.currentTimeMillis())
        channelOwnership.claimUnowned(chatId)
        seedDefaultsOnce(chatId)

        if (!index) return AppResult.Success(Unit)

        return if (channelDao.fileCount(chatId) == 0) {
            when (val result = syncRepository.fullResync()) {
                is AppResult.Success -> AppResult.Success(Unit)
                is AppResult.Failure -> AppResult.Failure(result.error)
            }
        } else {
            SafeLog.d(TAG, "Switched to an already indexed drive")
            AppResult.Success(Unit)
        }.also { if (known.lastOpenedAt == 0L) syncRepository.incrementalSync() }
    }

    override suspend fun rename(chatId: Long, label: String): AppResult<Unit> = runTelegram {
        val title = telegramClient.renameStorageChannel(chatId, label)
        channelDao.setTitle(chatId, title)
        AppResult.Success(Unit)
    }

    override suspend fun setPhoto(chatId: Long, imagePath: String?): AppResult<Unit> {
        if (imagePath == null) return uploadPhoto(chatId, null)
        val prepared = photoFile(chatId)
        val ready = withContext(Dispatchers.IO) { photoPreparer.prepare(File(imagePath), prepared) }
        if (!ready) return AppResult.Failure(AppError.ImageUnreadable)
        return uploadPhoto(chatId, prepared)
    }

    override suspend fun setGeneratedPhoto(
        chatId: Long,
        pixels: IntArray,
        size: Int
    ): AppResult<Unit> {
        val prepared = photoFile(chatId)
        val ready = withContext(Dispatchers.IO) {
            photoPreparer.encode(pixels, size, size, prepared)
        }
        if (!ready) return AppResult.Failure(AppError.ImageUnreadable)
        return uploadPhoto(chatId, prepared)
    }

    private fun photoFile(chatId: Long): File =
        File(storagePaths.cacheDir, "$PHOTO_DIR/$chatId-${System.currentTimeMillis()}.jpg")

    private suspend fun uploadPhoto(chatId: Long, prepared: File?): AppResult<Unit> = runTelegram {
        val path = telegramClient.setChannelPhoto(chatId, prepared?.absolutePath)
        if (prepared == null || path != null) {
            channelDao.setPhotoPath(chatId, path)
            prepared?.delete()
        }
        AppResult.Success(Unit)
    }

    override suspend fun deleteRemotely(chatId: Long): AppResult<Unit> {
        val drives = channelDao.all()
        if (drives.firstOrNull { it.chatId == chatId }?.role?.let { it != DriveRole.OWNER } == true) {
            return leave(chatId)
        }
        if (drives.count { it.role == DriveRole.OWNER } <= 1) {
            return AppResult.Failure(AppError.LastDriveRemaining)
        }
        return deleteConfirmed(chatId)
    }

    override suspend fun inviteLink(chatId: Long): AppResult<String> = runTelegram {
        if (channelDao.byId(chatId)?.role != DriveRole.OWNER) return@runTelegram AppResult.Failure(AppError.ReadOnlyDrive)
        when (val cleared = clearAppData(chatId)) {
            is AppResult.Failure -> cleared
            is AppResult.Success -> AppResult.Success(sharing.inviteLink(chatId))
        }
    }

    override suspend fun revokeInvites(chatId: Long): AppResult<Unit> = runTelegram {
        sharing.revokeInvites(chatId)
        AppResult.Success(Unit)
    }

    override suspend fun look(link: String): AppResult<InvitedDrive> = runInvite {
        val url = DriveInvite.linkIn(link) ?: return@runInvite AppResult.Failure(AppError.NotADriveLink)
        sharing.look(url)?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.NotADriveLink)
    }

    override suspend fun join(link: String): AppResult<DriveChannel> = runInvite {
        val url = DriveInvite.linkIn(link) ?: return@runInvite AppResult.Failure(AppError.NotADriveLink)
        val joined = sharing.join(url)
        if (channelDao.byId(joined.chatId) == null) {
            channelDao.upsert(
                StorageChannelEntity(
                    chatId = joined.chatId,
                    title = joined.title,
                    encryptUploads = null,
                    role = joined.role,
                    memberCount = joined.memberCount,
                    addedAt = System.currentTimeMillis(),
                    lastOpenedAt = 0
                )
            )
            driveKeys.markOthers(joined.chatId, joined.role != DriveRole.OWNER)
        }
        seedDefaultsOnce(joined.chatId)
        refreshPhoto(joined.chatId)
        AppResult.Success(channelDao.byId(joined.chatId)!!.toDomain(activeId = null))
    }

    /** Telegram answers a link that is wrong, used up or taken back with a plain bad request. */
    private inline fun <T> runInvite(block: () -> AppResult<T>): AppResult<T> {
        val result = runTelegram(block)
        val code = ((result as? AppResult.Failure)?.error as? AppError.TelegramError)?.code
        return if (code == BAD_REQUEST) AppResult.Failure(AppError.NotADriveLink) else result
    }

    override suspend fun members(chatId: Long): AppResult<List<DriveMember>> = runTelegram {
        val members = sharing.members(chatId)
        channelDao.byId(chatId)?.let { noteStanding(it, it.role, members.size) }
        AppResult.Success(members)
    }

    override suspend fun setRole(chatId: Long, userId: Long, role: DriveRole): AppResult<Unit> = runTelegram {
        sharing.setRole(chatId, userId, role)
        AppResult.Success(Unit)
    }

    override suspend fun removeMember(chatId: Long, userId: Long): AppResult<Unit> = runTelegram {
        sharing.remove(chatId, userId)
        AppResult.Success(Unit)
    }

    override suspend fun leave(chatId: Long): AppResult<Unit> = runTelegram {
        val drives = channelDao.all()
        if (drives.firstOrNull { it.chatId == chatId }?.role == DriveRole.OWNER) {
            return@runTelegram AppResult.Failure(AppError.UnsupportedOperation("The owner cannot leave a drive"))
        }
        if (drives.size <= 1) return@runTelegram AppResult.Failure(AppError.LastDriveRemaining)
        try {
            sharing.leave(chatId)
        } catch (e: TelegramException) {
            if (telegramClient.chatExists(chatId) != false) throw e
        }
        forget(chatId)
        driveKeys.markOthers(chatId, false)
        AppResult.Success(Unit)
    }

    private suspend fun deleteConfirmed(chatId: Long): AppResult<Unit> = runTelegram {
        try {
            telegramClient.deleteStorageChannel(chatId)
        } catch (e: TelegramException) {
            if (telegramClient.chatExists(chatId) != false) throw e
            SafeLog.w(TAG, "Drive channel was already gone, removing it here")
        }
        forget(chatId)
        AppResult.Success(Unit)
    }

    /**
     * The first drive to ask adopts folders configured in the device preferences, so an upgrade
     * keeps them.
     */
    override suspend fun backupFolders(chatId: Long): Set<String> {
        val row = channelDao.byId(chatId) ?: return emptySet()
        if (!row.role.canWrite) return emptySet()
        val stored = row.backupFolders.toFolderSet()
        if (stored.isNotEmpty() || row.role != DriveRole.OWNER) return stored

        val legacy = settingsRepository.preferences.first().backupFolders
        if (legacy.isEmpty()) return emptySet()
        setBackupFolders(chatId, legacy)
        settingsRepository.update { it.copy(backupFolders = emptySet()) }
        SafeLog.d(TAG, "Adopted ${legacy.size} backup folders from device settings")
        return legacy
    }

    override suspend fun setBackupFolders(chatId: Long, folders: Set<String>) {
        channelDao.setBackupFolders(chatId, folders.joinToString(FOLDER_SEPARATOR))
        val paused = pausedBackupFolders(chatId)
        if (paused.any { it !in folders }) {
            channelDao.setPausedBackupFolders(
                chatId,
                paused.intersect(folders).joinToString(FOLDER_SEPARATOR)
            )
        }

        val replacing = replacingBackupFolders(chatId)
        if (replacing.any { it !in folders }) {
            channelDao.setReplacingBackupFolders(
                chatId,
                replacing.intersect(folders).joinToString(FOLDER_SEPARATOR)
            )
        }
    }

    override suspend fun activeBackupFolders(chatId: Long): Set<String> =
        backupFolders(chatId) - pausedBackupFolders(chatId)

    override suspend fun setBackupFolderPaused(chatId: Long, folder: String, paused: Boolean) {
        val current = pausedBackupFolders(chatId)
        val updated = if (paused) current + folder else current - folder
        if (updated == current) return
        channelDao.setPausedBackupFolders(chatId, updated.joinToString(FOLDER_SEPARATOR))
    }

    override suspend fun setBackupPaused(chatId: Long, paused: Boolean) {
        channelDao.setBackupPaused(chatId, paused)
    }

    override suspend fun setEncryptUploads(chatId: Long, encrypt: Boolean) {
        channelDao.setEncryptUploads(chatId, encrypt)
    }

    private suspend fun pausedBackupFolders(chatId: Long): Set<String> =
        channelDao.byId(chatId)?.pausedBackupFolders?.toFolderSet().orEmpty()

    override suspend fun replacingBackupFolders(chatId: Long): Set<String> =
        channelDao.byId(chatId)?.replacingBackupFolders?.toFolderSet().orEmpty()

    override suspend fun setBackupFolderReplacing(chatId: Long, folder: String, replacing: Boolean) {
        val current = replacingBackupFolders(chatId)
        val updated = if (replacing) current + folder else current - folder
        if (updated == current) return

        channelDao.setReplacingBackupFolders(chatId, updated.joinToString(FOLDER_SEPARATOR))
    }

    /**
     * Fetched on every refresh so a changed picture propagates; a failed fetch keeps the last one.
     */
    private suspend fun refreshPhoto(chatId: Long) {
        val current = runCatching { telegramClient.fetchChannelPhoto(chatId) }
            .getOrElse { return }
        if (current != channelDao.byId(chatId)?.photoPath) {
            channelDao.setPhotoPath(chatId, current)
        }
    }

    private suspend fun seedDefaultsOnce(chatId: Long) {
        if (channelDao.byId(chatId)?.defaultsSeeded != false) return
        exclusionRepository.ensureDefaults(chatId)
        channelDao.markDefaultsSeeded(chatId)
    }

    private suspend fun forget(chatId: Long) {
        channelDao.deleteFiles(chatId)
        channelDao.deleteFolders(chatId)
        channelDao.delete(chatId)
        if (settingsRepository.preferences.first().storageChatId == chatId) {
            val left = channelDao.all()
            val fallback = left.firstOrNull { it.role == DriveRole.OWNER } ?: left.firstOrNull()
            settingsRepository.update { it.copy(storageChatId = fallback?.chatId) }
            fallback?.let { channelOwnership.claimUnowned(it.chatId) }
        }
        SafeLog.d(TAG, "Removed a drive from this device")
    }

    private suspend fun StorageChannelEntity.toDomain(
        activeId: Long?,
        lockedFiles: Int = 0
    ) = DriveChannel(
        chatId = chatId,
        title = title,
        fileCount = channelDao.fileCount(chatId),
        remoteFileCount = remoteFileCount,
        storedBytes = channelDao.storedBytes(chatId),
        backupFolders = if (role.canWrite) backupFolders.toFolderSet() else emptySet(),
        pausedBackupFolders = pausedBackupFolders.toFolderSet(),
        replacingBackupFolders = replacingBackupFolders.toFolderSet(),
        backupPaused = backupPaused,
        ownKey = driveKeys.usesOwnKey(chatId),
        keyReady = driveKeys.keyReady(chatId),
        encryptUploads = driveKeys.encryptsUploads(chatId),
        photoPath = photoPath?.takeIf { File(it).exists() },
        isActive = chatId == activeId,
        isIndexed = lastOpenedAt > 0 || channelDao.fileCount(chatId) > 0,
        lastOpenedAt = lastOpenedAt,
        lockedFiles = lockedFiles,
        role = role,
        memberCount = memberCount,
        usesAccountKey = driveKeys.usesSharedKey(chatId)
    )

    private fun String.toFolderSet(): Set<String> =
        split(FOLDER_SEPARATOR).filter { it.isNotBlank() }.toSet()

    private inline fun <T> runTelegram(block: () -> AppResult<T>): AppResult<T> = try {
        block()
    } catch (e: TelegramException) {
        AppResult.Failure(
            if (e.isChannelLimit) {
                AppError.ChannelLimitReached
            } else if (e.isRateLimit) {
                AppError.RateLimited(e.retryAfterSeconds ?: 0)
            } else {
                AppError.TelegramError(e.code, e.message)
            }
        )
    }

    private companion object {
        const val TAG = "ChannelRepository"
        const val PHOTO_DIR = "drive-photos"
        const val DISCOVERY_BUDGET_MS = 60_000L
        const val DISCOVERY_TIMEOUT_CODE = 408
        const val BAD_REQUEST = 400
        const val DISCOVERY_ATTEMPTS = 4
        const val DISCOVERY_RETRY_MS = 1_500L
        const val FOLDER_SEPARATOR = "\n"
    }
}
