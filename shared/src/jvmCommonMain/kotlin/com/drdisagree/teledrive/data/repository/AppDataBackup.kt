package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.automation.Reminders
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.crypto.DriveKeys
import com.drdisagree.teledrive.core.crypto.KeyUnavailableException
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.DeviceName
import com.drdisagree.teledrive.core.settings.SettingsChanges
import com.drdisagree.teledrive.core.telegram.DriveSharing
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.data.local.dao.AppDataDao
import com.drdisagree.teledrive.data.local.entity.AssistantChatEntity
import com.drdisagree.teledrive.data.local.entity.AssistantMemoryEntity
import com.drdisagree.teledrive.data.local.entity.AssistantTaskEntity
import com.drdisagree.teledrive.data.local.entity.FileRuleEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistItemEntity
import com.drdisagree.teledrive.data.local.entity.ReminderEntity
import com.drdisagree.teledrive.data.local.entity.SmartFolderEntity
import com.drdisagree.teledrive.data.local.entity.TagEntity
import com.drdisagree.teledrive.data.remote.telegram.AppDataFile
import com.drdisagree.teledrive.domain.model.AppDataCopy
import com.drdisagree.teledrive.domain.model.AppDataRestored
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.PortableSettings
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Keeps what the user set up in the drive itself, so it comes back on another phone. Each device has
 * its own copy, so a fresh install never replaces what an older one saved.
 */
