package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Turns paper into a PDF; hands back references [com.drdisagree.teledrive.core.files.FileImporter] can read. */
fun interface DocumentScanner {

    fun scan(onScanned: (List<String>) -> Unit)
}

/** Null where there is no camera scanner. */
val LocalDocumentScanner = staticCompositionLocalOf<DocumentScanner?> { null }
