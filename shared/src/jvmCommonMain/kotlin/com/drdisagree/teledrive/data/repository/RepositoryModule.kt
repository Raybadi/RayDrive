package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.crypto.DriveKeys
import com.drdisagree.teledrive.core.files.MergedFolders
import com.drdisagree.teledrive.core.network.SpeedGate
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.core.settings.SettingsChanges
import com.drdisagree.teledrive.core.telegram.TelegramSession
import com.drdisagree.teledrive.data.remote.telegram.ManifestCodec
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.CacheRepository
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.ExclusionRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import com.drdisagree.teledrive.domain.repository.KeyBackupRepository
import com.drdisagree.teledrive.domain.repository.PlaybackPositionRepository
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import com.drdisagree.teledrive.domain.repository.ProxyRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

val repositoryModule = module {
    singleOf(::DriveKeys)
    singleOf(::ManifestCodec)
    singleOf(::ActiveChannel)
    singleOf(::ChannelOwnership)
    singleOf(::FolderOwnershipRepair)
    singleOf(::FileManifestPublisher)
    singleOf(::FolderPathResolver)
    singleOf(::EmptyBackupFolders)
    singleOf(::MergedFolders)
    singleOf(::FolderMerger)
    singleOf(::StorageAnalyzer)
    singleOf(::SettingsChanges)
    singleOf(::IndexSnapshot)
    singleOf(::TagRepositoryImpl)
    single<TagRepository> { RecordedTags(get<TagRepositoryImpl>(), get<GuardedFiles>(), get()) }
    singleOf(::DriveAccess)
    singleOf(::DriveCopies)
    singleOf(::FileTalk)
    single { FolderLock(get(), get(), get()) }
    single { ActivityLog(get(), get<GuardedFiles>(), get<GuardedTrash>(), get<TagRepositoryImpl>(), get(), get()) }
    singleOf(::FileTextRepositoryImpl) bind FileTextRepository::class
    singleOf(::PlaylistRepositoryImpl) bind PlaylistRepository::class
    singleOf(::FileVersions) binds arrayOf(FileVersionRepository::class, VersionKeeper::class)
    singleOf(::FolderStateSynchronizer)
    singleOf(::SettingsRepositoryImpl) bind SettingsRepository::class
    singleOf(::FileRepositoryImpl)
    single { GuardedFiles(get<FileRepositoryImpl>(), get(), get()) }
    single<FileRepository> { RecordedFiles(get<GuardedFiles>(), get()) }
    singleOf(::TrashRepositoryImpl)
    single { GuardedTrash(get<TrashRepositoryImpl>(), get(), get()) }
    single<TrashRepository> { RecordedTrash(get<GuardedTrash>(), get<GuardedFiles>(), get()) }
    singleOf(::TransferRepositoryImpl)
    single<TransferRepository> { GuardedTransfers(get<TransferRepositoryImpl>(), get()) }
    singleOf(::BackupRepositoryImpl) bind BackupRepository::class
    singleOf(::ExclusionRepositoryImpl) bind ExclusionRepository::class
    singleOf(::TelegramAuthRepositoryImpl) bind TelegramAuthRepository::class
    singleOf(::TelegramSession)
    single { SpeedGate() }
    singleOf(::ProxyRepositoryImpl) bind ProxyRepository::class
    singleOf(::SyncRepositoryImpl) bind SyncRepository::class
    single<ChannelRepository> {
        ChannelRepositoryImpl(
            get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
            clearAppData = { chatId -> get<AppDataBackup>().clear(chatId) }
        )
    }
    singleOf(::CacheRepositoryImpl) bind CacheRepository::class
    singleOf(::KeyBackupRepositoryImpl) bind KeyBackupRepository::class
    singleOf(::PlaybackPositionRepositoryImpl) bind PlaybackPositionRepository::class
}
