package com.drdisagree.teledrive.data.local.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import com.drdisagree.teledrive.data.local.dao.ActivityDao
import com.drdisagree.teledrive.data.local.dao.AppDataDao
import com.drdisagree.teledrive.data.local.dao.AssistantChatDao
import com.drdisagree.teledrive.data.local.dao.AssistantMemoryDao
import com.drdisagree.teledrive.data.local.dao.AssistantTaskDao
import com.drdisagree.teledrive.data.local.dao.AutomationDao
import com.drdisagree.teledrive.data.local.dao.BackupDao
import com.drdisagree.teledrive.data.local.dao.CacheDao
import com.drdisagree.teledrive.data.local.dao.CaptionOverrideDao
import com.drdisagree.teledrive.data.local.dao.CloudDao
import com.drdisagree.teledrive.data.local.dao.ExclusionDao
import com.drdisagree.teledrive.data.local.dao.FaceDao
import com.drdisagree.teledrive.data.local.dao.FileCheckDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FileExpiryDao
import com.drdisagree.teledrive.data.local.dao.FilePartDao
import com.drdisagree.teledrive.data.local.dao.FileTextDao
import com.drdisagree.teledrive.data.local.dao.FileVersionDao
import com.drdisagree.teledrive.data.local.dao.FolderDao
import com.drdisagree.teledrive.data.local.dao.FolderTombstoneDao
import com.drdisagree.teledrive.data.local.dao.LockedFolderDao
import com.drdisagree.teledrive.data.local.dao.PendingDeleteDao
import com.drdisagree.teledrive.data.local.dao.PhotoInsightDao
import com.drdisagree.teledrive.data.local.dao.PhotoPlaceDao
import com.drdisagree.teledrive.data.local.dao.PlaybackPositionDao
import com.drdisagree.teledrive.data.local.dao.PlaylistDao
import com.drdisagree.teledrive.data.local.dao.ProxyDao
import com.drdisagree.teledrive.data.local.dao.StorageChannelDao
import com.drdisagree.teledrive.data.local.dao.SyncPairDao
import com.drdisagree.teledrive.data.local.dao.TagDao
import com.drdisagree.teledrive.data.local.dao.ThumbnailDao
import com.drdisagree.teledrive.data.local.dao.TransferDao
import com.drdisagree.teledrive.data.local.entity.ActivityEntity
import com.drdisagree.teledrive.data.local.entity.AssistantChatEntity
import com.drdisagree.teledrive.data.local.entity.AssistantMemoryEntity
import com.drdisagree.teledrive.data.local.entity.AssistantTaskEntity
import com.drdisagree.teledrive.data.local.entity.BackupRecordEntity
import com.drdisagree.teledrive.data.local.entity.BackupSessionEntity
import com.drdisagree.teledrive.data.local.entity.CacheEntryEntity
import com.drdisagree.teledrive.data.local.entity.CaptionOverrideEntity
import com.drdisagree.teledrive.data.local.entity.CloudJobEntity
import com.drdisagree.teledrive.data.local.entity.CloudMirrorEntity
import com.drdisagree.teledrive.data.local.entity.ExclusionEntity
import com.drdisagree.teledrive.data.local.entity.FaceEntity
import com.drdisagree.teledrive.data.local.entity.FaceScanEntity
import com.drdisagree.teledrive.data.local.entity.FileCheckEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FileExpiryEntity
import com.drdisagree.teledrive.data.local.entity.FilePartEntity
import com.drdisagree.teledrive.data.local.entity.FileRuleEntity
import com.drdisagree.teledrive.data.local.entity.FileTextEntity
import com.drdisagree.teledrive.data.local.entity.FileVersionEntity
import com.drdisagree.teledrive.data.local.entity.FolderEntity
import com.drdisagree.teledrive.data.local.entity.FolderTombstoneEntity
import com.drdisagree.teledrive.data.local.entity.LockedFolderEntity
import com.drdisagree.teledrive.data.local.entity.PendingDeleteEntity
import com.drdisagree.teledrive.data.local.entity.PersonEntity
import com.drdisagree.teledrive.data.local.entity.PhotoLabelEntity
import com.drdisagree.teledrive.data.local.entity.PhotoLookEntity
import com.drdisagree.teledrive.data.local.entity.PhotoPlaceEntity
import com.drdisagree.teledrive.data.local.entity.PlaybackPositionEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistItemEntity
import com.drdisagree.teledrive.data.local.entity.ProxyEntity
import com.drdisagree.teledrive.data.local.entity.ReminderEntity
import com.drdisagree.teledrive.data.local.entity.ShareLinkEntity
import com.drdisagree.teledrive.data.local.entity.SmartFolderEntity
import com.drdisagree.teledrive.data.local.entity.StorageChannelEntity
import com.drdisagree.teledrive.data.local.entity.SyncItemEntity
import com.drdisagree.teledrive.data.local.entity.SyncPairEntity
import com.drdisagree.teledrive.data.local.entity.TagEntity
import com.drdisagree.teledrive.data.local.entity.ThumbnailEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity

