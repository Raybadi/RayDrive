package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Platforms without a secure lock confirm immediately, or there would be no way to recover. */
fun interface DeviceOwnerGate {

    fun require(
        title: String,
        subtitle: String,
        onDenied: (String?) -> Unit,
        onConfirmed: () -> Unit
    )

    /** Whether a fingerprint or face is set up here. */
    val canRecognise: Boolean get() = false

    /** Never accepts the code of the phone itself, because other people often know that one. */
    fun recognise(title: String, subtitle: String, cancelLabel: String, onRecognised: () -> Unit) = Unit
}

val LocalDeviceOwnerGate = staticCompositionLocalOf<DeviceOwnerGate> {
    error("DeviceOwnerGate is not provided")
}
