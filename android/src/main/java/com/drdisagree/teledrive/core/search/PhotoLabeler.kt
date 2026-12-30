package com.drdisagree.teledrive.core.search

import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import coil3.request.Options
import com.drdisagree.teledrive.domain.model.DriveFile
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Names what a photo shows with a model that ships inside the app, so no picture leaves the device. */
class PhotoLabeler : AutoCloseable {

    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(SURE_ENOUGH).build())
    }

    /** Null when there is no readable copy here; empty when nothing was recognized. */
    suspend fun read(file: DriveFile): List<String>? {
        val local = file.localPath?.let(::File)?.takeIf { it.canRead() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(local.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return emptyList()
        val sample = generateSequence(1) { it * 2 }.last { longest / it >= WANTED_PIXELS || it == 1 }
        val bitmap = BitmapFactory.decodeFile(local.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return emptyList()
        val rotation = runCatching { ExifInterface(local).rotationDegrees }.getOrDefault(0)
        return try {
            suspendCancellableCoroutine { waiting ->
                labeler.process(InputImage.fromBitmap(bitmap, rotation))
                    .addOnSuccessListener { found -> waiting.resume(found.map { it.text }) }
                    .addOnFailureListener { waiting.resumeWithException(it) }
            }
        } finally {
            bitmap.recycle()
        }
    }

    override fun close() = labeler.close()

    private companion object {
        const val SURE_ENOUGH = 0.65f
        const val WANTED_PIXELS = 480
    }
}
