package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.domain.model.CloudProvider

fun interface CloudClients {

    operator fun get(provider: CloudProvider): CloudDriveClient
}

class SignedInCloudClients(authenticator: CloudAuthenticator) : CloudClients {

    private val clients = CloudProvider.entries.associateWith { provider ->
        val endpoints = CloudEndpoints.of(provider)
        when (provider) {
            CloudProvider.GOOGLE_DRIVE ->
                GoogleDriveClient(endpoints) { authenticator.accessToken(provider) }

            CloudProvider.ONEDRIVE ->
                OneDriveClient(endpoints) { authenticator.accessToken(provider) }
        }
    }

    override fun get(provider: CloudProvider): CloudDriveClient = clients.getValue(provider)
}
