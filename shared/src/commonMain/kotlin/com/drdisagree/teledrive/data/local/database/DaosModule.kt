package com.drdisagree.teledrive.data.local.database

import org.koin.dsl.module

val daosModule = module {
    single { get<TeleDriveDatabase>().storageChannelDao() }
    single { get<TeleDriveDatabase>().fileDao() }
    single { get<TeleDriveDatabase>().folderDao() }
    single { get<TeleDriveDatabase>().transferDao() }
    single { get<TeleDriveDatabase>().backupDao() }
    single { get<TeleDriveDatabase>().exclusionDao() }
    single { get<TeleDriveDatabase>().thumbnailDao() }
    single { get<TeleDriveDatabase>().cacheDao() }
    single { get<TeleDriveDatabase>().pendingDeleteDao() }
    single { get<TeleDriveDatabase>().filePartDao() }
    single { get<TeleDriveDatabase>().proxyDao() }
    single { get<TeleDriveDatabase>().folderTombstoneDao() }
    single { get<TeleDriveDatabase>().playbackPositionDao() }
    single { get<TeleDriveDatabase>().captionOverrideDao() }
    single { get<TeleDriveDatabase>().cloudDao() }
    single { get<TeleDriveDatabase>().tagDao() }
    single { get<TeleDriveDatabase>().fileVersionDao() }
    single { get<TeleDriveDatabase>().fileTextDao() }
    single { get<TeleDriveDatabase>().playlistDao() }
    single { get<TeleDriveDatabase>().assistantChatDao() }
    single { get<TeleDriveDatabase>().automationDao() }
    single { get<TeleDriveDatabase>().photoPlaceDao() }
    single { get<TeleDriveDatabase>().photoInsightDao() }
    single { get<TeleDriveDatabase>().appDataDao() }
    single { get<TeleDriveDatabase>().fileCheckDao() }
    single { get<TeleDriveDatabase>().activityDao() }
    single { get<TeleDriveDatabase>().fileExpiryDao() }
    single { get<TeleDriveDatabase>().lockedFolderDao() }
    single { get<TeleDriveDatabase>().syncPairDao() }
    single { get<TeleDriveDatabase>().assistantTaskDao() }
    single { get<TeleDriveDatabase>().assistantMemoryDao() }
    single { get<TeleDriveDatabase>().faceDao() }
}
