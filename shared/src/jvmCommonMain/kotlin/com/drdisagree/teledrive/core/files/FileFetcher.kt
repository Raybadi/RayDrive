package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.core.media.MediaByteSource
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.domain.model.DriveFile
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hands out a real file for something that may only be in Telegram. */
class FileFetcher(private val sources: MediaSourceFactory, private val paths: AppStoragePaths) {

    /** Null when the file cannot be had; a temporary copy is gone once [use] returns. */
    suspend fun <T> withFile(file: DriveFile, maxBytes: Long = Long.MAX_VALUE, use: suspend (File) -> T): T? {
        file.localPath?.let(::File)?.takeIf { it.isFile && it.canRead() }?.let { return use(it) }
        if (file.sizeBytes > maxBytes) return null
        val source = sources.sourceFor(file) ?: return null
        val folder = File(paths.cacheDir, FOLDER).apply { mkdirs() }
        val copy = withContext(Dispatchers.IO) {
            File.createTempFile("fetched", file.extension.takeIf { it.isNotEmpty() }?.let { ".$it" }, folder)
        }
        return try {
            if (source.use { copyTo(it, copy) }) use(copy) else null
        } finally {
            copy.delete()
        }
    }

    /** The first bytes of the content, without fetching the rest. */
    suspend fun head(file: DriveFile, count: Int): ByteArray? {
        val local = file.localPath?.let(::File)?.takeIf { it.isFile && it.canRead() }
        if (local != null) return withContext(Dispatchers.IO) { start(local, count) }
        val source = sources.sourceFor(file) ?: return null
        return source.use { read(it, 0, minOf(count.toLong(), it.size()).toInt()) }
    }

    private fun start(file: File, count: Int): ByteArray = file.inputStream().use { input ->
        val bytes = ByteArray(minOf(count.toLong(), file.length()).toInt())
        var filled = 0
        while (filled < bytes.size) {
            val read = input.read(bytes, filled, bytes.size - filled)
            if (read < 0) break
            filled += read
        }
        bytes.copyOf(filled)
    }

    private suspend fun copyTo(source: MediaByteSource, target: File): Boolean = withContext(Dispatchers.IO) {
        val size = source.size()
        target.outputStream().buffered().use { output ->
            var position = 0L
            while (position < size) {
                val bytes = source.read(position, CHUNK)
                if (bytes.isEmpty()) break
                output.write(bytes)
                position += bytes.size
            }
        }
        size > 0 && target.length() == size
    }

    private suspend fun read(source: MediaByteSource, from: Long, count: Int): ByteArray {
        val result = ByteArrayOutputStream(count)
        while (result.size() < count) {
            val bytes = source.read(from + result.size(), count - result.size())
            if (bytes.isEmpty()) break
            result.write(bytes)
        }
        return result.toByteArray()
    }

    private companion object {
        const val FOLDER = "fetched"
        const val CHUNK = 256 * 1024
    }
}
