package com.drdisagree.teledrive.data.repository

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.Activity
import com.drdisagree.teledrive.domain.model.ActivityKind
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ActivityLogTest {
    private val app = DriveFixture()

    @Before
    fun setUp() = runBlocking { app.drive() }

    @After
    fun tearDown() = app.close()

    private suspend fun latest() = app.log.observe().first().first()

    @Test
    fun `renames and moves go back to what was before`() = runBlocking {
        val a = app.folder("A")
        val b = app.folder("B")
        val one = app.local("satu.txt", a)
        val two = app.local("dua.txt", null)

        app.files.renameFile(one, "uno.txt")
        assertEquals(ActivityKind.RENAMED to "satu.txt", latest().let { it.kind to it.detail })
        app.log.undo(latest().id)
        assertEquals("satu.txt", app.files.getFile(one)!!.name)

        app.files.moveFiles(listOf(one, two), b)
        val move = latest()
        assertEquals(listOf(ActivityKind.MOVED, 2, "B"), listOf(move.kind, move.count, move.detail))
        app.log.undo(move.id)
        assertEquals(a, app.files.getFile(one)!!.folderId)
        assertNull(app.files.getFile(two)!!.folderId)
        assertTrue(app.log.observe().first().first { it.id == move.id }.undone)
        // Undoing is not an activity of its own, and a second try changes nothing.
        assertEquals(2, app.log.observe().first().size)
    }

    @Test
    fun `the trash gives back files and folders`() = runBlocking {
        val folder = app.folder("Proyek")
        val inside = app.local("isi.txt", folder)
        app.trash.moveFolderToTrash(folder)
        assertTrue(app.files.getFile(inside)!!.isTrashed)
        assertTrue(app.log.undo(latest().id) is AppResult.Success)
        assertFalse(app.files.getFile(inside)!!.isTrashed)
        assertEquals(folder, app.files.getFile(inside)!!.folderId)
    }

    @Test
    fun `only tags that were new are taken off again`() = runBlocking {
        val one = app.local("a.txt")
        val two = app.local("b.txt")
        app.tags.addToFiles(listOf(one), listOf("kerja"))
        app.tags.addToFiles(listOf(one, two), listOf("kerja"))
        assertEquals(1, latest().count)
        app.log.undo(latest().id)
        assertEquals(listOf("kerja"), app.files.getFile(one)!!.tags)
        assertEquals(emptyList<String>(), app.files.getFile(two)!!.tags)
    }

    @Test
    fun `many added files are one line and deleting for good cannot be undone`() = runBlocking {
        repeat(5) {
            val source = File.createTempFile("tambah$it", ".txt").apply { writeText("isi $it") }
            app.files.importLocalFile(source.absolutePath, null, null)
        }
        val added = app.log.observe().first().single()
        assertEquals(5, added.count)
        assertFalse(added.canUndo)
        val file = app.local("x.txt")
        app.trash.deleteFilesPermanently(listOf(file))
        assertFalse(latest().canUndo)
    }

    @Test
    fun `moving back into a folder that is gone says so`() = runBlocking {
        val a = app.folder("A")
        val file = app.local("a.txt", a)
        app.files.moveFiles(listOf(file), null)
        val move = latest()
        app.trash.moveFolderToTrash(a)
        assertTrue(app.log.undo(move.id) is AppResult.Failure)
        assertTrue(app.log.observe().first().first { it.id == move.id }.canUndo)
    }

    @Test
    fun `hidden names and names from locked folders are not written down`() = runBlocking {
        val folder = app.folder("Rahasia")
        val file = app.local("surat.txt", folder)
        val loose = app.local("lepas.txt")
        app.locks.lock(folder)
        app.files.renameFile(file, "surat2.txt")
        app.files.setFilesHidden(listOf(loose), true)
        assertEquals(emptyList<Activity>(), app.log.observe().first())
    }

    @Test
    fun `files with a date go to the trash and can be kept`() = runBlocking {
        val due = app.local("sementara.txt")
        val kept = app.local("simpan.txt")
        val later = app.local("nanti.txt")
        val temporary = TemporaryFiles(
            app.harness.database.fileExpiryDao(), app.harness.database.fileDao(), app.guardedTrash, app.log, app.harness.activeChannel
        ) { app.now }
        temporary.set(listOf(due, kept), app.now + 1_000)
        temporary.set(listOf(later), app.now + 100_000)
        temporary.keep(listOf(kept))
        assertEquals(0, temporary.sweep())
        assertEquals(listOf("sementara.txt", "nanti.txt"), temporary.observe().first().map { it.file.name })

        app.now += 2_000
        assertEquals(1, temporary.sweep())
        assertTrue(app.files.getFile(due)!!.isTrashed)
        assertFalse(app.files.getFile(kept)!!.isTrashed)
        assertEquals(ActivityKind.EXPIRED, latest().kind)

        // Whoever brings it back wants it, so it must not vanish again at the next look.
        app.log.undo(latest().id)
        assertEquals(0, temporary.sweep())
        assertFalse(app.files.getFile(due)!!.isTrashed)
    }
}
