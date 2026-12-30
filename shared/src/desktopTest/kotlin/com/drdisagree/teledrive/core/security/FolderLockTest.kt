package com.drdisagree.teledrive.core.security

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.DriveFixture
import com.drdisagree.teledrive.data.repository.TEST_CHAT
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FolderLockTest {
    private val app = DriveFixture()

    @Before
    fun setUp() = runBlocking { app.drive() }

    @After
    fun tearDown() = app.close()

    @Test
    fun `wrong tries run out and waiting grows`() = runBlocking {
        app.locks.setPin("2468")
        app.locks.close()
        repeat(4) { assertEquals(FolderLock.Attempt.Wrong(4 - it), app.locks.tryPin("0000")) }
        assertEquals(FolderLock.Attempt.Wait(30), app.locks.tryPin("0000"))
        // Even the right one has to wait, or the wait would tell which one is right.
        assertTrue(app.locks.tryPin("2468") is FolderLock.Attempt.Wait)
        assertFalse(app.locks.open.value)
        app.now += 31_000
        assertEquals(FolderLock.Attempt.Wait(60), app.locks.tryPin("1111"))
        app.now += 61_000
        assertEquals(FolderLock.Attempt.Right, app.locks.tryPin("2468"))
        assertTrue(app.locks.open.value)
        app.locks.close()
        assertEquals(FolderLock.Attempt.Wrong(4), app.locks.tryPin("0000"))
    }

    @Test
    fun `the pin itself is nowhere on the disk`() = runBlocking {
        app.locks.setPin("13579")
        val text = File(app.harness.storagePaths.filesDir, "keys").walk().filter { it.isFile }.joinToString { it.readText() }
        assertTrue(text.isNotEmpty())
        assertFalse(text.contains("13579"))
    }

    @Test
    fun `what is locked shows up nowhere but in its own folder`() = runBlocking {
        val locked = app.folder("Pribadi")
        val deeper = app.folder("Dalam", locked)
        val secret = app.local("ktp.jpg", deeper)
        val open = app.local("kucing.jpg")
        app.files.setFilesFavorite(listOf(secret, open), true)
        app.locks.lock(locked)
        val files = app.files

        suspend fun names(spec: FileQuerySpec) = files.listFiles(spec).map { it.name }
        assertEquals(listOf("kucing.jpg"), names(FileQuerySpec()))
        assertEquals(listOf("kucing.jpg"), names(FileQuerySpec(showHidden = true, showArchived = true)))
        assertEquals(listOf("kucing.jpg"), names(FileQuerySpec(nameQuery = ".jpg", showHidden = true)))
        assertEquals(listOf("kucing.jpg"), names(FileQuerySpec(favoritesOnly = true)))
        assertEquals(emptyList<String>(), names(FileQuerySpec(underFolderId = locked, showHidden = true)))
        // The way the assistant and other apps list a folder, without having asked for the PIN.
        assertEquals(emptyList<String>(), names(FileQuerySpec(folderId = deeper, filterByFolder = true)))
        assertEquals(listOf("kucing.jpg"), files.observeRecent(10).first().map { it.name })
        assertEquals(emptyList<String>(), files.searchFolders("Dalam", showHidden = true).first().map { it.name })
        assertEquals(emptyList<String>(), files.observeFolders(locked, showHidden = false, showArchived = false).first().map { it.name })
        assertEquals(listOf("Pribadi"), files.observeFolders(null, showHidden = false, showArchived = false).first().map { it.name })
        val images = app.harness.database.fileDao().observeImages(TEST_CHAT).first().map { it.name }
        assertEquals(listOf("kucing.jpg"), images)

        // And the way the folder itself does once it was opened.
        assertEquals(listOf("ktp.jpg"), names(FileQuerySpec(folderId = deeper, filterByFolder = true, showHidden = true)))
        assertEquals(listOf("Dalam"), files.observeFolders(locked, showHidden = true, showArchived = false).first().map { it.name })
    }

    @Test
    fun `a locked folder cannot be emptied or read around its lock`() = runBlocking {
        val outer = app.folder("Luar")
        val locked = app.folder("Pribadi", outer)
        app.local("ktp.jpg", locked)
        app.locks.setPin("2468")
        app.locks.lock(locked)
        app.locks.close()

        assertEquals(emptyList<String>(), app.files.fileIdsInTree(outer))
        listOf(locked, outer).forEach {
            assertEquals(AppError.FolderLocked, (app.trash.moveFolderToTrash(it) as AppResult.Failure).error)
        }
        app.locks.unlock(locked)
        assertEquals(setOf(locked), app.locks.observeIds().first())

        app.locks.tryPin("2468")
        assertEquals(1, app.files.fileIdsInTree(outer).size)
        app.locks.unlock(locked)
        assertEquals(emptySet<String>(), app.locks.observeIds().first())
    }

    @Test
    fun `merging twins keeps the lock`() = runBlocking {
        val dao = app.harness.database.folderDao()
        val first = app.folder("Pribadi")
        dao.upsert(dao.byId(first)!!.copy(id = "aaa-twin"))
        app.locks.lock(first)
        app.locks.lock("aaa-twin").also { app.harness.database.lockedFolderDao().remove("aaa-twin") }
        app.harness.folderMerger.mergeDuplicates(TEST_CHAT)
        val left = app.files.observeFolders(null, showHidden = false, showArchived = false).first().single()
        assertTrue(left.id in app.locks.observeIds().first())
    }

    @Test
    fun `leaving the app closes and tells whoever shows a file`() = runBlocking {
        app.locks.openForOwner()
        val told = async(start = CoroutineStart.UNDISPATCHED) { app.locks.interrupted.first() }
        app.locks.onAppStopped()
        assertFalse(app.locks.open.value)
        withTimeout(1_000) { told.await() }
    }
}
