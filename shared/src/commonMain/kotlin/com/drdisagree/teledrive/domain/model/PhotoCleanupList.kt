package com.drdisagree.teledrive.domain.model


/** Photos the user may not need any more; nothing here is deleted by itself. */
data class PhotoCleanupList(
    val similar: List<PhotoGroup> = emptyList(),
    val blurred: List<DriveFile> = emptyList(),
    val screenshots: List<DriveFile> = emptyList()
)
