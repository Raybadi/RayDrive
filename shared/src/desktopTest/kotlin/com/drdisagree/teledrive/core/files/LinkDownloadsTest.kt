package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.testing.unused
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LinkDownloadsTest {

    private fun problemOf(link: String) =
        assertThrows(LinkDownloads.LinkException::class.java) { LinkDownloads.check(link) }.problem

    @Test
    fun `a link never reaches into the home network`() {
        listOf(
            "http://example.com/a.pdf", "ftp://example.com/a.pdf", "https://127.0.0.1/a", "https://localhost/a", "https://10.0.0.2/a",
            "https://192.168.1.1/admin", "https://169.254.169.254/latest", "https://[::1]/a", "https://[fd00::1]/a", "https://0.0.0.0/", "nonsense", ""
        ).forEach { assertEquals(it, LinkDownloads.Problem.BAD_LINK, problemOf(it)) }
    }

    @Test
    fun `the name comes from the server then from the link`() {
        fun name(disposition: String?, path: String?, type: String? = null) = LinkDownloads.fileName(disposition, path, type)
        assertEquals("laporan akhir.pdf", name("attachment; filename=\"x.pdf\"; filename*=UTF-8''laporan%20akhir.pdf", "/d/9"))
        assertEquals("a b.zip", name("attachment; filename=\"a b.zip\"", "/d/9"))
        assertEquals("foto+1.jpg", name(null, "/files/foto+1.jpg"))
        assertEquals("9.pdf", name(null, "/d/9", "application/pdf"))
        assertEquals("download", name(null, "/"))
    }

    @Test
    fun `a name cannot leave its folder`() {
        assertEquals("passwd.txt", LinkDownloads.fileName("attachment; filename=\"../../etc/passwd.txt\"", null, null))
        assertEquals("b.txt", LinkDownloads.fileName(null, "/x/..%2F..%2Fb.txt", null))
    }

    private val root = File.createTempFile("links", "").apply { delete(); mkdirs() }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val asked = mutableListOf<String>()
    private val address get() = "http://127.0.0.1:${server.address.port}"

    private val links = LinkDownloads(
        GeneratedFiles(
            object : AppStoragePaths by unused() {
                override val filesDir = root
            },
            object : FileRepository by unused() {
                override suspend fun importLocalFile(localPath: String, folderId: String?, displayName: String?): AppResult<DriveFile> {
                    val file = File(localPath)
                    return AppResult.Success(
                        DriveFile(
                            id = "new", folderId = folderId, name = displayName!!, sizeBytes = file.length(), mimeType = "", category = FileCategory.OTHER,
                            localPath = localPath, contentHash = null, chatId = null, messageId = null, remoteFileId = null, remoteUniqueId = null,
                            backupState = BackupState.NONE, isHidden = false, isArchived = false, isFavorite = false, isEncrypted = false, width = null,
                            height = null, durationMs = null, trashedAt = null, createdAt = 0, modifiedAt = 0, addedAt = 0
                        )
                    )
                }
            },
            unused(),
            object : TransferRepository by unused() {
                override suspend fun enqueueUpload(fileId: String, priority: Int): AppResult<String> = AppResult.Success("t")
            }
        ),
        allow = { link ->
            asked += link
            if (link.startsWith(address)) URI(link) else LinkDownloads.check(link)
        }
    )

    private fun answer(path: String, code: Int, vararg headers: Pair<String, String>, body: ByteArray = ByteArray(0), length: Long = body.size.toLong()) {
        server.createContext(path) { exchange ->
            headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
            exchange.sendResponseHeaders(code, if (length == 0L) -1 else length)
            runCatching { exchange.responseBody.use { it.write(body) } }
            exchange.close()
        }
    }

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() {
        server.stop(0)
        root.deleteRecursively()
    }

    private fun problem(path: String) =
        assertThrows(LinkDownloads.LinkException::class.java) { runBlocking { links.fetch(address + path, null) } }.problem

    @Test
    fun `a file arrives whole after being sent on`() = runBlocking {
        val bytes = ByteArray(2_000_000) { (it % 251).toByte() }
        answer("/go", 302, "Location" to "/files/data%20baru.zip")
        answer("/files", 200, "Content-Type" to "application/zip", body = bytes)
        val seen = mutableListOf<Long>()

        val saved = links.fetch("$address/go", "folder") { seen += it.done }

        assertEquals("data baru.zip" to "folder", saved.name to saved.folderId)
        assertArrayEquals(bytes, File(saved.localPath!!).readBytes())
        assertTrue(seen.size >= 3 && seen == seen.sorted())
    }

    @Test
    fun `being sent on into the home network is refused`() {
        answer("/go", 302, "Location" to "https://192.168.1.1/admin")
        assertEquals(LinkDownloads.Problem.BAD_LINK, problem("/go"))
        assertEquals("https://192.168.1.1/admin", asked.last())
    }

    @Test
    fun `going round in circles ends`() {
        answer("/go", 302, "Location" to "/go")
        assertEquals(LinkDownloads.Problem.REFUSED, problem("/go"))
    }

    @Test
    fun `a page a refusal and half a file are not saved`() {
        answer("/page", 200, "Content-Type" to "text/html; charset=utf-8", body = "<html>".toByteArray())
        answer("/no", 403, body = "no".toByteArray())
        answer("/half", 200, "Content-Type" to "application/pdf", body = ByteArray(1000), length = 5000)
        assertEquals(LinkDownloads.Problem.WEB_PAGE, problem("/page"))
        assertEquals(LinkDownloads.Problem.REFUSED, problem("/no"))
        assertTrue(runCatching { runBlocking { links.fetch("$address/half", null) } }.isFailure)
        assertEquals(emptyList<File>(), root.walk().filter { it.isFile }.toList())
    }
}
