package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File

/** Kept apart from the import folder, whose unreferenced files are swept on every start. */
class CloudFolders(private val storagePaths: AppStoragePaths) {

    /** Half-finished downloads; only the running engine writes here. */
    val incoming: File get() = folder("incoming")

    /** Picked files waiting for their upload. */
    val outgoing: File get() = folder("outgoing")

    /** Where the drive expects files it may delete once Telegram has them. */
    val imports: File get() = File(storagePaths.filesDir, "imports").apply { mkdirs() }

    fun owns(path: String): Boolean = File(path).parentFile == outgoing

    private fun folder(name: String) = File(File(storagePaths.filesDir, "cloud"), name).apply { mkdirs() }
}
