package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.FolderBytes
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FolderEntity
import com.drdisagree.teledrive.data.local.openMigrated
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.UserPreferences
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageAnalyzerTest {

    @Test
    fun `a folder counts everything below it`() {
        val folders = listOf(folder("a", null), folder("b", "a"), folder("c", "b"), folder("empty", null))
        val usage = StorageAnalyzer.rollUp(
            folders,
            listOf(FolderBytes("a", 1, 10), FolderBytes("c", 2, 30))
        )

        assertEquals(listOf("a" to 40L, "b" to 30L, "c" to 30L), usage.map { it.folder.id to it.totalBytes })
        assertEquals(listOf(3, 2, 2), usage.map { it.fileCount })
        assertEquals("a/b/c", usage.last().path)
    }

    @Test
    fun `folders that contain each other do not loop`() {
        val usage = StorageAnalyzer.rollUp(
            listOf(folder("a", "b"), folder("b", "a")),
            listOf(FolderBytes("a", 1, 10))
        )
        assertEquals(setOf(10L), usage.map { it.totalBytes }.toSet())
    }

    @Test
    fun `duplicates come from contents first and names second`() = withDatabase { analyzer, add ->
        add(file("old", "a.jpg", 10, hash = "h1", addedAt = 1))
        add(file("new", "renamed.jpg", 10, hash = "h1", addedAt = 2))
        add(file("samename-1", "b.jpg", 20, hash = "x", addedAt = 1))
        add(file("samename-2", "b.jpg", 20, hash = "y", addedAt = 2))
        add(file("unhashed-1", "c.jpg", 30, hash = null, addedAt = 1))
        add(file("unhashed-2", "C.jpg", 30, hash = "z", addedAt = 2))
        add(file("empty-1", "d", 0, hash = "e", addedAt = 1))
        add(file("empty-2", "e", 0, hash = "e", addedAt = 2))

        val groups = analyzer.observeDuplicates().first()

        assertEquals(2, groups.size)
        assertTrue(groups[0].exact)
        assertEquals("old", groups[0].keep.id)
        assertEquals(listOf("new"), groups[0].copies.map { it.id })
        assertFalse(groups[1].exact)
        assertEquals("unhashed-1", groups[1].keep.id)
    }

    @Test
    fun `hidden archived trashed and foreign files stay out`() = withDatabase { analyzer, add ->
        add(file("seen", "a", 10, hash = "h", addedAt = 1))
        add(file("hidden", "a", 10, hash = "h", addedAt = 1).copy(isHidden = true))
        add(file("archived", "a", 10, hash = "h", addedAt = 1).copy(isArchived = true))
        add(file("trashed", "a", 10, hash = "h", addedAt = 1).copy(trashedAt = 5))
        add(file("foreign", "a", 10, hash = "h", addedAt = 1).copy(chatId = 8))
        add(file("in-hidden-folder", "a", 10, hash = "h", addedAt = 1).copy(folderId = "secret-child"))

        assertEquals(emptyList<Any>(), analyzer.observeDuplicates().first())
        assertEquals(listOf("seen"), analyzer.observeLargest().first().map { it.id })
        assertEquals(emptyList<Any>(), analyzer.observeFolderUsage().first())
    }

    @Test
    fun `the favorite is kept over an older copy`() = withDatabase { analyzer, add ->
        add(file("old", "a", 10, hash = "h", addedAt = 1))
        add(file("loved", "a", 10, hash = "h", addedAt = 9).copy(isFavorite = true))

        assertEquals("loved", analyzer.observeDuplicates().first().single().keep.id)
    }

    private fun withDatabase(
        block: suspend (StorageAnalyzer, suspend (FileEntity) -> Unit) -> Unit
    ) = runBlocking {
        val path = File.createTempFile("analysis", ".db")
        val database = openMigrated(path)
        try {
            val folders = database.folderDao()
            folders.upsert(FolderEntity(id = "secret", chatId = 7, parentId = null, name = "secret", isHidden = true, createdAt = 1, modifiedAt = 1))
            folders.upsert(FolderEntity(id = "secret-child", chatId = 7, parentId = "secret", name = "child", createdAt = 1, modifiedAt = 1))
            val channel = ActiveChannel(FakeSettings(UserPreferences(storageChatId = 7)))
            block(StorageAnalyzer(database.fileDao(), folders, channel)) { database.fileDao().upsert(it) }
        } finally {
            database.close()
            path.delete()
        }
    }

    private fun folder(id: String, parent: String?) = DriveFolder(
        id = id, parentId = parent, name = id, isHidden = false, isArchived = false,
        isFavorite = false, trashedAt = null, createdAt = 1, modifiedAt = 1
    )

    private fun file(id: String, name: String, size: Long, hash: String?, addedAt: Long) = FileEntity(
        id = id, folderId = null, name = name, sizeBytes = size, mimeType = "image/jpeg",
        category = FileCategory.IMAGE, localPath = null, contentHash = hash, chatId = 7, messageId = 1,
        remoteFileId = "r-$id", remoteUniqueId = "u-$id", backupState = BackupState.BACKED_UP,
        createdAt = 1, modifiedAt = 1, addedAt = addedAt
    )
}
