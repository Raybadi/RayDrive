package com.drdisagree.teledrive.core.sync

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.files.Hashing
import com.drdisagree.teledrive.data.repository.DriveFixture
import com.drdisagree.teledrive.data.repository.TEST_CHAT
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.SyncProblem
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderSyncTest {

    private val drive = DriveFixture()
    private val root = Files.createTempDirectory("sync").toFile()
    private val dao = drive.harness.database.syncPairDao()
    private val rows = drive.harness.database.fileDao()
    private val inTelegram = HashMap<String, ByteArray>()
    private var folder = ""

    private val sync = FolderSync(
        dao, drive.harness.database.folderDao(), rows, drive.files, drive.harness.fileVersions,
        GeneratedFiles(drive.harness.storagePaths, drive.files, drive.harness.fileVersions, drive.transfers),
        drive.trash, drive.access, drive.harness.activeChannel, drive.harness.settings, { "Laptop" }
    ) { file, use ->
        val bytes = inTelegram[file.id]
        if (bytes != null) {
            val copy = File.createTempFile("fetched", null).apply { writeBytes(bytes) }
            use(copy)
            copy.delete()
        }
        bytes != null
    }

    private fun check(body: suspend () -> Unit) = runBlocking {
        drive.drive()
        folder = drive.folder("Kerja")
        body()
    }

    @After
    fun close() {
        root.deleteRecursively()
        drive.close()
    }

    /** Files count as finished once they are a few seconds old. */
    private fun write(path: String, text: String) = File(root, path).apply {
        parentFile.mkdirs()
        writeText(text)
        setLastModified(System.currentTimeMillis() - 60_000 - text.length * 1000)
    }

    /** What the queue does later: the content is in Telegram and its hash is known. */
    private suspend fun upload() {
        rows.filesInFolder(folder, TEST_CHAT).plus(subfolders().flatMap { rows.filesInFolder(it, TEST_CHAT) })
            .filter { it.messageId == null }.forEach { row ->
                val content = File(row.localPath!!).readBytes()
                inTelegram[row.id] = content
                rows.upsert(
                    row.copy(
                        messageId = nextMessage++, remoteFileId = "r${row.id}", backupState = BackupState.BACKED_UP,
                        contentHash = Hashing.sha256(content.inputStream()), localPath = null, sizeBytes = content.size.toLong()
                    )
                )
            }
    }

    private var nextMessage = 5000L

    private suspend fun subfolders() = drive.harness.database.folderDao().allFolders(TEST_CHAT).map { it.id }.filter { it != folder }

    private suspend fun names(id: String = folder) =
        rows.filesInFolder(id, TEST_CHAT).filter { it.trashedAt == null }.map { it.name }.sorted()

    private fun here() = root.walkTopDown().filter { it.isFile && SyncFolder.TRASH !in it.path }
        .map { it.relativeTo(root).invariantSeparatorsPath }.sorted().toList()

    private suspend fun pair() = dao.observeAll().first().single()

    private suspend fun go() {
        sync.run(pair().id)
        upload()
    }

    private suspend fun edit(name: String, text: String) {
        val row = rows.filesInFolder(folder, TEST_CHAT).single { it.name == name }
        inTelegram[row.id] = text.encodeToByteArray()
        rows.upsert(row.copy(contentHash = Hashing.sha256(text.byteInputStream()), sizeBytes = text.length.toLong(), messageId = nextMessage++))
    }

    private suspend fun drivewise(name: String, text: String) {
        drive.local(name, folder, text)
        upload()
    }

    @Test
    fun `both sides end up with everything`() = check {
        write("a.txt", "from here")
        write("Sub/b.txt", "deeper")
        drivewise("c.txt", "from the drive")
        assertNull(sync.add(root.path, folder))
        go()
        assertEquals(listOf("Sub/b.txt", "a.txt", "c.txt"), here())
        assertEquals("from the drive", File(root, "c.txt").readText())
        assertEquals(listOf("a.txt", "c.txt"), names())
        assertEquals(listOf("b.txt"), names(subfolders().single()))
        val uploads = drive.uploads.size
        go()
        assertEquals("nothing left to do", uploads, drive.uploads.size)
        assertNull(pair().problem)
    }

    @Test
    fun `changes travel both ways and keep the old version`() = check {
        write("a.txt", "one")
        drivewise("b.txt", "two")
        sync.add(root.path, folder)
        go()
        write("a.txt", "one, edited here")
        edit("b.txt", "two, edited there")
        go()
        assertEquals("two, edited there", File(root, "b.txt").readText())
        val a = rows.filesInFolder(folder, TEST_CHAT).single { it.name == "a.txt" }
        assertEquals("one, edited here", inTelegram[a.id]!!.decodeToString())
        assertEquals(1, drive.harness.fileVersions.versions(a.id).size)
        assertTrue(File(root, SyncFolder.TRASH).walkTopDown().any { it.name == "b.txt" && it.readText() == "two" })
    }

    @Test
    fun `changed on both sides keeps both`() = check {
        write("a.txt", "one")
        sync.add(root.path, folder)
        go()
        write("a.txt", "mine")
        edit("a.txt", "theirs")
        go()
        assertEquals(listOf("a (Laptop).txt", "a.txt"), here())
        assertEquals("mine", File(root, "a (Laptop).txt").readText())
        assertEquals("theirs", File(root, "a.txt").readText())
        assertEquals(listOf("a (Laptop).txt", "a.txt"), names())
    }

    @Test
    fun `removing one file goes to the trash on the other side`() = check {
        repeat(3) { write("$it.txt", "text $it") }
        sync.add(root.path, folder)
        go()
        File(root, "0.txt").delete()
        drive.trash.moveFilesToTrash(listOf(rows.filesInFolder(folder, TEST_CHAT).single { it.name == "1.txt" }.id))
        go()
        assertEquals(listOf("2.txt"), here())
        assertEquals(listOf("2.txt"), names())
        assertTrue(File(root, SyncFolder.TRASH).walkTopDown().any { it.name == "1.txt" })
        assertEquals(2, drive.trash.observeTrash().first().size)
    }

    @Test
    fun `an emptied folder asks first and can be filled again`() = check {
        repeat(12) { write("$it.txt", "text $it") }
        sync.add(root.path, folder)
        go()
        root.listFiles()!!.forEach { it.deleteRecursively() }
        go()
        assertEquals(12, pair().heldDrive)
        assertEquals(12, names().size)
        sync.answer(pair().id, remove = false)
        assertEquals(12, here().size)
        assertEquals(0, pair().heldDrive)

        root.listFiles()!!.forEach { it.deleteRecursively() }
        go()
        sync.answer(pair().id, remove = true)
        assertEquals(emptyList<String>(), names())
        assertEquals(0, pair().heldDrive)
    }

    @Test
    fun `a disk that is not there removes nothing`() = check {
        write("a.txt", "one")
        sync.add(root.path, folder)
        go()
        root.deleteRecursively()
        go()
        assertEquals(SyncProblem.LOCAL_FOLDER_GONE.name, pair().problem)
        assertEquals(listOf("a.txt"), names())
    }

    @Test
    fun `renaming is followed instead of copied again`() = check {
        write("a.txt", "one")
        write("b.txt", "two two")
        sync.add(root.path, folder)
        go()
        val uploads = drive.uploads.size
        File(root, "New").mkdir()
        File(root, "a.txt").renameTo(File(root, "New/renamed.txt"))
        drive.files.renameFile(rows.filesInFolder(folder, TEST_CHAT).single { it.name == "b.txt" }.id, "c.txt")
        go()
        assertEquals(listOf("New/renamed.txt", "c.txt"), here())
        assertEquals(listOf("c.txt"), names())
        assertEquals(listOf("renamed.txt"), names(subfolders().single()))
        assertEquals(uploads, drive.uploads.size)
        assertTrue(drive.trash.observeTrash().first().isEmpty())
    }

    @Test
    fun `files that only exist for a moment are left out`() = check {
        write("a.docx", "text")
        write("~\$a.docx", "lock")
        write(".hidden", "x")
        write("video.mp4.part", "x")
        write("Thumbs.db", "x")
        File(root, "fresh.txt").writeText("still being written")
        sync.add(root.path, folder)
        go()
        assertEquals(listOf("a.docx"), names())
    }

    @Test
    fun `folders in each other cannot both be synced`() = check {
        File(root, "Sub").mkdir()
        val other = drive.folder("Lain")
        assertNull(sync.add(root.path, folder))
        assertEquals(FolderSync.AddProblem.OVERLAPS, sync.add(File(root, "Sub").path, other))
        val elsewhere = Files.createTempDirectory("other").toFile()
        assertEquals(FolderSync.AddProblem.OVERLAPS, sync.add(elsewhere.path, drive.folder("Dalam", folder)))
        assertEquals(FolderSync.AddProblem.NOT_A_FOLDER, sync.add(File(root, "nothing").path, other))
        assertNull(sync.add(elsewhere.path, other))
        elsewhere.delete()
    }

    @Test
    fun `names from the drive cannot lead out of the folder`() {
        assertTrue(runCatching { SyncFolder(root).file("../out.txt") }.isFailure)
    }
}
