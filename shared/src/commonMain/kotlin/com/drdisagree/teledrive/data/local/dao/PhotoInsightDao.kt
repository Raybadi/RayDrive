package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.PhotoLabelEntity
import com.drdisagree.teledrive.data.local.entity.PhotoLookEntity
import kotlinx.coroutines.flow.Flow

/** What the app worked out about photos by looking at them on this device. */
@Dao
interface PhotoInsightDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(labels: PhotoLabelEntity)

    @Query(
        """SELECT * FROM files
            WHERE category = 'IMAGE' AND localPath IS NOT NULL AND trashedAt IS NULL AND chatId IS :chatId
              AND $FILES_NOT_LOCKED
              AND id NOT IN (SELECT fileId FROM photo_labels) AND id NOT IN (:skip)
            ORDER BY addedAt DESC LIMIT :limit"""
    )
    suspend fun unlabelled(chatId: Long?, limit: Int, skip: List<String>): List<FileEntity>

    @Query(
        """SELECT COUNT(*) FROM photo_labels JOIN files ON files.id = photo_labels.fileId
            WHERE files.trashedAt IS NULL AND files.chatId IS :chatId"""
    )
    fun observeLabelledCount(chatId: Long?): Flow<Int>

    @Query("DELETE FROM photo_labels")
    suspend fun clearLabels()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(look: PhotoLookEntity)

    @Query(
        """SELECT * FROM files
            WHERE category = 'IMAGE' AND trashedAt IS NULL AND isHidden = 0 AND chatId IS :chatId
              AND $FILES_NOT_LOCKED
              AND id NOT IN (SELECT fileId FROM photo_looks) AND id NOT IN (:skip)
            ORDER BY createdAt DESC LIMIT :limit"""
    )
    suspend fun unseen(chatId: Long?, limit: Int, skip: List<String>): List<FileEntity>

    @Query(
        """SELECT photo_looks.* FROM photo_looks JOIN files ON files.id = photo_looks.fileId
            WHERE files.trashedAt IS NULL AND files.isHidden = 0 AND files.chatId IS :chatId
              AND $FILES_NOT_LOCKED"""
    )
    fun observeLooks(chatId: Long?): Flow<List<PhotoLookEntity>>

    @Query("DELETE FROM photo_labels WHERE fileId IN (:fileIds)")
    suspend fun forgetLabels(fileIds: List<String>)

    @Query("DELETE FROM photo_looks WHERE fileId IN (:fileIds)")
    suspend fun forgetLooks(fileIds: List<String>)
}
