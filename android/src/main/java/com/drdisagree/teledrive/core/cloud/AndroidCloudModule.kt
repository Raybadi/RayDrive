package com.drdisagree.teledrive.core.cloud

import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val androidCloudModule = module {
    singleOf(::WorkCloudScheduler) bind CloudWorkScheduler::class
    workerOf(::CloudSyncWorker)
}
