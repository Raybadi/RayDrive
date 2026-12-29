package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.LinkDownload
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fetches files from links and puts them into the drive. */
class LinkDownloads(
    private val generated: GeneratedFiles,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    /** Every address passes here, also the ones a server sends on to. */
    private val allow: (String) -> URI = ::check
) {

    enum class Problem { BAD_LINK, WEB_PAGE, REFUSED, NO_SPACE, INTERRUPTED }

    class LinkException(val problem: Problem) : Exception(problem.name)

    sealed interface Result {
        val name: String

        data class Done(override val name: String, val fileId: String) : Result
        data class Failed(override val name: String, val problem: Problem) : Result
    }

    private val _running = MutableStateFlow<List<LinkDownload>>(emptyList())
    val running: StateFlow<List<LinkDownload>> = _running.asStateFlow()

    private val _results = MutableSharedFlow<Result>(extraBufferCapacity = 8)
    val results: SharedFlow<Result> = _results.asSharedFlow()

    private val jobs = ConcurrentHashMap<String, Job>()

    /** Goes on when the screen is left; the outcome comes through [results]. */
    fun start(link: String, folderId: String?) {
        val id = UUID.randomUUID().toString()
        _running.update { it + LinkDownload(id, link.substringAfter("://").substringBefore('/')) }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val saved = fetch(link, folderId) { state ->
                    _running.update { all -> all.map { if (it.id == id) state.copy(id = id) else it } }
                }
                _results.emit(Result.Done(saved.name, saved.id))
            } catch (e: LinkException) {
                _results.emit(Result.Failed(nameOf(id), e.problem))
            } catch (e: IOException) {
                ensureActive()
                SafeLog.w(TAG, "A link could not be fetched", e)
                _results.emit(Result.Failed(nameOf(id), Problem.INTERRUPTED))
            } finally {
                jobs.remove(id)
                _running.update { all -> all.filterNot { it.id == id } }
            }
        }
        jobs[id] = job
        job.start()
    }

    private fun nameOf(id: String) = _running.value.firstOrNull { it.id == id }?.name.orEmpty()

    fun cancel(id: String) {
        jobs[id]?.cancel()
    }

    suspend fun fetch(link: String, folderId: String?, onProgress: (LinkDownload) -> Unit = {}): DriveFile =
        withContext(Dispatchers.IO) {
            val connection = open(link)
            // Reading blocks, so stopping has to close the connection under it.
            val watch = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    connection.disconnect()
                }
            }
            try {
                val type = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
                val named = connection.getHeaderField("Content-Disposition")
                if (type == "text/html" && named == null) throw LinkException(Problem.WEB_PAGE)
                val name = fileName(named, connection.url.path, type)
                val total = connection.contentLengthLong.takeIf { it >= 0 }
                onProgress(LinkDownload("", name, 0, total))
                val saved = generated.save(name, folderId) { target -> copy(connection, target, name, total, onProgress) }
                when (saved) {
                    is AppResult.Success -> saved.value
                    is AppResult.Failure -> throw LinkException(Problem.INTERRUPTED)
                }
            } finally {
                watch.cancel()
            }
        }

    private fun open(link: String): HttpURLConnection {
        var address = link.trim()
        repeat(MAX_REDIRECTS) {
            val uri = allow(address)
            val connection = uri.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "RayDrive")
            // Without this the size that is reported is the packed one.
            connection.setRequestProperty("Accept-Encoding", "identity")
            val code = connection.responseCode
            if (code in 300..399) {
                val next = connection.getHeaderField("Location") ?: throw LinkException(Problem.REFUSED)
                connection.disconnect()
                address = uri.resolve(next).toString()
                return@repeat
            }
            if (code !in 200..299) {
                connection.disconnect()
                throw LinkException(Problem.REFUSED)
            }
            return connection
        }
        throw LinkException(Problem.REFUSED)
    }

    private suspend fun copy(
        connection: HttpURLConnection,
        target: File,
        name: String,
        total: Long?,
        onProgress: (LinkDownload) -> Unit
    ) {
        if (total != null && total + SPARE_BYTES > target.absoluteFile.parentFile.usableSpace) throw LinkException(Problem.NO_SPACE)
        var done = 0L
        var told = 0L
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    done += count
                    if (done - told >= TELL_EVERY) {
                        told = done
                        onProgress(LinkDownload("", name, done, total))
                        if (total == null && target.absoluteFile.parentFile.usableSpace < SPARE_BYTES) throw LinkException(Problem.NO_SPACE)
                    }
                }
            }
        }
        if (total != null && done != total) throw LinkException(Problem.INTERRUPTED)
        if (done == 0L) throw LinkException(Problem.REFUSED)
    }

    companion object {
        private const val TAG = "LinkDownloads"
        private const val MAX_REDIRECTS = 6
        private const val TIMEOUT_MS = 30_000
        private const val BUFFER = 64 * 1024
        private const val TELL_EVERY = 512 * 1024L
        private const val SPARE_BYTES = 100L * 1024 * 1024

        /** Only encrypted addresses out on the internet; a link must not reach into the home network. */
        internal fun check(link: String): URI {
            val uri = runCatching { URI(link) }.getOrNull()
            val host = uri?.host?.lowercase()?.trim('[', ']')
            if (host.isNullOrEmpty() || !uri.scheme.equals("https", ignoreCase = true)) throw LinkException(Problem.BAD_LINK)
            val addresses = try {
                InetAddress.getAllByName(host)
            } catch (_: UnknownHostException) {
                throw LinkException(Problem.INTERRUPTED)
            }
            val inside = addresses.any {
                it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress || it.isAnyLocalAddress ||
                        (it is Inet6Address && it.address[0].toInt() and 0xFE == 0xFC)
            }
            if (inside) throw LinkException(Problem.BAD_LINK)
            return uri
        }

        internal fun fileName(disposition: String?, path: String?, type: String?): String {
            val told = disposition?.let { header ->
                Regex("filename\\*=(?:UTF-8|utf-8)''([^;]+)").find(header)?.groupValues?.get(1)?.let(::decode)
                    ?: Regex("filename=\"?([^\";]+)\"?").find(header)?.groupValues?.get(1)
            }
            val name = (told ?: path?.substringAfterLast('/')?.let(::decode)).orEmpty()
                .substringAfterLast('/').substringAfterLast('\\').trim().ifEmpty { "download" }
            if (name.substringAfterLast('.', "").length in 1..5) return name
            val extension = type?.let(EXTENSIONS::get) ?: return name
            return "$name.$extension"
        }

        private fun decode(text: String): String = runCatching { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)

        private val EXTENSIONS = mapOf(
            "application/pdf" to "pdf", "image/jpeg" to "jpg", "image/png" to "png", "image/webp" to "webp",
            "image/gif" to "gif", "video/mp4" to "mp4", "video/webm" to "webm", "audio/mpeg" to "mp3",
            "audio/mp4" to "m4a", "application/zip" to "zip", "text/plain" to "txt", "text/csv" to "csv"
        )
    }
}
