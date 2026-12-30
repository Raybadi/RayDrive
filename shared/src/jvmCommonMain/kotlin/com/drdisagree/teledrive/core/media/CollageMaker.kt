package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.DriveFile

/** Puts photos together into one picture; drawing it is up to the part of the app that can draw. */
fun interface CollageMaker {

    suspend fun make(photos: List<DriveFile>, lead: Boolean, name: String): AppResult<DriveFile>

    companion object {
        const val MOST = 9
    }
}
