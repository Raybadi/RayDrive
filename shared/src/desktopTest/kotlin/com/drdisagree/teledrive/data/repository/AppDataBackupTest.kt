package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.automation.Reminders
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.crypto.WrappedKeyRepository
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.settings.SettingsChanges
import com.drdisagree.teledrive.core.telegram.DriveStanding
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.RemoteDocumentPage
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.core.transfer.MaintenanceScheduler
import com.drdisagree.teledrive.data.local.FileQueryBuilder
import com.drdisagree.teledrive.data.local.entity.AssistantChatEntity
import com.drdisagree.teledrive.data.local.entity.AssistantMemoryEntity
import com.drdisagree.teledrive.data.local.entity.AssistantTaskEntity
import com.drdisagree.teledrive.data.local.entity.FileRuleEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistItemEntity
import com.drdisagree.teledrive.data.local.entity.ReminderEntity
import com.drdisagree.teledrive.data.local.entity.SmartFolderEntity
import com.drdisagree.teledrive.data.local.entity.TagEntity
import com.drdisagree.teledrive.domain.model.AppDataRestored
import com.drdisagree.teledrive.domain.model.DriveRole
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.testing.unused
import java.io.File
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDataBackupTest {

    private val harness = SyncHarness()
    private val telegram = Channel()
    private val dao = harness.database.appDataDao()
    private val folders = mutableListOf<File>()
    private var clock = 1_000_000L

    /** One channel that several phones look at. */
    private class Channel : TelegramClient by unused() {
        val documents = mutableListOf<RemoteDocument>()
        val files = mutableMapOf<String, ByteArray>()
        private var next = 1L

        override suspend fun fetchDocuments(chatId: Long, fromMessageId: Long, limit: Int) =
            RemoteDocumentPage(documents.sortedByDescending { it.messageId }, 0)

        override suspend fun getDocument(chatId: Long, messageId: Long) = documents.firstOrNull { it.messageId == messageId }

        override fun uploadDocument(
            chatId: Long, localPath: String, fileName: String, mimeType: String, caption: String, thumbnailPath: String?
        ): Flow<TelegramUploadEvent> {
            val id = next++
            files["r$id"] = File(localPath).readBytes()
            documents += RemoteDocument(chatId, id, "r$id", "u$id", fileName, mimeType, 1, caption, id.toInt())
            return flowOf(TelegramUploadEvent.Completed(documents.last()))
        }

        override fun downloadDocument(remoteFileId: String): Flow<TelegramDownloadEvent> {
            val file = File.createTempFile("app-data", null).apply { writeBytes(files.getValue(remoteFileId)); deleteOnExit() }
            return flowOf(TelegramDownloadEvent.Completed(file.path, file.length()))
        }

        override suspend fun deleteLocalCopy(remoteFileId: String) = Unit

        override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>) {
            documents.removeAll { it.messageId in messageIds }
        }
    }

    private class Phone(val backup: AppDataBackup, val harness: SyncHarness, val reminders: MutableList<Long?>, val chats: IntArray)

    private fun phone(harness: SyncHarness): Phone {
        val home = File.createTempFile("phone", "").apply { delete(); mkdirs() }.also { folders += it }
        val paths = object : AppStoragePaths {
            override val filesDir = home
            override val cacheDir = home
            override val externalCacheDir = null
            override val externalStorageRoot = null
        }
        val planned = mutableListOf<Long?>()
        val chats = IntArray(1)
        val changes = SettingsChanges(
            harness.settings, unused(), unused(),
            object : BackupRepository by unused() {
                override suspend fun syncActiveSessionWithSelection() = Unit
            },
            unused(), object : MaintenanceScheduler by unused() {
                override fun scheduleAll(
                    backupEnabled: Boolean, backupIntervalHours: Int, wifiOnly: Boolean, chargingOnly: Boolean, instantBackup: Boolean, updateChecks: Boolean
                ) = Unit
            }, unused(), unused()
        )
        val backup = AppDataBackup(
            harness.database.appDataDao(), telegram, FakeSharing(standing), harness.driveKeys, StreamCrypto(), harness.settings, changes,
            Reminders(harness.database.automationDao(), { planned += it }), { chats[0]++ }, harness.activeChannel, paths, { "Pixel" }, { clock }
        )
        return Phone(backup, harness, planned, chats)
    }

    private var standing = DriveStanding(DriveRole.OWNER, memberCount = 1, invited = false)

    @After
    fun tearDown() {
        harness.close()
        folders.forEach { it.deleteRecursively() }
    }

    private suspend fun fill(harness: SyncHarness) {
        harness.telegram.documents = listOf(document(20, harness.caption(manifest("a", "lagu.mp3", size = 5))))
        harness.newSync().fullResync()
        val dao = harness.database.appDataDao()
        dao.addSmartFolders(listOf(SmartFolderEntity("s", "Struk", "struk", null, "belanja", 1)))
        dao.addRules(
            listOf(
                FileRuleEntity("r", TEST_CHAT, "pdf invoice", "folder", "|kerja|", true, true, 5, 1),
                FileRuleEntity("other", 999, "rahasia", null, "", true, true, 5, 1)
            )
        )
        dao.addReminders(listOf(ReminderEntity("m", "a", "Bayar", 9_000_000_000_000, 7, ReminderRepeat.YEARLY, null, 1)))
        dao.addPlaylists(listOf(PlaylistEntity("p", "Santai", 1)))
        dao.addPlaylistItems(listOf(PlaylistItemEntity("p", "a", 0)))
        dao.addTags(listOf(TagEntity("belanja", 3, 1)))
        dao.addChats(listOf(AssistantChatEntity("c", "Tanya", false, 5, "[]")))
        dao.addTasks(listOf(AssistantTaskEntity("t", "Rapikan", "Rapikan unduhan", 540, "5", true, 7, 6, "c", 1)))
        dao.addMemories(listOf(AssistantMemoryEntity(text = "Struk masuk folder Keuangan", createdAt = 1)))
        harness.settings.update { it.copy(gridSize = 5, aiFavorites = listOf("Apa yang baru?")) }
    }

    private fun content(document: RemoteDocument) =
        GZIPInputStream(telegram.files.getValue(document.remoteFileId).inputStream()).use { it.readBytes() }.decodeToString()

    @Test
    fun `another phone gets everything back`() = runBlocking {
        fill(harness)
        assertEquals(AppResult.Success(Unit), phone(harness).backup.save())
        SyncHarness().use { other ->
            val second = phone(other)
            assertTrue(second.backup.shouldOffer())
            assertFalse(second.backup.shouldOffer())
            val copy = (second.backup.copies() as AppResult.Success).value.single()
            assertFalse(copy.fromThisDevice)

            val restored = (second.backup.restore(copy.messageId, withSettings = true) as AppResult.Success).value

            assertEquals(AppDataRestored(1, 1, 1, 1, 1, 1, 1, 1), restored)
            val dao = other.database.appDataDao()
            assertEquals("belanja", dao.smartFolders().single().tag)
            val rule = dao.rules(TEST_CHAT).single()
            assertEquals("pdf invoice" to "folder", rule.condition to rule.targetFolderId)
            // Old files were filed on the first phone already.
            assertEquals(clock, rule.handledThrough)
            assertEquals(listOf("a"), run { other.telegram.documents = harness.telegram.documents; other.newSync().fullResync(); dao.playlistItems(TEST_CHAT).map { it.fileId } })
            assertEquals(ReminderRepeat.YEARLY, dao.reminders(TEST_CHAT).single().repeats)
            assertEquals(1, second.chats[0])
            assertEquals(1, second.reminders.size)
            val task = dao.tasks().single()
            assertEquals("Rapikan unduhan", task.prompt)
            assertFalse(task.enabled)
            assertEquals("Struk masuk folder Keuangan", dao.memories().single().text)
            val prefs = other.settings.preferences.first()
            assertEquals(5 to listOf("Apa yang baru?"), prefs.gridSize to prefs.aiFavorites)
        }
    }

    @Test
    fun `nothing is saved where someone else can read it`() = runBlocking {
        fill(harness)
        val before = phone(harness).backup
        assertEquals(AppResult.Success(Unit), before.save())
        assertEquals(1, (before.copies() as AppResult.Success).value.size)
        assertEquals(AppResult.Success(Unit), before.clear(TEST_CHAT))
        assertEquals(0, (before.copies() as AppResult.Success).value.size)

        listOf(
            DriveStanding(DriveRole.OWNER, memberCount = 2, invited = false),
            DriveStanding(DriveRole.OWNER, memberCount = 1, invited = true),
            DriveStanding(DriveRole.EDITOR, memberCount = 1, invited = false),
        ).forEach {
            standing = it
            val backup = phone(harness).backup
            assertEquals(AppResult.Failure(AppError.DriveIsShared), backup.save())
            assertEquals(AppResult.Success(Unit), backup.save(automatic = true))
            assertEquals(0, (backup.copies() as AppResult.Success).value.size)
        }
    }

    @Test
    fun `rules of another drive and secrets stay out`() = runBlocking {
        fill(harness)
        harness.settings.update { it.copy(appLockEnabled = true, backupFolders = setOf("/rahasia/folder")) }
        phone(harness).backup.save()

        val text = content(telegram.documents.single())
        listOf("rahasia", "appLock", "apiKey", "storageChatId").forEach { assertFalse(it, it in text) }
    }

    @Test
    fun `chats stay out when the user says so`() = runBlocking {
        fill(harness)
        harness.settings.update { it.copy(appDataChats = false) }
        phone(harness).backup.save()

        assertFalse("Tanya" in content(telegram.documents.single()))
    }

    @Test
    fun `restoring never replaces what is there`() = runBlocking {
        fill(harness)
        val phone = phone(harness)
        phone.backup.save()
        dao.addSmartFolders(listOf(SmartFolderEntity("s2", "Baru", "baru", null, null, 1)))
        harness.settings.update { it.copy(gridSize = 3) }

        val restored = phone.backup.restore(telegram.documents.single().messageId, withSettings = false)

        assertEquals(AppResult.Success(AppDataRestored()), restored)
        assertEquals(2, dao.smartFolders().size)
        assertEquals(3, harness.settings.preferences.first().gridSize)
    }

    @Test
    fun `a new copy replaces only the one this phone made`() = runBlocking {
        fill(harness)
        val first = phone(harness)
        first.backup.save()
        SyncHarness().use { other ->
            val second = phone(other)
            other.database.appDataDao().addTags(listOf(TagEntity("lain", 1, 1)))
            second.backup.save()
            dao.addTags(listOf(TagEntity("tambahan", 1, 1)))
            clock += 5_000
            first.backup.save(automatic = true)

            assertEquals(2, telegram.documents.size)
            assertEquals(1, telegram.documents.count { "tambahan" in content(it) })
            assertEquals(1, telegram.documents.count { "lain" in content(it) })
        }
    }

    @Test
    fun `an automatic run is quiet when nothing changed or nothing is there`() = runBlocking {
        val phone = phone(harness)
        phone.backup.save(automatic = true)
        assertTrue(telegram.documents.isEmpty())
        fill(harness)
        phone.backup.save(automatic = true)
        val made = telegram.documents.single()
        clock += 5_000
        phone.backup.save(automatic = true)

        assertEquals(made, telegram.documents.single())
        assertEquals(clock, phone.backup.lastSavedAt.value)
    }

    @Test
    fun `an encrypted drive never holds a readable copy`() = runBlocking {
        val keys = mutableMapOf<String, ByteArray>()
        val wrapped = object : WrappedKeyRepository {
            override fun getOrCreate(name: String, sizeBytes: Int) = keys.getOrPut(name) { ByteArray(sizeBytes) { 7 } }
            override fun wasRecreated(name: String) = false
            override fun get(name: String) = keys[name]
            override fun exists(name: String) = name in keys
            override fun store(name: String, key: ByteArray) {
                keys[name] = key
            }
        }
        SyncHarness(wrapped).use { locked ->
            fill(locked)
            locked.settings.update { it.copy(encryptFiles = true) }
            val phone = phone(locked)
            assertEquals(AppResult.Failure(AppError.KeyUnreadable), phone.backup.save())
            locked.driveKeys.createOwnKey(TEST_CHAT)
            locked.driveKeys.markOwnKey(TEST_CHAT)

            assertEquals(AppResult.Success(Unit), phone.backup.save())
            val sent = telegram.documents.single()
            assertTrue(runCatching { content(sent) }.isFailure)
            assertTrue((phone.backup.copies() as AppResult.Success).value.single().encrypted)
            assertTrue(phone.backup.restore(sent.messageId, withSettings = false) is AppResult.Success)
            keys.clear()
            assertEquals(AppResult.Failure(AppError.KeyUnreadable), phone.backup.restore(sent.messageId, withSettings = false))
        }
    }

    @Test
    fun `the copy never shows up as a file`() = runBlocking {
        fill(harness)
        phone(harness).backup.save()
        harness.telegram.documents += telegram.documents.map { it.copy(messageId = 500) }
        harness.newSync().fullResync()

        assertEquals(listOf("a"), harness.database.fileDao().idList(FileQueryBuilder.buildIds(FileQuerySpec(chatId = TEST_CHAT))))
    }

    @Test
    fun `signing out and in again keeps the copy that holds everything`() = runBlocking {
        fill(harness)
        val phone = phone(harness)
        phone.backup.save()
        harness.settings.update { it.copy(deviceId = "", appDataOffered = false) }
        harness.database.assistantChatDao().clear()
        phone.backup.save()

        assertEquals(2, telegram.documents.size)
        assertEquals(1, telegram.documents.count { "Tanya" in content(it) })
    }
}
