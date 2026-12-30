package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.domain.model.BackupState
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileVersionsTest {

    private val harness = SyncHarness()
    private val telegram = harness.telegram
    private val files = harness.database.fileDao()
    private val versionRows = harness.database.fileVersionDao()
    private val versions = harness.fileVersions
    private val sync = harness.newSync()

    @After
    fun tearDown() = harness.close()

    private suspend fun stored(): FileEntity {
        telegram.documents = listOf(document(20, harness.caption(report("old"))))
        sync.fullResync()
        return files.byId("r1")!!
    }

    private fun report(hash: String) = manifest("r1", "report.pdf", size = 8).copy(contentHash = hash)

    /** Replaces the content and lands the upload as message 30. */
    private suspend fun replaced(): File {
        stored()
        val local = File.createTempFile("report", ".pdf").apply { writeText("new text"); deleteOnExit() }
        assertTrue(versions.replaceContent("r1", local.absolutePath) is AppResult.Success)
        files.setRemoteMapping("r1", TEST_CHAT, 30, "remote-30", "unique-30", BackupState.BACKED_UP, false)
        files.setContentHash("r1", "new")
        telegram.documents = listOf(
            document(30, harness.caption(report("new"))),
            document(20, telegram.editedCaptions.getValue(20))
        )
        return local
    }

    @Test
    fun `replacing the content keeps the old message as a version`() = runBlocking {
        val local = replaced()

        val kept = versions.versions("r1").single()
        assertEquals(20L, kept.messageId)
        assertTrue(telegram.deletedMessages.isEmpty())
        assertTrue(telegram.editedCaptions.getValue(20).startsWith(FileVersions.MARKER))
        assertEquals(local.absolutePath, files.byId("r1")!!.localPath)
    }

    @Test
    fun `a sync never lists a version as a file`() = runBlocking {
        replaced()

        sync.fullResync()

        assertEquals(1, files.fileCount(TEST_CHAT))
        assertEquals(30L, files.byId("r1")!!.messageId)
        assertEquals(20L, versions.versions("r1").single().messageId)
    }

    @Test
    fun `another device learns the history from the channel`() = runBlocking {
        replaced()
        files.deleteByIds(listOf("r1"))
        versionRows.deleteInChat(TEST_CHAT)

        sync.fullResync()

        assertEquals(1, files.fileCount(TEST_CHAT))
        assertEquals(30L, files.byId("r1")!!.messageId)
        assertEquals(20L, versions.versions("r1").single().messageId)
    }

    @Test
    fun `restoring swaps the messages without losing either`() = runBlocking {
        replaced()

        assertTrue(versions.restore("r1", 20) is AppResult.Success)

        val row = files.byId("r1")!!
        assertEquals(20L, row.messageId)
        assertEquals("old", row.contentHash)
        assertNull(row.localPath)
        assertEquals(30L, versions.versions("r1").single().messageId)
        assertTrue(telegram.deletedMessages.isEmpty())

        telegram.documents = listOf(
            document(30, telegram.editedCaptions.getValue(30)),
            document(20, telegram.editedCaptions.getValue(20))
        )
        sync.fullResync()
        assertEquals(20L, files.byId("r1")!!.messageId)
        assertEquals(30L, versions.versions("r1").single().messageId)
    }

    @Test
    fun `a restore made on another device is followed`() = runBlocking {
        replaced()
        sync.fullResync()
        val versionCaption = telegram.editedCaptions.getValue(20)

        telegram.documents = listOf(
            document(30, versionCaption),
            document(20, harness.caption(report("old")))
        )
        sync.applyRemoteChanges(TEST_CHAT, setOf(20, 30), emptySet())

        assertEquals(20L, files.byId("r1")!!.messageId)
        assertEquals(30L, versions.versions("r1").single().messageId)
    }

    @Test
    fun `restoring the oldest of a full history does not drop it`() = runBlocking {
        stored()
        repeat(10) { index ->
            val local = File.createTempFile("report", ".pdf").apply { writeText("v$index"); deleteOnExit() }
            files.byId("r1")!!.let { files.update(it.copy(modifiedAt = index + 1L)) }
            versions.replaceContent("r1", local.absolutePath)
            val id = 30L + index
            files.setRemoteMapping("r1", TEST_CHAT, id, "remote-$id", "unique-$id", BackupState.BACKED_UP, false)
        }
        assertEquals(10, versions.versions("r1").size)

        assertTrue(versions.restore("r1", 20) is AppResult.Success)

        assertEquals(20L, files.byId("r1")!!.messageId)
        assertEquals(10, versions.versions("r1").size)
        assertTrue(20L !in telegram.deletedMessages)
    }

    @Test
    fun `content that is not uploaded yet cannot be swapped away`() = runBlocking {
        stored()
        val local = File.createTempFile("report", ".pdf").apply { writeText("new"); deleteOnExit() }
        versions.replaceContent("r1", local.absolutePath)

        assertTrue(versions.restore("r1", 20) is AppResult.Failure)
        assertEquals(local.absolutePath, files.byId("r1")!!.localPath)
        assertEquals(1, versions.versions("r1").size)
    }

    @Test
    fun `a version deleted from the channel leaves the history`() = runBlocking {
        replaced()
        telegram.documents = telegram.documents.filter { it.messageId != 20L }

        sync.applyRemoteChanges(TEST_CHAT, emptySet(), setOf(20))

        assertTrue(versions.versions("r1").isEmpty())
        assertEquals(30L, files.byId("r1")!!.messageId)
    }
}
