package com.drdisagree.teledrive.data.repository

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.core.telegram.TelegramLimits
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveCopiesTest {
    private val app = DriveFixture()
    private val copied = mutableListOf<Triple<Long, String, String>>()
    private val sent = mutableListOf<Triple<Long, String, String>>()
    private var broken = false
    private val telegram = object : TelegramClient by app.harness.telegram {
        override suspend fun getLimits() = TelegramLimits.REGULAR

        override suspend fun copyDocument(
            chatId: Long, remoteFileId: String, fileName: String, mimeType: String, caption: String
        ): RemoteDocument {
            if (broken) throw TelegramException(400, "FILE_REFERENCE_EXPIRED")
            copied += Triple(chatId, remoteFileId, caption)
            return document(1, caption)
        }

        override fun uploadDocument(
            chatId: Long, localPath: String, fileName: String, mimeType: String, caption: String, thumbnailPath: String?
        ): Flow<TelegramUploadEvent> {
            sent += Triple(chatId, File(localPath).readText(), caption)
            return flowOf(TelegramUploadEvent.Completed(document(2, caption)))
        }
    }
    private val copies = DriveCopies(
        telegram, app.harness.database.fileDao(), app.harness.fetcher, app.harness.codec, app.harness.driveKeys, StreamCrypto(),
        app.channels, app.harness.storagePaths
    )

    @After
    fun tearDown() = app.close()

    private suspend fun stored(name: String, encrypted: Boolean): String {
        val id = app.local(name, text = "isi $name")
        val dao = app.harness.database.fileDao()
        dao.update(dao.byId(id)!!.copy(chatId = TEST_CHAT, messageId = 5, remoteFileId = "remote-$name", isEncrypted = encrypted, isFavorite = true, tags = "|rahasia|"))
        return id
    }

    @Test
    fun `telegram copies plain files and encrypted ones go through as plain`() = runBlocking {
        app.drive()
        val plain = stored("a.jpg", encrypted = false)
        val locked = stored("b.jpg", encrypted = true)
        val album = (copies.shareAlbum("Liburan", listOf(plain, locked)) { } as AppResult.Success).value

        assertEquals(DriveCopies.Result(2, 0), album.result)
        assertEquals("https://t.me/+abcdefgh", album.link)
        assertEquals(listOf(DriveFixture.ALBUM to "remote-a.jpg"), copied.map { it.first to it.second })
        assertEquals(listOf(DriveFixture.ALBUM to "isi b.jpg"), sent.map { it.first to it.second })
        val captions = (copied + sent).map { app.harness.codec.decode(it.third, DriveFixture.ALBUM)!! }
        assertEquals(setOf("a.jpg", "b.jpg"), captions.map { it.name }.toSet())
        // Nothing private comes along, and the copy is a file of its own.
        assertTrue(captions.all { !it.encrypted && !it.favorite && it.tags.isEmpty() && it.folderId == null })
        assertTrue(captions.none { it.fileId == plain || it.fileId == locked })
    }

    @Test
    fun `a copy that failed is counted and one failure does not stop the rest`() = runBlocking {
        app.drive()
        val remote = stored("a.jpg", encrypted = false)
        val here = app.local("baru.txt")
        broken = true
        val result = copies.copy(listOf(remote, here), DriveFixture.ALBUM) { }
        assertEquals(DriveCopies.Result(1, 1), (result as AppResult.Success).value)
    }
}
