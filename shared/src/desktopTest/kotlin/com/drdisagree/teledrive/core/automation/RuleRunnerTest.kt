package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.search.SmartQueryParser
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.repository.FileRepositoryImpl
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.data.repository.TEST_CHAT
import com.drdisagree.teledrive.data.repository.TagRepositoryImpl
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileRule
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleRunnerTest {

    private val harness = SyncHarness()
    private val dao = harness.database.automationDao()
    private val rows = harness.database.fileDao()
    private var clock = 1_000_000L
    private val files = FileRepositoryImpl(
        fileDao = rows,
        folderDao = harness.database.folderDao(),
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
        mediaMetadataExtractor = unused(),
        versionKeeper = harness.fileVersions
    )
    private val rules = RuleRunner(
        dao, files, TagRepositoryImpl(harness.database.tagDao(), rows, harness.activeChannel, harness.scheduler),
        SmartQueryParser(), harness.activeChannel
    ) { clock }

    @After
    fun tearDown() = harness.close()

    private suspend fun add(id: String, name: String, at: Long) = rows.upsert(
        FileEntity(
            id = id, chatId = TEST_CHAT, folderId = null, name = name, sizeBytes = 5, mimeType = "application/pdf",
            category = FileCategory.DOCUMENT, localPath = null, contentHash = null, messageId = at, remoteFileId = null,
            remoteUniqueId = null, backupState = BackupState.NONE, createdAt = at, modifiedAt = at, addedAt = at
        )
    )

    private suspend fun run() = rules.runNew(dao.observeRules(TEST_CHAT).first().filter { it.enabled })

    @Test
    fun `new files that fit are moved and tagged, older ones and others are not`() = runBlocking {
        val folder = files.resolveImportFolder("Tagihan", null)
        add("old", "invoice lama.pdf", 100_000)
        rules.save(FileRule("", "pdf invoice", folder, listOf("Belanja"), favorite = false, enabled = true))
        add("new", "invoice baru.pdf", 2_000_000)
        add("other", "cerita.pdf", 2_000_001)
        run()

        assertEquals(folder, rows.byId("new")!!.folderId)
        assertEquals("|Belanja|", rows.byId("new")!!.tags)
        assertEquals(null, rows.byId("old")!!.folderId)
        assertEquals(null, rows.byId("other")!!.folderId)
    }

    @Test
    fun `a file moved back by hand is left alone`() = runBlocking {
        val folder = files.resolveImportFolder("Tagihan", null)
        rules.save(FileRule("", "pdf invoice", folder, emptyList(), favorite = false, enabled = true))
        add("new", "invoice.pdf", 2_000_000)
        run()
        files.moveFiles(listOf("new"), null)
        add("next", "cerita.pdf", 2_000_010)
        run()
        assertEquals(null, rows.byId("new")!!.folderId)
    }

    @Test
    fun `existing files are handled only when asked, and vague conditions match nothing`() = runBlocking {
        add("old", "invoice lama.pdf", 100_000)
        val rule = rules.save(FileRule("", "pdf invoice", null, emptyList(), favorite = true, enabled = true))
        run()
        assertEquals(false, rows.byId("old")!!.isFavorite)
        assertEquals(1, rules.applyToAll(rule.id))
        assertEquals(true, rows.byId("old")!!.isFavorite)
        assertTrue(rules.matches("  ").isEmpty())
    }
}
