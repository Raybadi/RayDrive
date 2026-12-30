package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** From Android 17 on an app may only be reached from the network when the user allows it. */
fun interface LanAccess {
    fun prepare(onRefused: () -> Unit, onReady: () -> Unit)
}

val LocalLanAccess = staticCompositionLocalOf { LanAccess { _, onReady -> onReady() } }
