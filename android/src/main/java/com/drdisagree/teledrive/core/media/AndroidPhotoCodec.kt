package com.drdisagree.teledrive.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import coil3.request.Options
import com.drdisagree.teledrive.core.documents.GrayPhoto
import com.drdisagree.teledrive.core.documents.JpegPhoto
import com.drdisagree.teledrive.core.documents.PhotoCodec
import java.io.ByteArrayOutputStream
import java.io.File

class AndroidPhotoCodec : PhotoCodec {

    override fun jpeg(file: File, maxSide: Int): JpegPhoto? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        // Half sizes are cheap to decode; the exact size is made from the next larger one.
        val options = BitmapFactory.Options().apply {
            inSampleSize = generateSequence(1) { it * 2 }.last { longest / it >= maxSide || it == 1 }
        }
        val raw = BitmapFactory.decodeFile(file.path, options) ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix(file, scale), true)
        val flat = if (upright.hasAlpha()) onWhite(upright) else upright
        val bytes = ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray()
        return JpegPhoto(bytes, flat.width, flat.height)
    }

    override fun rgb(file: File, maxSide: Int): RgbPhoto? {
        val photo = jpeg(file, maxSide) ?: return null
        val bitmap = BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size) ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return RgbPhoto(bitmap.width, bitmap.height, pixels).also { bitmap.recycle() }
    }

    override fun gray(file: File, maxSide: Int): GrayPhoto? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = generateSequence(1) { it * 2 }.last { longest / it >= maxSide || it == 1 }
        }
        val raw = BitmapFactory.decodeFile(file.path, options) ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        val small = if (scale < 1f) {
            raw.scale((raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1))
        } else {
            raw
        }
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val photo = GrayPhoto.of(small.width, small.height, pixels)
        if (small !== raw) small.recycle()
        raw.recycle()
        return photo
    }

    private fun matrix(file: File, scale: Float): Matrix = Matrix().apply {
        postScale(scale, scale)
        val orientation = runCatching {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(90f)
                postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(270f)
                postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }

    private fun onWhite(source: Bitmap): Bitmap = createBitmap(source.width, source.height).also { target ->
        Canvas(target).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, null)
        }
    }

    private companion object {
        const val QUALITY = 95
    }
}
