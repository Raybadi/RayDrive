package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

interface PlatformCapabilities {

    val supportsAutoBackup: Boolean

    val supportsBackupConditions: Boolean

    val supportsNotificationSettings: Boolean

    val detectsMeteredNetworks: Boolean

    val supportsBackgroundPlayback: Boolean

    val supportsStartWithComputer: Boolean

    val requiresPermissions: Boolean

    val supportsPullToRefresh: Boolean

    val supportsAppLock: Boolean

    val supportsScreenCaptureBlocking: Boolean

    val supportsDynamicColor: Boolean

    val usesPointerSelection: Boolean

    val usesRemoteControl: Boolean

    /** Words in photos are read on the device, which only Android has a recognizer for. */
    val supportsPhotoText: Boolean get() = false

    /** Free access to folders of the device, which keeping them in sync needs. */
    val supportsFolderSync: Boolean get() = false
}

val LocalPlatformCapabilities = staticCompositionLocalOf<PlatformCapabilities> {
    error("PlatformCapabilities is not provided")
}
