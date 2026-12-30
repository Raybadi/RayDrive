package com.drdisagree.teledrive.core.cloud

import kotlinx.serialization.Serializable

@Serializable
data class CloudCredentials(
    val clientId: String,
    val clientSecret: String?,
    val refreshToken: String,
    val accountName: String = "",
    val expired: Boolean = false
)
