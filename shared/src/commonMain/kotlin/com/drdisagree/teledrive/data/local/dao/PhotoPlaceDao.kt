package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.PhotoPlaceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoPlaceDao {

    @Query(
        """SELECT photo_places.* FROM photo_places
             JOIN files ON files.id = photo_places.fileId
            WHERE photo_places.latitude IS NOT NULL AND files.chatId IS :chatId
              AND files.trashedAt IS NULL AND files.isHidden = 0
              AND $FILES_NOT_LOCKED"""
    )
    fun observePlaces(chatId: Long?): Flow<List<PhotoPlaceEntity>>

    @Query(
        """SELECT * FROM files
            WHERE category = 'IMAGE' AND trashedAt IS NULL AND isHidden = 0 AND chatId IS :chatId
              AND $FILES_NOT_LOCKED
              AND (:localOnly = 0 OR localPath IS NOT NULL)
              AND id NOT IN (SELECT fileId FROM photo_places)
              AND id NOT IN (:skip)
            ORDER BY createdAt DESC LIMIT :limit"""
    )
    suspend fun unread(chatId: Long?, localOnly: Boolean, skip: List<String>, limit: Int): List<FileEntity>

    @Query(
        """SELECT COUNT(*) FROM files
            WHERE category = 'IMAGE' AND trashedAt IS NULL AND isHidden = 0 AND chatId IS :chatId
              AND $FILES_NOT_LOCKED
              AND id NOT IN (SELECT fileId FROM photo_places)"""
    )
    fun observeUnreadCount(chatId: Long?): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: PhotoPlaceEntity)

    @Query("DELETE FROM photo_places WHERE fileId IN (:fileIds)")
    suspend fun forgetFiles(fileIds: List<String>)
}
