package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Listens once and hands back the words; the system shows its own screen while it listens. */
fun interface VoiceInput {

    fun listen(onHeard: (String) -> Unit)
}

/** Null where the system cannot listen. */
val LocalVoiceInput = staticCompositionLocalOf<VoiceInput?> { null }
