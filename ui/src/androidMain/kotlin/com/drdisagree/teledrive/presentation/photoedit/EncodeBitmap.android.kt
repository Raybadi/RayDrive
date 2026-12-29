package com.drdisagree.teledrive.presentation.photoedit

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

internal actual fun ImageBitmap.encoded(png: Boolean): ByteArray = ByteArrayOutputStream().also { output ->
    asAndroidBitmap().compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 94, output)
}.toByteArray()
