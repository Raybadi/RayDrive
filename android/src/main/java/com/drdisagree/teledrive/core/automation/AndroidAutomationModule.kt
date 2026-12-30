package com.drdisagree.teledrive.core.automation

import android.os.Build
import com.drdisagree.teledrive.core.cast.GoogleTvCaster
import com.drdisagree.teledrive.core.media.AndroidSoundRecorder
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.DeviceName
import com.drdisagree.teledrive.core.media.AndroidPhotoCodec
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val androidAutomationModule = module {
    single<ReminderAlarm> { WorkReminderAlarm(androidContext()) }
    single<PhotoCodec> { AndroidPhotoCodec() }
    single { AndroidSoundRecorder(androidContext(), get()) }
    single { GoogleTvCaster(androidContext(), get(), get(), get(), get()) }
    single { DeviceName { Build.MODEL.orEmpty() } }
    singleOf(::AssistantNotifier)
    workerOf(::ReminderWorker)
}
