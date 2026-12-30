package com.drdisagree.teledrive.core.lan

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileNameUtils
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.media.MediaByteSource
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.domain.model.DriveFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.Volatile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/**
 * Hands files to any device in the same network, and takes some from it, with nothing but a browser on
 * the other side. The address holds a random word, and it all ends when the user closes it.
 */
class WifiShare(
    private val sources: MediaSourceFactory,
    private val generated: GeneratedFiles,
    private val paths: AppStoragePaths,
    private val address: () -> InetAddress? = HomeNetwork::address
) {

    data class State(
        /** Null while nothing is shared. */
        val url: String? = null,
        val noNetwork: Boolean = false,
        val connected: Boolean = false,
        val received: List<String> = emptyList(),
        val sent: Int = 0
    )

    private class Session(
        val token: String,
        val files: List<DriveFile>,
        val folderId: String?,
        @Volatile var uploads: Boolean,
        val page: SharePage,
        val socket: ServerSocket
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var session: Session? = null
    private val pool = Executors.newCachedThreadPool { task -> Thread(task, "wifi-share").apply { isDaemon = true } }
    private val open = ConcurrentHashMap.newKeySet<Socket>()

    /** [uploads] lets the other device send files here, into [folderId]. */
    @Synchronized
    fun start(files: List<DriveFile>, folderId: String?, uploads: Boolean, words: SharePage.Words) {
        stop()
        val host = address()
        if (host == null) {
            _state.value = State(noNetwork = true)
            return
        }
        val socket = ServerSocket(0, BACKLOG, host)
        val random = SecureRandom()
        val token = String(CharArray(TOKEN_LENGTH) { TOKEN_LETTERS[random.nextInt(TOKEN_LETTERS.length)] })
        val now = Session(token, files, folderId, uploads, SharePage(words), socket)
        session = now
        _state.value = State(url = "http://${host.hostAddress}:${socket.localPort}/$token/")
        pool.execute { accept(now) }
    }

    /** Changes whether files are taken while the address stays the same, so nobody has to scan again. */
    fun takeFiles(allowed: Boolean) {
        session?.uploads = allowed
    }

    @Synchronized
    fun stop() {
        val ended = session ?: return Unit.also { _state.value = State() }
        session = null
        runCatching { ended.socket.close() }
        open.forEach { runCatching { it.close() } }
        _state.value = State()
    }

    private fun accept(now: Session) {
        while (!now.socket.isClosed) {
            val client = runCatching { now.socket.accept() }.getOrNull() ?: break
            if (session !== now || open.size >= MAX_CONNECTIONS) {
                runCatching { client.close() }
                continue
            }
            open += client
            pool.execute {
                try {
                    client.use { serve(it, now) }
                } catch (e: IOException) {
                    SafeLog.d(TAG, "connection ended: ${e.message}")
                } catch (e: Exception) {
                    SafeLog.w(TAG, "A request could not be answered", e)
                } finally {
                    open -= client
                }
            }
        }
    }

    private class Request(val method: String, val path: String, val headers: Map<String, String>)

    private fun serve(client: Socket, now: Session) {
        client.soTimeout = READ_TIMEOUT_MS
        val input = client.getInputStream().buffered()
        val output = client.getOutputStream().buffered()
        val request = read(input) ?: return
        val parts = request.path.substringBefore('?').removePrefix("/").split('/').map { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }
        if (session !== now || !MessageDigest.isEqual(parts.first().encodeToByteArray(), now.token.encodeToByteArray())) {
            return refuse(output, "404 Not Found")
        }
        _state.update { it.copy(connected = true) }
        val reading = request.method == "GET" || request.method == "HEAD"
        when {
            reading && parts.size == 2 && parts[1].isEmpty() -> page(output, now, request.method == "HEAD")
            reading && parts.size == 4 && parts[1] == "f" -> {
                val file = parts[2].toIntOrNull()?.let(now.files::getOrNull) ?: return refuse(output, "404 Not Found")
                send(output, file, request)
            }
            request.method == "POST" && parts.size == 3 && parts[1] == "up" && now.uploads ->
                receive(input, output, parts[2], request, now)
            else -> refuse(output, "404 Not Found")
        }
    }

    private fun page(output: OutputStream, now: Session, headOnly: Boolean) {
        val offers = now.files.mapIndexed { index, file ->
            SharePage.Offer(file.name, sizeText(file.sizeBytes), "f/$index/${file.name.encoded()}")
        }
        val bytes = now.page.html(offers, now.uploads).encodeToByteArray()
        head(
            output, "200 OK",
            "Content-Type" to "text/html; charset=utf-8",
            "Content-Length" to bytes.size.toString(),
            "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'"
        )
        if (!headOnly) output.write(bytes)
        output.flush()
    }

    private fun send(output: OutputStream, file: DriveFile, request: Request) = runBlocking {
        val local = file.localPath?.let(::File)?.takeIf { it.isFile && it.canRead() }
        val source = (if (local != null) LocalBytes(local) else sources.sourceFor(file)) ?: return@runBlocking refuse(output, "404 Not Found")
        source.use {
            val size = it.size()
            val from = startOf(request.headers["range"], size)
            if (from == null) {
                head(output, "416 Range Not Satisfiable", "Content-Range" to "bytes */$size", "Content-Length" to "0")
                return@use output.flush()
            }
            val partial = request.headers["range"] != null
            head(
                output, if (partial) "206 Partial Content" else "200 OK",
                // Never the real type, so a page someone stored is saved rather than opened here.
                "Content-Type" to "application/octet-stream",
                "Content-Disposition" to "attachment; filename*=UTF-8''${file.name.encoded()}",
                "Accept-Ranges" to "bytes",
                "Content-Length" to (size - from).toString(),
                *(if (partial) arrayOf("Content-Range" to "bytes $from-${size - 1}/$size") else emptyArray())
            )
            if (request.method == "HEAD") return@use output.flush()
            var position = from
            while (position < size) {
                val bytes = it.read(position, minOf(CHUNK.toLong(), size - position).toInt())
                if (bytes.isEmpty()) throw IOException("The file ended early")
                output.write(bytes)
                position += bytes.size
            }
            output.flush()
            _state.update { state -> state.copy(sent = state.sent + 1) }
        }
    }

    /** Browsers only ever ask to go on from somewhere; anything else gets the whole file. */
    private fun startOf(range: String?, size: Long): Long? {
        val start = range?.removePrefix("bytes=")?.substringBefore('-')?.toLongOrNull() ?: return 0
        return start.takeIf { it < size }
    }

    private fun receive(input: InputStream, output: OutputStream, name: String, request: Request, now: Session) {
        val size = request.headers["content-length"]?.toLongOrNull() ?: return refuse(output, "411 Length Required")
        if (size > MAX_UPLOAD || size + SPARE_BYTES > paths.filesDir.usableSpace) return refuse(output, "413 Content Too Large")
        if (request.headers["expect"].equals("100-continue", ignoreCase = true)) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".encodeToByteArray())
            output.flush()
        }
        val clean = FileNameUtils.sanitize(name.replace('\\', '/').substringAfterLast('/')).ifBlank { "file" }
        val saved = runBlocking {
            generated.save(clean, now.folderId) { target ->
                target.outputStream().buffered().use { copy(input, it, size) }
            }
        }
        if (saved is AppResult.Failure) return refuse(output, "500 Internal Server Error")
        _state.update { it.copy(received = it.received + clean) }
        head(output, "200 OK", "Content-Length" to "0")
        output.flush()
    }

    private fun copy(input: InputStream, output: OutputStream, size: Long) {
        val buffer = ByteArray(CHUNK)
        var left = size
        while (left > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (read < 0) throw IOException("The upload was cut off")
            output.write(buffer, 0, read)
            left -= read
        }
    }

    private fun refuse(output: OutputStream, status: String) {
        head(output, status, "Content-Length" to "0")
        output.flush()
    }

    private fun head(output: OutputStream, status: String, vararg headers: Pair<String, String>) {
        val text = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            headers.forEach { (name, value) -> append(name).append(": ").append(value).append("\r\n") }
            append("Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n")
        }
        output.write(text.toByteArray(Charsets.ISO_8859_1))
    }

    private fun read(input: InputStream): Request? {
        val first = line(input)?.split(' ') ?: return null
        if (first.size < 2) return null
        val headers = mutableMapOf<String, String>()
        while (headers.size < MAX_HEADERS) {
            val line = line(input)?.takeIf { it.isNotEmpty() } ?: break
            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':', "").trim()
        }
        return Request(first[0].uppercase(), first[1], headers)
    }

    private fun line(input: InputStream): String? {
        val bytes = ByteArrayOutputStream()
        while (true) {
            val next = input.read()
            if (next < 0) return null
            if (next == '\n'.code) return bytes.toString("ISO-8859-1").trimEnd('\r')
            if (bytes.size() > MAX_LINE) return null
            bytes.write(next)
        }
    }

    private fun String.encoded(): String = URLEncoder.encode(this, "UTF-8").replace("+", "%20")

    private fun sizeText(bytes: Long): String {
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < UNITS.lastIndex) {
            value /= 1024
            unit++
        }
        return (if (unit == 0) bytes.toString() else String.format(Locale.getDefault(), "%.1f", value)) + " " + UNITS[unit]
    }

    private class LocalBytes(file: File) : MediaByteSource {
        private val access = RandomAccessFile(file, "r")

        override suspend fun size(): Long = access.length()

        override suspend fun read(position: Long, count: Int): ByteArray {
            access.seek(position)
            val bytes = ByteArray(count)
            val read = access.read(bytes)
            return if (read <= 0) ByteArray(0) else bytes.copyOf(read)
        }

        override fun close() = access.close()
    }

    private companion object {
        const val TAG = "WifiShare"
        const val BACKLOG = 16

        // Short enough to type and still far beyond guessing over a network: some 10^15 words, none easy to misread.
        const val TOKEN_LENGTH = 10
        const val TOKEN_LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"
        const val MAX_CONNECTIONS = 12
        const val READ_TIMEOUT_MS = 60_000
        const val CHUNK = 256 * 1024
        const val MAX_LINE = 8 * 1024
        const val MAX_HEADERS = 100
        const val MAX_UPLOAD = 4L * 1024 * 1024 * 1024
        const val SPARE_BYTES = 100L * 1024 * 1024
        val UNITS = listOf("B", "KB", "MB", "GB")
    }
}
