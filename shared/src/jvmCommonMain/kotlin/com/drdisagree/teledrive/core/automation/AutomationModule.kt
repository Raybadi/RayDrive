package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.core.documents.ArchiveUnpacker
import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.documents.ScanReader
import com.drdisagree.teledrive.core.faces.FaceModels
import com.drdisagree.teledrive.core.faces.People
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.files.LinkDownloads
import com.drdisagree.teledrive.core.lan.WifiShare
import com.drdisagree.teledrive.core.media.MapTiles
import com.drdisagree.teledrive.core.media.PhotoCleanup
import com.drdisagree.teledrive.core.media.PhotoPlaces
import com.drdisagree.teledrive.core.media.VideoJobs
import com.drdisagree.teledrive.core.search.PhotoLabels
import com.drdisagree.teledrive.core.transfer.BackupHealth
import com.drdisagree.teledrive.core.transfer.TransferPace
import com.drdisagree.teledrive.data.repository.AppDataBackup
import com.drdisagree.teledrive.data.repository.DriveReports
import com.drdisagree.teledrive.data.repository.GuardedTrash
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
    singleOf(::VideoJobs)
    singleOf(::FaceModels)
    single { People(get(), get(), get(), get(), get(), get(), get()) }
    single { ArchiveUnpacker(get(), get(), get(), get()) }
    single { WifiShare(get(), get(), get()) }
    single { PhotoCleanup(get(), get(), get(), get(), get(), get()) }
    singleOf(::PhotoLabels)
    single { DriveReports(get(), get()) }
    single { LinkDownloads(get()) }
    single { ScanReader() }
    singleOf(::TransferPace)
    single { TemporaryFiles(get(), get(), get<GuardedTrash>(), get(), get()) }
    single {
        AppDataBackup(
            get(), get(), get(), get(), get(), get(), get(), get(),
            onChatsRestored = { get<AssistantSession>().reload() }, get(), get(), get()
        )
    }
}
