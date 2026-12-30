package com.drdisagree.teledrive.data.local.dao

import com.drdisagree.teledrive.data.local.entity.ShareLinkEntity
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.CloudJobEntity
import com.drdisagree.teledrive.data.local.entity.CloudMirrorEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.domain.model.CloudJobCounts
import com.drdisagree.teledrive.domain.model.CloudMirrorCounts
import com.drdisagree.teledrive.domain.model.CloudProvider
import kotlinx.coroutines.flow.Flow

@Dao
interface CloudDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addJobs(jobs: List<CloudJobEntity>)

    @Query("SELECT * FROM cloud_jobs WHERE failed = 0 ORDER BY createdAt ASC, id ASC LIMIT 1")
    suspend fun nextJob(): CloudJobEntity?

    @Query("SELECT COUNT(*) FROM cloud_jobs WHERE failed = 0")
    suspend fun waitingJobs(): Int

    @Query("SELECT * FROM cloud_jobs WHERE failed = 1 AND provider = :provider")
    suspend fun failedJobs(provider: CloudProvider): List<CloudJobEntity>

    @Query("SELECT * FROM cloud_jobs WHERE provider = :provider OR targetProvider = :provider")
    suspend fun jobsOf(provider: CloudProvider): List<CloudJobEntity>

    @Query("SELECT localPath FROM cloud_jobs WHERE localPath IS NOT NULL")
    suspend fun jobPaths(): List<String>

    @Query("UPDATE cloud_jobs SET failed = 1, error = :error WHERE id = :id")
    suspend fun failJob(id: String, error: String?)

    @Query("UPDATE cloud_jobs SET failed = 0, error = NULL WHERE provider = :provider")
    suspend fun retryJobs(provider: CloudProvider)

    @Query("DELETE FROM cloud_jobs WHERE id IN (:ids)")
    suspend fun deleteJobs(ids: List<String>)

    @Query(
        """SELECT COALESCE(SUM(failed = 0), 0) AS waiting, COALESCE(SUM(failed = 1), 0) AS failed
             FROM cloud_jobs WHERE provider = :provider"""
    )
    fun observeJobCounts(provider: CloudProvider): Flow<CloudJobCounts>

    /** Sealed and hidden files never leave Telegram, since the copy would undo that protection. */
    @Query(
        """WITH RECURSIVE $HIDDEN_TREE
           SELECT files.* FROM files
           LEFT JOIN cloud_mirror AS mirror
             ON mirror.fileId = files.id AND mirror.provider = :provider
           WHERE files.messageId IS NOT NULL AND files.trashedAt IS NULL AND files.chatId IS :chatId
             AND files.isEncrypted = 0 AND files.isHidden = 0
             AND (files.folderId IS NULL OR files.folderId NOT IN (SELECT id FROM hidden_folders))
             AND NOT (mirror.fileId IS NOT NULL AND mirror.sizeBytes = files.sizeBytes
                  AND (mirror.contentHash IS NULL OR files.contentHash IS NULL
                       OR mirror.contentHash = files.contentHash))
             AND files.id NOT IN (:skip)
           ORDER BY files.addedAt ASC, files.id ASC LIMIT 1"""
    )
    suspend fun nextUnmirrored(
        provider: CloudProvider,
        chatId: Long?,
        skip: List<String>
    ): FileEntity?

    @Query(
        """WITH RECURSIVE $HIDDEN_TREE
           SELECT COUNT(*) AS eligible, COALESCE(SUM((mirror.fileId IS NOT NULL AND mirror.sizeBytes = files.sizeBytes
                  AND (mirror.contentHash IS NULL OR files.contentHash IS NULL
                       OR mirror.contentHash = files.contentHash))), 0) AS copied
             FROM files
           LEFT JOIN cloud_mirror AS mirror
             ON mirror.fileId = files.id AND mirror.provider = :provider
           WHERE files.messageId IS NOT NULL AND files.trashedAt IS NULL AND files.chatId IS :chatId
             AND files.isEncrypted = 0 AND files.isHidden = 0
             AND (files.folderId IS NULL OR files.folderId NOT IN (SELECT id FROM hidden_folders))"""
    )
    fun observeMirrorCounts(provider: CloudProvider, chatId: Long?): Flow<CloudMirrorCounts>

    @Query("SELECT * FROM cloud_mirror WHERE fileId = :fileId AND provider = :provider")
    suspend fun mirrorOf(fileId: String, provider: CloudProvider): CloudMirrorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMirror(mirror: CloudMirrorEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: ShareLinkEntity)

    @Query("SELECT * FROM share_links WHERE fileId = :fileId")
    fun observeLinks(fileId: String): Flow<List<ShareLinkEntity>>

    @Query("SELECT * FROM share_links WHERE fileId = :fileId AND provider = :provider")
    suspend fun linkOf(fileId: String, provider: CloudProvider): ShareLinkEntity?

    @Query("DELETE FROM share_links WHERE fileId = :fileId AND provider = :provider")
    suspend fun deleteLink(fileId: String, provider: CloudProvider)

    @Query("DELETE FROM share_links WHERE provider = :provider")
    suspend fun clearLinks(provider: CloudProvider)

    @Query("DELETE FROM cloud_mirror WHERE provider = :provider")
    suspend fun clearMirror(provider: CloudProvider)
}
