package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.domain.model.CloudProvider

/** Google expects the loopback address itself, Microsoft only ignores the port for localhost. */
data class CloudEndpoints(
    val authorize: String,
    val token: String,
    val api: String,
    val upload: String,
    val scope: String,
    val redirectHost: String,
    val extraParameters: List<Pair<String, String>>
) {
    companion object {
        val Google = CloudEndpoints(
            authorize = "https://accounts.google.com/o/oauth2/v2/auth",
            token = "https://oauth2.googleapis.com/token",
            api = "https://www.googleapis.com/drive/v3",
            upload = "https://www.googleapis.com/upload/drive/v3",
            scope = "https://www.googleapis.com/auth/drive",
            redirectHost = "127.0.0.1",
            extraParameters = listOf("access_type" to "offline", "prompt" to "consent")
        )

        val OneDrive = CloudEndpoints(
            authorize = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize",
            token = "https://login.microsoftonline.com/common/oauth2/v2.0/token",
            api = "https://graph.microsoft.com/v1.0/me/drive",
            upload = "https://graph.microsoft.com/v1.0/me/drive",
            scope = "Files.ReadWrite offline_access",
            redirectHost = "localhost",
            extraParameters = listOf("prompt" to "select_account")
        )

        fun of(provider: CloudProvider): CloudEndpoints = when (provider) {
            CloudProvider.GOOGLE_DRIVE -> Google
            CloudProvider.ONEDRIVE -> OneDrive
        }
    }
}
