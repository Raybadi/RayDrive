package com.drdisagree.teledrive.core.automation

import android.os.Build
import com.drdisagree.teledrive.core.ai.TaskAlarm
import com.drdisagree.teledrive.core.cast.GoogleTvCaster
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.DeviceName
import com.drdisagree.teledrive.core.media.AndroidPhotoCodec
import com.drdisagree.teledrive.core.media.AndroidSoundRecorder
import com.drdisagree.teledrive.core.phone.AndroidPhoneData
import com.drdisagree.teledrive.core.phone.PhoneBackup
import com.drdisagree.teledrive.core.phone.PhoneData
import com.drdisagree.teledrive.presentation.phone.PhoneBackupViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val androidAutomationModule = module {
    single<ReminderAlarm> { WorkReminderAlarm(androidContext()) }
    single<PhotoCodec> { AndroidPhotoCodec() }
    single<PhoneData> { AndroidPhoneData(androidContext()) }
    single { PhoneBackup(get(), get(), get(), get(), get(), get(), get()) }
    viewModelOf(::PhoneBackupViewModel)
    single { AndroidSoundRecorder(androidContext(), get()) }
    single { GoogleTvCaster(androidContext(), get(), get(), get(), get()) }
    single { DeviceName { Build.MODEL.orEmpty() } }
    singleOf(::AssistantNotifier)
    workerOf(::ReminderWorker)
    workerOf(::TaskWorker)
    single<TaskAlarm> { WorkTaskAlarm(androidContext()) }
}
