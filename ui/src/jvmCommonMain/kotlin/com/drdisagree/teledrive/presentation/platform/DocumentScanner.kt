package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Turns paper into a PDF and reads it on the device. */
fun interface DocumentScanner {

    fun scan(onScanned: (ScannedDocument) -> Unit)
}

/** Null where there is no camera scanner. */
val LocalDocumentScanner = staticCompositionLocalOf<DocumentScanner?> { null }
