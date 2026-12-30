package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.graphics.ImageBitmap

/** PNG keeps see-through parts; anything else becomes a JPEG of high quality. */
internal expect fun ImageBitmap.encoded(png: Boolean): ByteArray
