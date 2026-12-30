package com.drdisagree.teledrive.domain.model


/** A copy of the app's data that waits in the drive. */
data class AppDataCopy(
    val messageId: Long,
    val savedAt: Long,
    val device: String,
    val fromThisDevice: Boolean,
    val encrypted: Boolean
)
