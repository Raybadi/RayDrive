package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.media.MapTiles
import com.drdisagree.teledrive.core.media.PhotoPlaces
import com.drdisagree.teledrive.core.transfer.BackupHealth
import com.drdisagree.teledrive.data.repository.SmartFolderRepositoryImpl
import com.drdisagree.teledrive.domain.repository.FileRuleRepository
import com.drdisagree.teledrive.domain.repository.ReminderRepository
import com.drdisagree.teledrive.domain.repository.SmartFolderRepository
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/** Each platform adds its own [ReminderAlarm] and [com.drdisagree.teledrive.core.documents.PhotoCodec]. */
val automationModule = module {
    singleOf(::SmartFolderRepositoryImpl) bind SmartFolderRepository::class
    single { RuleRunner(get(), get(), get(), get(), get()) } bind FileRuleRepository::class
    single { Reminders(get(), get()) } bind ReminderRepository::class
    singleOf(::FileFetcher)
    singleOf(::GeneratedFiles)
    singleOf(::PhotoPlaces)
    singleOf(::MapTiles)
    single { BackupHealth(get(), get(), get(), get(), get(), get(), get()) }
    singleOf(::PdfJobs)
}
