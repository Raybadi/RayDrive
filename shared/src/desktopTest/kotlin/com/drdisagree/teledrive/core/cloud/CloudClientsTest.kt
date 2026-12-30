package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.cloud.FakeCloudServer.Reply
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudClientsTest {

    @Test
    fun `google lists folders files and exportable documents`() = runBlocking {
        FakeCloudServer { _, _ ->
            Reply(
                200,
                """{"nextPageToken":"p2","files":[
                    {"id":"1","name":"Foto","mimeType":"application/vnd.google-apps.folder"},
                    {"id":"2","name":"a.jpg","mimeType":"image/jpeg","size":"1234","modifiedTime":"2026-01-02T03:04:05Z"},
                    {"id":"3","name":"Catatan","mimeType":"application/vnd.google-apps.document","size":"9"},
                    {"id":"4","name":"Form","mimeType":"application/vnd.google-apps.form"}]}"""
            )
        }.use { server ->
            val page = google(server).list("it's", "p1")

            assertEquals("p2", page.nextPage)
            assertTrue(page.entries[0].isFolder && page.entries[0].downloadable)
            assertEquals(1234L, page.entries[1].sizeBytes)
            assertEquals("Catatan.docx", page.entries[2].name)
            assertNull(page.entries[2].sizeBytes)
            assertFalse(page.entries[3].downloadable)
            val call = server.calls.single()
            assertEquals("Bearer token", call.headers["authorization"])
            assertTrue(call.query, call.query.contains("'it\\'s' in parents"))
            assertTrue(call.query.contains("pageToken=p1"))
        }
    }

    @Test
    fun `a google upload continues from what the server kept`() = runBlocking {
        val source = payload(CHUNK * 2 + 1000)
        val received = java.io.ByteArrayOutputStream()
        var failedOnce = false
        FakeCloudServer { exchange, body ->
            val range = exchange.requestHeaders.getFirst("Content-Range")
            when {
                exchange.requestMethod == "POST" -> Reply(200, headers = mapOf("Location" to "$base/session"))
                range.startsWith("bytes */") ->
                    Reply(308, headers = mapOf("Range" to "bytes=0-${received.size() - 1}"))

                !failedOnce && received.size() > 0 -> {
                    failedOnce = true
                    received.write(body, 0, 262_144)
                    Reply(503)
                }

                else -> {
                    assertEquals(received.size().toLong(), range.substringAfter(' ').substringBefore('-').toLong())
                    received.write(body)
                    if (received.size().toLong() == source.length()) Reply(200, """{"id":"new"}""")
                    else Reply(308, headers = mapOf("Range" to "bytes=0-${received.size() - 1}"))
                }
            }
        }.use { server ->
            val seen = mutableListOf<Long>()
            assertEquals("new", google(server).upload(FileUploadSource(source), "a.bin", "x/y", null) { seen += it })
            assertArrayEquals(source.readBytes(), received.toByteArray())
            assertEquals(source.length(), seen.last())
        }
        source.delete()
        Unit
    }

    @Test
    fun `replacing a google file patches it in place`() = runBlocking {
        val source = payload(10)
        FakeCloudServer { exchange, _ ->
            if (exchange.requestMethod == "POST") Reply(200, headers = mapOf("Location" to "$base/s"))
            else Reply(200, """{"id":"old"}""")
        }.use { server ->
            assertEquals("old", google(server).upload(FileUploadSource(source), "a", "x/y", "p", replaceId = "old"))
            assertEquals("/files/old", server.calls.first().path)
            assertEquals("PATCH", server.calls.first().headers["x-http-method-override"])
        }
        source.delete()
        Unit
    }

    @Test
    fun `a download never hands the token to the redirect target`() = runBlocking {
        FakeCloudServer { exchange, _ ->
            if (exchange.requestURI.path.endsWith("/content")) {
                Reply(302, headers = mapOf("Location" to "$base/elsewhere"))
            } else {
                Reply(200, "isi file")
            }
        }.use { server ->
            assertEquals("isi file", oneDrive(server).open("7").use { it.readBytes().decodeToString() })
            assertEquals("Bearer token", server.calls[0].headers["authorization"])
            assertNull(server.calls[1].headers["authorization"])
        }
    }

    @Test
    fun `a onedrive upload sends the token only when opening the session`() = runBlocking {
        val source = payload(CHUNK + 5)
        var stored = 0L
        FakeCloudServer { exchange, body ->
            if (exchange.requestMethod == "POST") {
                Reply(200, """{"uploadUrl":"$base/session"}""")
            } else {
                stored += body.size
                if (stored == source.length()) Reply(201, """{"id":"item"}""")
                else Reply(202, """{"nextExpectedRanges":["$stored-"]}""")
            }
        }.use { server ->
            assertEquals("item", oneDrive(server).upload(FileUploadSource(source), "a:b.txt", "text/plain", "p1"))
            assertEquals("/items/p1:/a_b.txt:/createUploadSession", server.calls.first().path)
            assertTrue(server.calls.drop(1).all { it.headers["authorization"] == null })
            assertEquals(3, server.calls.size)
        }
        source.delete()
        Unit
    }

    @Test
    fun `a transfer resumes a broken download and an unfinished upload`() = runBlocking {
        val content = ByteArray(CHUNK * 2 + 777) { (it * 7).toByte() }
        val opened = mutableListOf<Long>()
        val source = StreamUploadSource(content.size.toLong()) { offset ->
            opened += offset
            /* The first connection dies after five megabytes. */
            val end = if (opened.size == 1) 5_000_000 else content.size
            java.io.ByteArrayInputStream(content, offset.toInt(), end - offset.toInt())
        }
        val received = java.io.ByteArrayOutputStream()
        var dropped = false
        FakeCloudServer { exchange, body ->
            val range = exchange.requestHeaders.getFirst("Content-Range").orEmpty()
            when {
                exchange.requestMethod == "POST" -> Reply(200, headers = mapOf("Location" to "$base/s"))
                range.startsWith("bytes */") ->
                    Reply(308, headers = mapOf("Range" to "bytes=0-${received.size() - 1}"))

                !dropped -> {
                    dropped = true
                    received.write(body, 0, 262_144)
                    Reply(500)
                }

                else -> {
                    received.write(body)
                    if (received.size() == content.size) Reply(200, """{"id":"ok"}""")
                    else Reply(308, headers = mapOf("Range" to "bytes=0-${received.size() - 1}"))
                }
            }
        }.use { server ->
            assertEquals("ok", google(server).upload(source, "a", "x/y", null))
            assertArrayEquals(content, received.toByteArray())
            assertEquals(listOf(0L, 5_000_000L), opened)
        }
    }

    @Test
    fun `a server that ignores the range is refused`() = runBlocking {
        FakeCloudServer { _, _ -> Reply(200, "whole file") }.use { server ->
            assertTrue(runCatching { google(server).open("1", offset = 4) }.exceptionOrNull() is CloudException)
            assertEquals("bytes=4-", server.calls.single().headers["range"])
        }
    }

    @Test
    fun `an empty file goes to onedrive without a session`() = runBlocking {
        val source = payload(0)
        FakeCloudServer { _, _ -> Reply(201, """{"id":"zero"}""") }.use { server ->
            assertEquals("zero", oneDrive(server).upload(FileUploadSource(source), "a.txt", "text/plain", null))
            assertEquals("PUT", server.calls.single().method)
        }
        source.delete()
        Unit
    }

    @Test
    fun `onedrive names are made acceptable`() {
        assertEquals("a_b_c", OneDriveClient.safeName("a/b\\c"))
        assertEquals("what_", OneDriveClient.safeName(" what? "))
        assertEquals("_", OneDriveClient.safeName("..."))
    }

    @Test
    fun `errors keep their meaning`() = runBlocking {
        suspend fun reasonFor(code: Int, body: String): CloudException.Reason =
            FakeCloudServer { _, _ -> Reply(code, body) }.use { server ->
                (runCatching { google(server).list(null) }.exceptionOrNull() as CloudException).reason
            }
        assertEquals(CloudException.Reason.SIGN_IN, reasonFor(401, ""))
        assertEquals(
            CloudException.Reason.STORAGE_FULL,
            reasonFor(403, """{"error":{"message":"full","errors":[{"reason":"storageQuotaExceeded"}]}}""")
        )
        assertEquals(
            CloudException.Reason.RATE_LIMITED,
            reasonFor(403, """{"error":{"message":"slow","errors":[{"reason":"userRateLimitExceeded"}]}}""")
        )
        assertEquals(
            CloudException.Reason.API_DISABLED,
            reasonFor(403, """{"error":{"message":"off","errors":[{"reason":"accessNotConfigured"}]}}""")
        )
        assertEquals(CloudException.Reason.NOT_FOUND, reasonFor(404, "<html>"))
        assertEquals(CloudException.Reason.NETWORK, reasonFor(502, ""))
    }

    private fun google(server: FakeCloudServer) =
        GoogleDriveClient(CloudEndpoints.Google.copy(api = server.base, upload = server.base)) { "token" }

    private fun oneDrive(server: FakeCloudServer) =
        OneDriveClient(CloudEndpoints.OneDrive.copy(api = server.base, upload = server.base)) { "token" }

    private fun payload(size: Int) = File.createTempFile("cloud", ".bin").apply {
        writeBytes(ByteArray(size) { (it * 31).toByte() })
    }

    private companion object {
        const val CHUNK = 10 * 1024 * 1024
    }
}
