package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.media.AndroidPhotoCodec
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val androidAutomationModule = module {
    single<ReminderAlarm> { WorkReminderAlarm(androidContext()) }
    single<PhotoCodec> { AndroidPhotoCodec() }
    singleOf(::AssistantNotifier)
    workerOf(::ReminderWorker)
}
