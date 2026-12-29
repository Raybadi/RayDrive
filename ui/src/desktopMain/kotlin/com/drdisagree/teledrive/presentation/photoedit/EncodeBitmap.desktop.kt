package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

internal actual fun ImageBitmap.encoded(png: Boolean): ByteArray = Image.makeFromBitmap(asSkiaBitmap()).use { image ->
    requireNotNull(image.encodeToData(if (png) EncodedImageFormat.PNG else EncodedImageFormat.JPEG, 94)).bytes
}
