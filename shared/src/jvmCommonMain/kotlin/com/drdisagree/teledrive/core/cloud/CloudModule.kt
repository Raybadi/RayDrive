package com.drdisagree.teledrive.core.cloud

import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val cloudModule = module {
    single<CloudEndpointSource> { CloudEndpointSource(CloudEndpoints::of) }
    singleOf(::CloudCredentialStore)
    singleOf(::CloudAuthenticator)
    singleOf(::SignedInCloudClients) bind CloudClients::class
    singleOf(::CloudFolders)
    single {
        CloudDrives(
            get(), get(), get(), get(), get(), get(), get(), get(), get(),
            lazy { get<CloudSyncEngine>() }
        )
    }
    singleOf(::CloudSyncEngine)
}
