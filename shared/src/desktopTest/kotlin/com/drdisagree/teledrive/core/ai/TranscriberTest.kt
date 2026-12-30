package com.drdisagree.teledrive.core.ai

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TranscriberTest {

    private val harness = SyncHarness()
    private val root = File.createTempFile("transcriber", "").apply { delete(); mkdirs() }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private var path = ""
    private var type = ""
    private var body = ""
    private var answer = "{}"
    private lateinit var store: AiAccountStore

    @Before
    fun setUp() {
        server.createContext("/") { exchange ->
            path = exchange.requestURI.path
            type = exchange.requestHeaders.getFirst("Content-Type")
            body = exchange.requestBody.readBytes().toString(Charsets.ISO_8859_1)
            val bytes = answer.toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        store = AiAccountStore(
            PreferenceDataStoreFactory.create { File(root, "ai.preferences_pb") },
            object : CredentialCipher {
                override fun encrypt(plaintext: ByteArray) = plaintext.reversedArray()
                override fun decrypt(blob: ByteArray) = blob.reversedArray()
            }
        )
    }

    @After
    fun tearDown() {
        server.stop(0)
        harness.close()
        root.deleteRecursively()
    }

    private fun recording(name: String = "Rapat rahasia.m4a", size: Int = 40): DriveFile {
        val file = File(root, name).apply { writeBytes(ByteArray(size) { 65 }) }
        return DriveFile(
            id = "r", folderId = null, name = name, sizeBytes = size.toLong(), mimeType = "audio/mp4", category = FileCategory.AUDIO,
            localPath = file.path, contentHash = null, chatId = null, messageId = null, remoteFileId = null, remoteUniqueId = null, isHidden = false,
            isArchived = false, isEncrypted = false, width = null, height = null, durationMs = null, trashedAt = null, backupState = BackupState.NONE, isFavorite = false, createdAt = 0, modifiedAt = 0, addedAt = 0
        )
    }

    private val transcriber by lazy { Transcriber(store, harness.fetcher) }

    @Test
    fun `a recording is sent as a form without its name`() = runBlocking {
        store.save(AiAccount(AiProvider.CUSTOM, "key", "chat", "http://127.0.0.1:${server.address.port}/v1"))
        answer = """{"text":" Halo semua. "}"""

        assertEquals("Halo semua.", transcriber.transcribe(recording()))
        assertEquals("/v1/audio/transcriptions", path)
        assertTrue(type.startsWith("multipart/form-data; boundary="))
        val boundary = type.substringAfter("boundary=")
        assertTrue(body.startsWith("--$boundary\r\n") && body.endsWith("\r\n--$boundary--\r\n"))
        assertTrue("A".repeat(40) in body)
        assertTrue("filename=\"recording.m4a\"" in body)
        assertFalse("rahasia" in body)
    }

    @Test
    fun `an account that listens is used when the chosen one cannot`() = runBlocking {
        store.save(AiAccount(AiProvider.OPENAI, "o", "gpt"))
        store.save(AiAccount(AiProvider.CLAUDE, "c", "claude"))

        assertEquals(AiProvider.OPENAI, transcriber.account()?.provider)
    }

    @Test
    fun `what cannot work is said before anything is sent`() = runBlocking {
        fun problem(file: DriveFile) =
            assertThrows(Transcriber.TranscriberException::class.java) { runBlocking { transcriber.transcribe(file) } }.problem
        store.save(AiAccount(AiProvider.CLAUDE, "c", "claude"))
        assertEquals(Transcriber.Problem.NO_LISTENER, problem(recording()))
        store.save(AiAccount(AiProvider.GEMINI, "g", "gemini"))
        assertEquals(Transcriber.Problem.TOO_LARGE, problem(recording().copy(sizeBytes = 15L shl 20)))
        assertEquals(Transcriber.Problem.WRONG_KIND, problem(recording("a.mid")))
        assertEquals("", path)
    }
}
