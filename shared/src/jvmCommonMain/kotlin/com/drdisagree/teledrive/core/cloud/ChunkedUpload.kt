package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Both services take the same ranged PUTs. The chunk size satisfies each one's rule, a multiple of
 * 256 KiB for Google and of 320 KiB for Microsoft.
 */
internal suspend fun uploadInChunks(
    source: UploadSource,
    sessionUrl: String,
    storedBytes: suspend () -> Long,
    onProgress: (Long) -> Unit
): CloudResponse = withContext(Dispatchers.IO) {
    val total = source.length
    var offset = 0L
    var failures = 0
    while (true) {
        currentCoroutineContext().ensureActive()
        val chunk = source.read(offset, minOf(CHUNK_BYTES.toLong(), total - offset).toInt())
        val size = chunk.size
        val range = if (size == 0) "bytes */$total" else "bytes $offset-${offset + size - 1}/$total"
        val response = try {
            CloudHttp.request(
                method = "PUT",
                url = sessionUrl,
                headers = mapOf("Content-Range" to range),
                body = chunk,
                accept = { it in 200..299 || it == RESUME_INCOMPLETE }
            )
        } catch (e: CloudException) {
            if (!e.transient || ++failures > MAX_FAILURES) throw e
            delay((failures * 2).seconds)
            offset = storedBytes()
            continue
        }
        if (response.code == 200 || response.code == 201) {
            onProgress(total)
            return@withContext response
        }
        val next = response.header("Range")?.substringAfterLast('-')?.toLongOrNull()?.plus(1)
            ?: (offset + size)
        if (next <= offset || next > total) {
            if (++failures > MAX_FAILURES) {
                throw CloudException(Reason.NETWORK, "The upload stopped making progress")
            }
        } else {
            failures = 0
        }
        offset = next.coerceIn(0, total)
        onProgress(offset)
    }
    @Suppress("UNREACHABLE_CODE")
    error("Unreachable")
}

private const val CHUNK_BYTES = 10 * 1024 * 1024
private const val MAX_FAILURES = 4
internal const val RESUME_INCOMPLETE = 308
