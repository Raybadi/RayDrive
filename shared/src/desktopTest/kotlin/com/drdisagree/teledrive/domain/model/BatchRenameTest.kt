package com.drdisagree.teledrive.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchRenameTest {

    private fun file(id: String, name: String) = DriveFile(
        id = id, folderId = null, name = name, sizeBytes = 1, mimeType = "", category = FileCategory.OTHER,
        localPath = null, contentHash = null, chatId = null, messageId = null, remoteFileId = null,
        remoteUniqueId = null, backupState = BackupState.NONE, isHidden = false, isArchived = false,
        isFavorite = false, isEncrypted = false, width = null, height = null, durationMs = null, trashedAt = null,
        createdAt = 0, modifiedAt = 0, addedAt = 0
    )

    private fun BatchRename.names(vararg names: String) =
        plan(names.mapIndexed { index, name -> file("$index", name) }) { "2026-12-29" }.values.toList()

    @Test
    fun `numbers count up and every extension stays`() {
        assertEquals(listOf("Bali 01.JPG", "Bali 02.mp4"), BatchRename("Bali {n}").names("a.JPG", "b.mp4"))
        assertEquals(listOf("x 09", "x 10"), BatchRename("x {n}", start = 9).names("one", "two"))
        assertEquals(listOf("2026-12-29 a.b.txt"), BatchRename("{tanggal} {nama}").names("a.b.txt"))
    }

    @Test
    fun `replacing text leaves names without it alone`() {
        val rename = BatchRename(find = "IMG_", replaceWith = "")
        assertEquals(listOf("1.jpg"), rename.names("IMG_1.jpg", "other.jpg"))
        assertTrue(BatchRename(find = "all").names("all.txt").isEmpty())
    }

    @Test
    fun `a pattern that names everything the same is caught`() {
        assertFalse(BatchRename("Bali").tellsApart)
        assertFalse(BatchRename("{date}").tellsApart)
        assertTrue(BatchRename("{n}").tellsApart)
    }
}
