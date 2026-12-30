package com.drdisagree.teledrive.core.documents

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.DriveFixture
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ArchiveUnpackerTest {
    private val app = DriveFixture()
    private val unpacker = ArchiveUnpacker(app.harness.fetcher, app.files, app.transfers, app.harness.storagePaths)

    @Before
    fun setUp() = runBlocking { app.drive() }

    @After
    fun tearDown() = app.close()

    private suspend fun zip(name: String, vararg entries: Pair<String, ByteArray>): DriveFile {
        val file = File(app.harness.storagePaths.filesDir.apply { mkdirs() }, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return (app.files.importLocalFile(file.absolutePath, null, name) as AppResult.Success).value
    }

    private suspend fun tree(folder: String?): Map<String, String> {
        val here = app.files.listFiles(FileQuerySpec(folderId = folder, filterByFolder = true))
            .associate { it.name to File(it.localPath!!).readText() }
        val below = app.files.observeFolders(folder, showHidden = false, showArchived = false).first()
            .flatMap { child -> tree(child.id).map { "${child.name}/${it.key}" to it.value } }
        return here + below
    }

    @Test
    fun `folders come out the way they were packed`() = runBlocking {
        val archive = zip("Laporan.zip", "a.txt" to "A".encodeToByteArray(), "sub/dalam/b.txt" to "B".encodeToByteArray(), "sub/A.txt" to "C".encodeToByteArray())
        val listing = unpacker.list(archive)
        assertEquals(3, listing.items.size)
        val progress = mutableListOf<Float>()
        val done = unpacker.unpack(archive, listing.items.map { it.name }.toSet(), null) { progress += it }
        assertEquals(ArchiveUnpacker.Unpacked("Laporan", 3, 0), (done as AppResult.Success).value)
        assertEquals(mapOf("a.txt" to "A", "sub/A.txt" to "C", "sub/dalam/b.txt" to "B"), tree(null).filterKeys { it.startsWith("Laporan/") }.mapKeys { it.key.removePrefix("Laporan/") })
        assertEquals(3, app.uploads.size)
        assertEquals(1f, progress.last(), 0.001f)
        // Nothing is left behind next to what waits for its upload.
        assertTrue(File(app.harness.storagePaths.filesDir, "imports").listFiles()!!.none { it.isDirectory })
    }

    @Test
    fun `names that point outside are left out`() = runBlocking {
        val archive = zip("jahat.zip", "../../keluar.txt" to byteArrayOf(1), "/etc/passwd" to byteArrayOf(1), "aman.txt" to byteArrayOf(65))
        val listing = unpacker.list(archive)
        assertEquals(listOf("aman.txt"), listing.items.map { it.name })
        assertEquals(2, listing.skipped)
        val done = unpacker.unpack(archive, setOf("../../keluar.txt", "aman.txt"), null) { }
        assertEquals(1, (done as AppResult.Success).value.files)
        assertFalse(File(app.harness.storagePaths.filesDir.parentFile, "keluar.txt").exists())
    }

    @Test
    fun `only what was chosen comes out and a second time gets its own folder`() = runBlocking {
        val archive = zip("Foto.zip", "a.txt" to byteArrayOf(65), "b.txt" to byteArrayOf(66))
        assertEquals("Foto", (unpacker.unpack(archive, setOf("b.txt"), null) { } as AppResult.Success).value.folder)
        assertEquals("Foto (1)", (unpacker.unpack(archive, setOf("a.txt"), null) { } as AppResult.Success).value.folder)
        assertEquals(setOf("Foto/b.txt", "Foto (1)/a.txt"), tree(null).keys.filter { '/' in it }.toSet())
    }

    @Test
    fun `an archive that swells beyond reason is stopped`() = runBlocking {
        val archive = zip("bom.zip", "nol.bin" to ByteArray(60 * 1024 * 1024))
        val careful = ArchiveUnpacker(app.harness.fetcher, app.files, app.transfers, app.harness.storagePaths, maxBytes = 8L * 1024 * 1024)
        val failure = runCatching { careful.unpack(archive, setOf("nol.bin"), null) { } }.exceptionOrNull()
        assertEquals(ArchiveUnpacker.Problem.TOO_BIG, (failure as? ArchiveUnpacker.Failure)?.problem)
        assertTrue(tree(null).keys.none { '/' in it })
    }

    @Test
    fun `something that is no archive says so`() = runBlocking {
        val file = File(app.harness.storagePaths.filesDir.apply { mkdirs() }, "palsu.zip").apply { writeText("bukan arsip") }
        val drive = (app.files.importLocalFile(file.absolutePath, null, "palsu.zip") as AppResult.Success).value
        val failure = runCatching { unpacker.list(drive) }.exceptionOrNull()
        assertEquals(ArchiveUnpacker.Problem.UNREADABLE, (failure as? ArchiveUnpacker.Failure)?.problem)
    }
}
