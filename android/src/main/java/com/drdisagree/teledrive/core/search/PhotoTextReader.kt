package com.drdisagree.teledrive.core.search

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.size
import androidx.exifinterface.media.ExifInterface
import coil3.request.Options
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.network.NetworkMonitor
import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.domain.model.DriveFile
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Recognizes words with a model that ships inside the app, so no picture leaves the device. */
class PhotoTextReader(
    private val context: Context,
    private val sources: MediaSourceFactory,
    private val network: NetworkMonitor
) : AutoCloseable {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Null when the photo cannot be had right now; empty when it has no words. */
    suspend fun read(file: DriveFile): String? {
        val local = file.localPath?.let(::File)?.takeIf { it.canRead() }
        if (local != null) return recognize(local)
        if (network.currentStatus() != NetworkStatus.UNMETERED || file.sizeBytes > MAX_REMOTE_BYTES) return null
        val copy = File.createTempFile("photo-text", null, context.cacheDir)
        return try {
            if (fetch(file, copy)) recognize(copy) else null
        } finally {
            copy.delete()
        }
    }

    private suspend fun fetch(file: DriveFile, target: File): Boolean {
        val source = sources.sourceFor(file) ?: return false
        return source.use {
            val size = it.size()
            target.outputStream().use { output ->
                var position = 0L
                while (position < size) {
                    val bytes = it.read(position, CHUNK)
                    if (bytes.isEmpty()) return@use
                    output.write(bytes)
                    position += bytes.size
                }
            }
            target.length() == size
        }
    }

    private suspend fun recognize(file: File): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return ""
        var sample = 1
        while (longest / (sample * 2) >= WANTED_PIXELS) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return ""
        val rotation = runCatching { ExifInterface(file).rotationDegrees }.getOrDefault(0)
        return try {
            suspendCancellableCoroutine { waiting ->
                recognizer.process(InputImage.fromBitmap(bitmap, rotation))
                    .addOnSuccessListener { waiting.resume(it.text.trim()) }
                    .addOnFailureListener { waiting.resumeWithException(it) }
            }
        } finally {
            bitmap.recycle()
        }
    }

    override fun close() = recognizer.close()

    private companion object {
        const val MAX_REMOTE_BYTES = 15L * 1024 * 1024
        const val CHUNK = 256 * 1024
        const val WANTED_PIXELS = 1600
    }
}