@Database(
    entities = [
        FileEntity::class,
        FolderEntity::class,
        TransferEntity::class,
        BackupSessionEntity::class,
        BackupRecordEntity::class,
        ExclusionEntity::class,
        ThumbnailEntity::class,
        CacheEntryEntity::class,
        StorageChannelEntity::class,
        PendingDeleteEntity::class,
        FilePartEntity::class,
        ProxyEntity::class,
        FolderTombstoneEntity::class,
        PlaybackPositionEntity::class,
        CaptionOverrideEntity::class,
        CloudJobEntity::class,
        CloudMirrorEntity::class,
        TagEntity::class,
        FileVersionEntity::class,
        FileTextEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        ShareLinkEntity::class,
        AssistantChatEntity::class,
        SmartFolderEntity::class,
        FileRuleEntity::class,
        ReminderEntity::class,
        PhotoPlaceEntity::class,
        PhotoLabelEntity::class,
        PhotoLookEntity::class,
        FileCheckEntity::class,
        ActivityEntity::class,
        FileExpiryEntity::class,
        LockedFolderEntity::class,
        SyncPairEntity::class,
        SyncItemEntity::class,
        AssistantTaskEntity::class,
        AssistantMemoryEntity::class,
        FaceScanEntity::class,
        FaceEntity::class,
        PersonEntity::class
    ],
    version = 36,
    exportSchema = true
)
@ConstructedBy(TeleDriveDatabaseConstructor::class)
abstract class TeleDriveDatabase : RoomDatabase() {
    abstract fun fileDao(): FileDao
    abstract fun folderDao(): FolderDao
    abstract fun transferDao(): TransferDao
    abstract fun backupDao(): BackupDao
    abstract fun exclusionDao(): ExclusionDao
    abstract fun thumbnailDao(): ThumbnailDao
    abstract fun cacheDao(): CacheDao
    abstract fun storageChannelDao(): StorageChannelDao
    abstract fun pendingDeleteDao(): PendingDeleteDao
    abstract fun filePartDao(): FilePartDao
    abstract fun proxyDao(): ProxyDao
    abstract fun folderTombstoneDao(): FolderTombstoneDao
    abstract fun playbackPositionDao(): PlaybackPositionDao
    abstract fun captionOverrideDao(): CaptionOverrideDao
    abstract fun cloudDao(): CloudDao
    abstract fun tagDao(): TagDao
    abstract fun fileVersionDao(): FileVersionDao
    abstract fun fileTextDao(): FileTextDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun assistantChatDao(): AssistantChatDao
    abstract fun automationDao(): AutomationDao
    abstract fun photoPlaceDao(): PhotoPlaceDao

    abstract fun photoInsightDao(): PhotoInsightDao

    abstract fun appDataDao(): AppDataDao
    abstract fun fileCheckDao(): FileCheckDao
    abstract fun activityDao(): ActivityDao
    abstract fun fileExpiryDao(): FileExpiryDao
    abstract fun lockedFolderDao(): LockedFolderDao
    abstract fun syncPairDao(): SyncPairDao
    abstract fun assistantTaskDao(): AssistantTaskDao
    abstract fun assistantMemoryDao(): AssistantMemoryDao
    abstract fun faceDao(): FaceDao

    companion object {
        const val NAME = "teledrive.db"
    }
}