class AppDataBackup(
    private val dao: AppDataDao,
    private val telegram: TelegramClient,
    private val sharing: DriveSharing,
    private val driveKeys: DriveKeys,
    private val streamCrypto: StreamCrypto,
    private val settings: SettingsRepository,
    private val changes: SettingsChanges,
    private val reminders: Reminders,
    /** The open app keeps chats in memory and has to read them again. */
    private val onChatsRestored: () -> Unit,
    private val activeChannel: ActiveChannel,
    private val paths: AppStoragePaths,
    private val deviceName: DeviceName,
    private val now: () -> Long = System::currentTimeMillis
) {

    /**
     * The last copy this device made for each drive. Signing out gives the device a new id, so what it
     * saves after the next login never takes the place of the copy that still holds everything.
     */
    @Serializable
    private data class Done(val device: String, val messageId: Long, val savedAt: Long, val content: String)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val doneFile get() = File(paths.filesDir, "app-data-backup.json")
    private val running = Mutex()

    private val _lastSavedAt = MutableStateFlow<Long?>(null)

    /** Null when this device never saved a copy to the open drive. */
    val lastSavedAt: StateFlow<Long?> = _lastSavedAt.asStateFlow()

    fun start(scope: CoroutineScope): Job = scope.launch {
        activeChannel.observe().collectLatest { chatId ->
            _lastSavedAt.value = chatId?.let { readDone()[it]?.savedAt }
            if (chatId == null) return@collectLatest
            telegram.authState.first { it == TelegramAuthState.Ready }
            while (true) {
                delay(LOOK_EVERY)
                val last = _lastSavedAt.value ?: 0
                val prefs = settings.preferences.first()
                if (prefs.onboardingComplete && prefs.appDataBackup && now() - last >= DAY_MS) save(automatic = true)
            }
        }
    }

    /** An automatic run stays quiet when there is nothing to keep or nothing changed. */
    suspend fun save(automatic: Boolean = false): AppResult<Unit> = guarded {
        running.withLock {
            val chatId = activeChannel.id() ?: return@guarded AppResult.Failure(AppError.NotFound)
            // Chats and settings are nobody else's business, and members can read every file in a drive.
            if (sharing.standing(chatId)?.isShared != false) {
                return@guarded if (automatic) AppResult.Success(Unit) else AppResult.Failure(AppError.DriveIsShared)
            }
            val prefs = settings.preferences.first()
            val content = collect(chatId, prefs.appDataChats)
            if (automatic && content.isEmpty) return@guarded AppResult.Success(Unit)
            val hash = hash(json.encodeToString(AppDataFile.serializer(), content))
            val before = readDone()[chatId]
            if (automatic && before?.content == hash) {
                remember(chatId, before.copy(savedAt = now()))
                return@guarded AppResult.Success(Unit)
            }
            val encrypt = driveKeys.encryptsUploads(chatId)
            if (encrypt && !driveKeys.exists(chatId)) return@guarded AppResult.Failure(AppError.KeyUnreadable)
            val packed = pack(content.copy(savedAt = now(), device = deviceName.get()))
            val blob = if (encrypt) streamCrypto.encryptBytes(driveKeys.forEncryption(chatId), packed) else packed
            val sent = upload(chatId, blob, "${AppDataFile.MARKER} ${deviceId()} ${if (encrypt) LOCKED else OPEN}")
                ?: return@guarded AppResult.Failure(AppError.UnsupportedOperation("The backup did not arrive"))
            remember(chatId, Done(deviceId(), sent.messageId, now(), hash))
            before?.let { old -> runCatching { telegram.deleteMessages(chatId, listOf(old.messageId)) } }
            AppResult.Success(Unit)
        }
    }

    private suspend fun collect(chatId: Long, withChats: Boolean): AppDataFile {
        val prefs = settings.preferences.first()
        val items = dao.playlistItems(chatId).groupBy { it.playlistId }
        return AppDataFile(
            settings = PortableSettings.of(prefs),
            questions = prefs.aiFavorites,
            smartFolders = dao.smartFolders().map {
                AppDataFile.SmartFolder(it.id, it.name, it.query, it.category?.name, it.tag, it.createdAt)
            },
            rules = dao.rules(chatId).map {
                AppDataFile.Rule(it.id, it.condition, it.targetFolderId, it.tags, it.favorite, it.enabled, it.createdAt)
            },
            reminders = dao.reminders(chatId).map {
                AppDataFile.Reminder(
                    it.id, it.fileId, it.note, it.dueAt, it.daysBefore, it.repeats.name, it.notifiedFor, it.createdAt
                )
            },
            playlists = dao.playlists().map { list ->
                AppDataFile.Playlist(list.id, list.name, list.createdAt, items[list.id].orEmpty().map { it.fileId })
            },
            tags = dao.tags().map { AppDataFile.Tag(it.name, it.color, it.createdAt) },
            chats = if (!withChats) emptyList() else dao.chats().map {
                AppDataFile.Chat(it.id, it.title, it.pinned, it.updatedAt, it.items)
            },
            tasks = dao.tasks().map { AppDataFile.Task(it.id, it.title, it.prompt, it.minuteOfDay, it.days, it.createdAt) },
            memories = if (withChats) dao.memories().map { it.text } else emptyList()
        )
    }

    /** Copies in the open drive, newest first. */
    suspend fun copies(): AppResult<List<AppDataCopy>> = guarded {
        val chatId = activeChannel.id() ?: return@guarded AppResult.Failure(AppError.NotFound)
        val own = deviceId()
        AppResult.Success(find(chatId).map { document ->
            val words = document.caption.split(' ')
            AppDataCopy(
                messageId = document.messageId,
                savedAt = document.dateSeconds * 1000L,
                device = words.getOrNull(1).orEmpty(),
                fromThisDevice = words.getOrNull(1) == own,
                encrypted = words.getOrNull(2) == LOCKED
            )
        }.sortedByDescending { it.savedAt })
    }

    /** Takes every copy out of a drive, for when other people are let in. */
    suspend fun clear(chatId: Long): AppResult<Unit> = guarded {
        running.withLock {
            val copies = find(chatId)
            if (copies.isNotEmpty()) telegram.deleteMessages(chatId, copies.map { it.messageId })
            doneFile.writeText(json.encodeToString(DONE, readDone() - chatId))
            if (activeChannel.id() == chatId) _lastSavedAt.value = null
            AppResult.Success(Unit)
        }
    }

    private suspend fun find(chatId: Long): List<RemoteDocument> {
        val found = mutableListOf<RemoteDocument>()
        var from = 0L
        repeat(MAX_PAGES) {
            val page = telegram.fetchDocuments(chatId, from, PAGE)
            found += page.documents.filter(::isAppData)
            if (page.nextFromMessageId == 0L) return found
            from = page.nextFromMessageId
        }
        return found
    }

    /** Only adds what is missing; nothing on this device is replaced except settings, if wanted. */
    suspend fun restore(messageId: Long, withSettings: Boolean): AppResult<AppDataRestored> = guarded {
        val chatId = activeChannel.id() ?: return@guarded AppResult.Failure(AppError.NotFound)
        val document = telegram.getDocument(chatId, messageId)?.takeIf(::isAppData)
            ?: return@guarded AppResult.Failure(AppError.NotFound)
        val blob = download(document) ?: return@guarded AppResult.Failure(AppError.NotFound)
        val packed = if (document.caption.split(' ').getOrNull(2) == LOCKED) {
            streamCrypto.decryptBytes(driveKeys.require(chatId), blob)
        } else {
            blob
        }
        val data = unpack(packed) ?: return@guarded AppResult.Failure(AppError.UnsupportedOperation("Unreadable backup"))
        AppResult.Success(bringBack(chatId, data, withSettings))
    }

    private suspend fun bringBack(chatId: Long, data: AppDataFile, withSettings: Boolean): AppDataRestored {
        fun List<Long>.added() = count { it >= 0 }
        val known = dao.memories().map { it.text }.toSet()
        val restored = AppDataRestored(
            smartFolders = dao.addSmartFolders(data.smartFolders.map {
                SmartFolderEntity(it.id, it.name, it.query, FileCategory.entries.firstOrNull { kind -> kind.name == it.category }, it.tag, it.createdAt)
            }).added(),
            rules = dao.addRules(data.rules.map {
                // Files that are already here were filed before; only new ones are the rule's business.
                FileRuleEntity(it.id, chatId, it.condition, it.folderId, it.tags, it.favorite, it.enabled, now(), it.createdAt)
            }).added(),
            reminders = dao.addReminders(data.reminders.map {
                val repeats = ReminderRepeat.entries.firstOrNull { kind -> kind.name == it.repeats } ?: ReminderRepeat.NEVER
                ReminderEntity(it.id, it.fileId, it.note, it.dueAt, it.daysBefore, repeats, it.notifiedFor, it.createdAt)
            }).added(),
            playlists = dao.addPlaylists(data.playlists.map { PlaylistEntity(it.id, it.name, it.createdAt) }).added(),
            tags = dao.addTags(data.tags.map { TagEntity(it.name, it.color, it.createdAt) }).added(),
            chats = dao.addChats(data.chats.map { AssistantChatEntity(it.id, it.title, it.pinned, it.updatedAt, it.items) }).added(),
            // Switched off, or the old device and this one would both do them.
            tasks = dao.addTasks(data.tasks.map {
                AssistantTaskEntity(it.id, it.title, it.prompt, it.minuteOfDay, it.days, enabled = false, nextRunAt = now(), createdAt = it.createdAt)
            }).added(),
            memories = dao.addMemories((data.memories - known).map { AssistantMemoryEntity(text = it, createdAt = now()) }).added()
        )
        dao.addPlaylistItems(data.playlists.flatMap { list -> list.files.mapIndexed { at, id -> PlaylistItemEntity(list.id, id, at) } })
        changes.update { prefs ->
            val asked = prefs.copy(aiFavorites = (prefs.aiFavorites + data.questions).distinct(), appDataOffered = true)
            if (withSettings) data.settings?.applyTo(asked) ?: asked else asked
        }
        reminders.plan()
        onChatsRestored()
        return restored
    }

    /** True once on a device that has nothing of its own while the drive holds a copy. */
    suspend fun shouldOffer(): Boolean {
        if (settings.preferences.first().appDataOffered) return false
        val chatId = activeChannel.id() ?: return false
        if (!collect(chatId, withChats = true).isEmpty) {
            settings.update { it.copy(appDataOffered = true) }
            return false
        }
        val copies = (copies() as? AppResult.Success)?.value ?: return false
        settings.update { it.copy(appDataOffered = true) }
        return copies.isNotEmpty()
    }

    private suspend fun upload(chatId: Long, blob: ByteArray, caption: String): RemoteDocument? {
        var sent: RemoteDocument? = null
        val staging = File(paths.cacheDir.apply { mkdirs() }, AppDataFile.FILE_NAME)
        try {
            withContext(Dispatchers.IO) { staging.writeBytes(blob) }
            telegram.uploadDocument(chatId, staging.absolutePath, AppDataFile.FILE_NAME, "application/octet-stream", caption)
                .collect { event -> if (event is TelegramUploadEvent.Completed) sent = event.document }
        } finally {
            staging.delete()
        }
        return sent
    }

    private suspend fun download(document: RemoteDocument): ByteArray? {
        var path: String? = null
        telegram.downloadDocument(document.remoteFileId).collect { event ->
            if (event is TelegramDownloadEvent.Completed) path = event.localPath
        }
        val bytes = withContext(Dispatchers.IO) { path?.let(::File)?.takeIf { it.exists() }?.readBytes() }
        runCatching { telegram.deleteLocalCopy(document.remoteFileId) }
        return bytes
    }

    private fun pack(data: AppDataFile): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(json.encodeToString(AppDataFile.serializer(), data).encodeToByteArray()) }
        return out.toByteArray()
    }

    private fun unpack(bytes: ByteArray): AppDataFile? = try {
        val text = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }.decodeToString()
        json.decodeFromString(AppDataFile.serializer(), text).takeIf { it.app == PortableSettings.APP }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private suspend fun deviceId(): String {
        settings.preferences.first().deviceId.takeIf { it.isNotEmpty() }?.let { return it }
        settings.update { if (it.deviceId.isEmpty()) it.copy(deviceId = UUID.randomUUID().toString().take(8)) else it }
        return settings.preferences.first().deviceId
    }

    private fun hash(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())
        .joinToString("") { "%02x".format(it) }

    private suspend fun readDone(): Map<Long, Done> {
        val device = deviceId()
        return runCatching { json.decodeFromString(DONE, doneFile.readText()) }.getOrDefault(emptyMap())
            .filterValues { it.device == device }
    }

    private suspend fun remember(chatId: Long, done: Done) {
        doneFile.writeText(json.encodeToString(DONE, readDone() + (chatId to done)))
        _lastSavedAt.value = done.savedAt
    }

    private suspend inline fun <T> guarded(block: () -> AppResult<T>): AppResult<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: TelegramException) {
        AppResult.Failure(
            if (e.isRateLimit) AppError.RateLimited(e.retryAfterSeconds ?: 0) else AppError.TelegramError(e.code, e.message)
        )
    } catch (_: KeyUnavailableException) {
        AppResult.Failure(AppError.KeyUnreadable)
    } catch (_: GeneralSecurityException) {
        AppResult.Failure(AppError.KeyUnreadable)
    } catch (e: Exception) {
        SafeLog.w(TAG, "App data could not be backed up or restored", e)
        AppResult.Failure(AppError.Unknown(e.message))
    }

    companion object {
        private const val TAG = "AppDataBackup"
        private const val LOCKED = "locked"
        private const val OPEN = "open"
        private const val DAY_MS = 24 * 60 * 60_000L
        private const val PAGE = 100
        private const val MAX_PAGES = 200
        private val LOOK_EVERY = 5.minutes
        private val DONE = MapSerializer(Long.serializer(), Done.serializer())

        fun isAppData(document: RemoteDocument): Boolean =
            document.fileName == AppDataFile.FILE_NAME || document.caption.startsWith(AppDataFile.MARKER)
    }
}
