package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/** Bytes for an upload. Retries may ask again for a range that was handed out last. */
interface UploadSource : AutoCloseable {

    val length: Long

    /** May return fewer bytes than [size], but never none before the end. */
    suspend fun read(offset: Long, size: Int): ByteArray
}

class FileUploadSource(file: File) : UploadSource {

    private val input = RandomAccessFile(file, "r")

    override val length: Long = input.length()

    override suspend fun read(offset: Long, size: Int): ByteArray {
        val bytes = ByteArray(minOf(size.toLong(), length - offset).toInt())
        input.seek(offset)
        input.readFully(bytes)
        return bytes
    }

    override fun close() = input.close()
}

class MemoryUploadSource(private val bytes: ByteArray) : UploadSource {

    override val length: Long = bytes.size.toLong()

    override suspend fun read(offset: Long, size: Int): ByteArray =
        bytes.copyOfRange(offset.toInt(), minOf(length, offset + size).toInt())

    override fun close() = Unit
}

/**
 * Passes a download straight on to an upload, holding one piece in memory and nothing on disk. A
 * broken download reopens where it stopped.
 */
class StreamUploadSource(
    override val length: Long,
    private val open: suspend (offset: Long) -> InputStream
) : UploadSource {

    /** Tells the caller which side of the transfer a failure came from. */
    var failure: CloudException? = null
        private set

    private var input: InputStream? = null
    private var position = 0L
    private var held = ByteArray(0)
    private var heldAt = 0L

    override suspend fun read(offset: Long, size: Int): ByteArray {
        if (offset in heldAt until heldAt + held.size) {
            val from = (offset - heldAt).toInt()
            return held.copyOfRange(from, minOf(held.size, from + size))
        }
        val wanted = minOf(size.toLong(), length - offset).toInt()
        val bytes = ByteArray(wanted)
        var filled = 0
        var failures = 0
        while (filled < wanted) {
            try {
                val stream = streamAt(offset + filled)
                val count = stream.read(bytes, filled, wanted - filled)
                if (count < 0) throw IOException("The source ended early")
                filled += count
                position += count
            } catch (e: IOException) {
                close()
                if (++failures > MAX_REOPENS) fail(CloudException(Reason.NETWORK, e.message, e))
            } catch (e: CloudException) {
                close()
                if (!e.transient || ++failures > MAX_REOPENS) fail(e)
            }
        }
        held = bytes
        heldAt = offset
        return bytes
    }

    private suspend fun streamAt(offset: Long): InputStream {
        input?.takeIf { position == offset }?.let { return it }
        close()
        return open(offset).also {
            input = it
            position = offset
        }
    }

    private fun fail(e: CloudException): Nothing {
        failure = e
        throw e
    }

    override fun close() {
        runCatching { input?.close() }
        input = null
    }

    private companion object {
        const val MAX_REOPENS = 3
    }
}
