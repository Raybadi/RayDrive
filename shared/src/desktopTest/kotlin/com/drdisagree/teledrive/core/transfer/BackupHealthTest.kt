package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramConnectionState
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.data.repository.TEST_CHAT
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.testing.unused
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupHealthTest {

    private val harness = SyncHarness()
    private val rows = harness.database.fileDao()
    private val checks = harness.database.fileCheckDao()
    private val root = File.createTempFile("health", "").apply { delete(); mkdirs() }
    private val sent = mutableListOf<String>()
    private var state = TelegramConnectionState.READY
    private var there: (Long) -> Boolean? = { true }

    private val telegram = object : TelegramClient by harness.telegram {
        override val connectionState get() = MutableStateFlow(state)
        override suspend fun chatExists(chatId: Long): Boolean? = true
        override suspend fun messageExists(chatId: Long, messageId: Long): Boolean? = there(messageId)
    }
    private val transfers = object : TransferRepository by unused() {
        override suspend fun enqueueUpload(
            fileId: String, priority: Int
        ): AppResult<String> = AppResult.Success(fileId).also { sent += fileId }
    }
    private val health = BackupHealth(
        telegram, checks, rows, harness.database.filePartDao(),
        harness.fetcher, transfers, harness.activeChannel
    )

    @After
    fun tearDown() {
        harness.close()
        root.deleteRecursively()
    }

    private suspend fun add(id: String, message: Long, local: File? = null) = rows.upsert(
        FileEntity(
            id = id, chatId = TEST_CHAT, folderId = null, name = "$id.bin", sizeBytes = 3, mimeType = "a/b",
            category = FileCategory.OTHER, localPath = local?.absolutePath, contentHash = null, messageId = message,
            remoteFileId = "r$id", remoteUniqueId = null, backupState = BackupState.BACKED_UP, createdAt = 1,
            modifiedAt = 1, addedAt = 1
        )
    )

    @Test
    fun `a missing file goes up again when a copy is here and is reported lost otherwise`() = runBlocking {
        val copy = File(root, "b.bin").apply { writeText("abc") }
        add("a", 1)
        add("b", 2, copy)
        add("c", 3)
        there = { it == 1L }

        assertEquals(BackupHealth.Progress(3, 3, repaired = 1, lost = 1), health.check(samples = 0))
        assertEquals(listOf("b"), sent)
        assertEquals(null, rows.byId("b")!!.messageId)
        assertEquals(3L, rows.byId("c")!!.messageId)
    }

    @Test
    fun `an unreachable Telegram never makes a file look lost`() = runBlocking {
        repeat(8) { add("f$it", it + 1L) }
        there = { null }
        assertEquals(null, health.check(samples = 0))
        state = TelegramConnectionState.CONNECTING
        assertEquals(null, health.check(samples = 0))
        assertEquals(emptyList<String>(), sent)
        assertEquals(1L, rows.byId("f0")!!.messageId)
    }
}
