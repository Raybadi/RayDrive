package com.drdisagree.teledrive.desktop.media

import com.drdisagree.teledrive.core.documents.GrayPhoto
import com.drdisagree.teledrive.core.documents.JpegPhoto
import com.drdisagree.teledrive.core.documents.PhotoCodec
import java.io.File
import kotlin.math.roundToInt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/** Skia reads JPEG, PNG, WebP, GIF and BMP and already turns them upright. */
class DesktopPhotoCodec : PhotoCodec {

    override fun jpeg(file: File, maxSide: Int): JpegPhoto? {
        val image = runCatching { Image.makeFromEncoded(file.readBytes()) }.getOrNull() ?: return null
        image.use {
            val scale = minOf(1f, maxSide.toFloat() / maxOf(image.width, image.height))
            val width = (image.width * scale).roundToInt().coerceAtLeast(1)
            val height = (image.height * scale).roundToInt().coerceAtLeast(1)
            return Surface.makeRasterN32Premul(width, height).use { surface ->
                surface.canvas.clear(Color.WHITE)
                surface.canvas.drawImageRect(
                    image,
                    Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                    Rect.makeWH(width.toFloat(), height.toFloat()),
                    SamplingMode.MITCHELL,
                    null,
                    true
                )
                val bytes = surface.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.JPEG, QUALITY)?.bytes }
                bytes?.let { JpegPhoto(it, width, height) }
            }
        }
    }

    override fun gray(file: File, maxSide: Int): GrayPhoto? {
        val image = runCatching { Image.makeFromEncoded(file.readBytes()) }.getOrNull() ?: return null
        image.use {
            val scale = minOf(1f, maxSide.toFloat() / maxOf(image.width, image.height))
            val width = (image.width * scale).roundToInt().coerceAtLeast(1)
            val height = (image.height * scale).roundToInt().coerceAtLeast(1)
            return Bitmap().use { bitmap ->
                bitmap.allocN32Pixels(width, height)
                Canvas(bitmap).use { canvas ->
                    canvas.clear(Color.WHITE)
                    canvas.drawImageRect(
                        image,
                        Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                        Rect.makeWH(width.toFloat(), height.toFloat()),
                        SamplingMode.LINEAR,
                        null,
                        true
                    )
                }
                GrayPhoto.of(width, height, IntArray(width * height) { bitmap.getColor(it % width, it / width) })
            }
        }
    }

    private companion object {
        const val QUALITY = 95
    }
}
