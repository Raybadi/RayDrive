package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Android hides where a photo was taken until the user allows an app to see it. */
interface PhotoLocationAccess {

    val granted: Boolean

    fun request(onDone: (Boolean) -> Unit)
}

/** Null where nothing has to be asked. */
val LocalPhotoLocationAccess = staticCompositionLocalOf<PhotoLocationAccess?> { null }
