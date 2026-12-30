package com.drdisagree.teledrive.core.lan

import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.data.repository.DriveFixture
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.testing.unused
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WifiShareTest {
    private val app = DriveFixture()
    private val generated = GeneratedFiles(app.harness.storagePaths, app.files, unused(), app.transfers)
    private var network: InetAddress? = InetAddress.getByName("127.0.0.1")
    private val share = WifiShare(MediaSourceFactory(app.harness.telegram, StreamCrypto(), app.harness.driveKeys, app.harness.database.filePartDao()), generated, app.harness.storagePaths) { network }
    private val words = SharePage.Words("id", "Berkas", "Unduh", "Kosong", "Kirim", "Pilih", "Mengirim", "Diterima", "Gagal")

    @Before
    fun setUp() = runBlocking { app.drive() }

    @After
    fun tearDown() {
        share.stop()
        app.close()
    }

    private fun open(url: String) = URI(url).toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection

    private suspend fun offer(vararg names: String) = app.files.getFiles(names.map { app.local(it, text = "isi dari $it") })

    @Test
    fun `the page offers files and hands them out`() = runBlocking {
        share.start(offer("<b>laporan & \"rapat\".html"), null, uploads = false, words)
        val url = share.state.value.url!!
        val page = open(url)
        val html = page.inputStream.bufferedReader().readText()
        assertFalse(html.contains("<b>laporan &"))
        assertTrue(html.contains("&lt;b&gt;laporan &amp; &quot;rapat&quot;.html"))
        assertFalse(html.contains("type=\"file\""))
        assertTrue(page.getHeaderField("Content-Security-Policy").startsWith("default-src 'none'"))

        val link = Regex("href=\"([^\"]+)\"").find(html)!!.groupValues[1]
        val file = open(url + link)
        assertEquals("isi dari <b>laporan & \"rapat\".html", file.inputStream.bufferedReader().readText())
        assertEquals("application/octet-stream", file.contentType)
        assertTrue(file.getHeaderField("Content-Disposition").startsWith("attachment"))

        val rest = open(url + link).apply { setRequestProperty("Range", "bytes=4-") }
        assertEquals(206, rest.responseCode)
        assertTrue(rest.inputStream.bufferedReader().readText().startsWith("dari "))
        withTimeout(2_000) { share.state.first { it.sent == 2 } }
        assertTrue(share.state.value.connected)
    }

    @Test
    fun `without the secret word nobody learns anything`() = runBlocking {
        share.start(offer("a.txt"), null, uploads = true, words)
        val url = share.state.value.url!!
        val base = url.removeSuffix("/").substringBeforeLast('/')
        listOf("$base/", "$base/0123456789abcdef0123456789abcdef/", "$base/x/f/0/a.txt", url + "f/7/a.txt", url + "f/-1/a.txt", url + "../..").forEach {
            assertEquals(it, 404, open(it).responseCode)
        }
        assertFalse(share.state.value.connected && share.state.value.sent > 0)
    }

    @Test
    fun `files arrive only while receiving is on, and cannot choose their place`() = runBlocking {
        share.start(emptyList(), app.folder("Kiriman"), uploads = true, words)
        val url = share.state.value.url!!
        fun push(name: String, body: String) = open(url + "up/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20")).run {
            requestMethod = "POST"
            doOutput = true
            outputStream.use { it.write(body.encodeToByteArray()) }
            responseCode
        }
        assertEquals(200, push("foto liburan.txt", "halo"))
        assertEquals(200, push("../../../etc/jahat.txt", "x"))
        val saved = app.files.listFiles(FileQuerySpec()).associate { it.name to File(it.localPath!!).readText() }
        assertEquals(mapOf("foto liburan.txt" to "halo", "jahat.txt" to "x"), saved)
        assertEquals(listOf("foto liburan.txt", "jahat.txt"), share.state.value.received)
        assertEquals(2, app.uploads.size)

        share.takeFiles(false)
        assertEquals(url, share.state.value.url)
        val closed = open(url + "up/a.txt").apply {
            requestMethod = "POST"
            doOutput = true
            outputStream.use { it.write(1) }
        }
        assertEquals(404, closed.responseCode)
        assertEquals(2, app.files.listFiles(FileQuerySpec()).size)
    }

    @Test
    fun `stopping ends it and no network says so`() = runBlocking {
        share.start(offer("a.txt"), null, uploads = false, words)
        val url = share.state.value.url!!
        share.stop()
        assertTrue(runCatching { open(url).responseCode }.isFailure)
        // The thread that waits for visitors may still let one in while the address is closing.
        repeat(300) {
            share.start(emptyList(), null, uploads = true, words)
            val last = share.state.value.url!!
            share.stop()
            assertTrue(runCatching { open(last).responseCode }.isFailure)
        }
        network = null
        share.start(emptyList(), null, uploads = true, words)
        assertTrue(share.state.value.noNetwork && share.state.value.url == null)
    }
}
