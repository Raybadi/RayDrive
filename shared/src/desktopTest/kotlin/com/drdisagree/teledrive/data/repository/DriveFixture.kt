package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.crypto.SecureFileDeleter
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.media.MediaInfo
import com.drdisagree.teledrive.core.media.MediaMetadataExtractor
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.core.telegram.DriveStanding
import com.drdisagree.teledrive.core.telegram.StorageChannel
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.data.local.entity.StorageChannelEntity
import com.drdisagree.teledrive.domain.model.DriveRole
import com.drdisagree.teledrive.domain.repository.ExclusionRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import com.drdisagree.teledrive.testing.unused
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

/** The real repositories on top of a fake Telegram, put together the way the app does it. */
internal class DriveFixture : AutoCloseable {
    val harness = SyncHarness()
    private val database = harness.database
    var now = 1_800_000_000_000L
    val sharing = FakeSharing(DriveStanding(DriveRole.OWNER, 1, invited = false))
    val cleared = mutableListOf<Long>()
    val access = DriveAccess(harness.activeChannel, database.storageChannelDao())
    val locks = FolderLock(database.lockedFolderDao(), database.folderDao(), harness.storagePaths) { now }
    val rawFiles = FileRepositoryImpl(
        fileDao = database.fileDao(),
        folderDao = database.folderDao(),
        publishScheduler = harness.scheduler,
        localCopyDeleter = unused(),
        telegramClient = harness.telegram,
        manifestCodec = harness.codec,
        folderPathResolver = harness.folderPaths,
        activeChannel = harness.activeChannel,
        noteStore = harness.noteStore,
        streamCrypto = StreamCrypto(),
        driveKeys = harness.driveKeys,
        settingsRepository = harness.settings,
        fileImporter = unused(),
        mediaMetadataExtractor = object : MediaMetadataExtractor {
            override fun extract(file: File, mimeType: String) = MediaInfo(null, null, null)
        },
        versionKeeper = harness.fileVersions
    )
    val uploads = mutableListOf<String>()
    val transfers = object : TransferRepository by unused() {
        override suspend fun cancelForFiles(fileIds: List<String>) = Unit
        override suspend fun enqueueUpload(fileId: String, priority: Int): AppResult<String> =
            AppResult.Success(fileId).also { uploads += fileId }
    }
    private val guardedFiles = GuardedFiles(rawFiles, access, locks)
    val guardedTrash = GuardedTrash(
        TrashRepositoryImpl(
            storagePaths = harness.storagePaths,
            fileDao = database.fileDao(),
            folderDao = database.folderDao(),
            backupDao = database.backupDao(),
            thumbnailDao = database.thumbnailDao(),
            telegramClient = harness.telegram,
            secureFileDeleter = SecureFileDeleter(),
            publishScheduler = harness.scheduler,
            pendingDeleteDao = database.pendingDeleteDao(),
            filePartDao = database.filePartDao(),
            activeChannel = harness.activeChannel,
            transferRepository = transfers,
            tombstoneDao = database.folderTombstoneDao(),
            fileVersionDao = database.fileVersionDao(),
            fileTextDao = database.fileTextDao(),
            playlistDao = database.playlistDao(),
            automationDao = database.automationDao(),
            photoPlaceDao = database.photoPlaceDao(),
            photoInsightDao = database.photoInsightDao(),
            fileCheckDao = database.fileCheckDao()
        ),
        access, locks
    )
    private val rawTags = TagRepositoryImpl(database.tagDao(), database.fileDao(), harness.activeChannel, harness.scheduler)
    val log = ActivityLog(database.activityDao(), guardedFiles, guardedTrash, rawTags, harness.activeChannel, locks) { now }
    val files: FileRepository = RecordedFiles(guardedFiles, log)
    val trash: TrashRepository = RecordedTrash(guardedTrash, guardedFiles, log)
    val tags: TagRepository = RecordedTags(rawTags, guardedFiles, log)
    val channels = ChannelRepositoryImpl(
        channelDao = database.storageChannelDao(),
        telegramClient = object : TelegramClient by harness.telegram {
            override suspend fun createStorageChannel(label: String) = StorageChannel(ALBUM, "TeleDrive $label", 0)
            override suspend fun fetchChannelPhoto(chatId: Long): String? = null
            override suspend fun chatExists(chatId: Long): Boolean? = true
        },
        settingsRepository = harness.settings,
        syncRepository = object : SyncRepository by unused() {
            override val lockedFileCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
        },
        channelOwnership = ChannelOwnership(database.fileDao(), database.folderDao(), database.exclusionDao()),
        exclusionRepository = object : ExclusionRepository by unused() {
            override suspend fun ensureDefaults(chatId: Long) = Unit
        },
        photoPreparer = unused(),
        storagePaths = harness.storagePaths,
        driveKeys = harness.driveKeys,
        sharing = sharing,
        clearAppData = { AppResult.Success(Unit).also { _ -> cleared += it } }
    )

    suspend fun drive(chatId: Long = TEST_CHAT, role: DriveRole = DriveRole.OWNER) = database.storageChannelDao().upsert(
        StorageChannelEntity(chatId, "TeleDrive", role = role, defaultsSeeded = true, addedAt = 1, lastOpenedAt = 1)
    ).also { harness.driveKeys.markOthers(chatId, role != DriveRole.OWNER) }

    suspend fun folder(name: String, parent: String? = null): String =
        (rawFiles.createFolder(parent, name) as AppResult.Success).value.id

    suspend fun local(name: String, folder: String? = null, text: String = name): String {
        val source = File(harness.storagePaths.filesDir.apply { mkdirs() }, "$name-${counter++}").apply { writeText(text) }
        return (rawFiles.importLocalFile(source.absolutePath, folder, name) as AppResult.Success).value.id
    }

    private var counter = 0

    override fun close() = harness.close()

    companion object {
        const val ALBUM = -900L
    }
}
