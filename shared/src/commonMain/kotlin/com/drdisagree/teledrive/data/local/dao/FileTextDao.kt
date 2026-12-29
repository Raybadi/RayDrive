package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FileTextEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileTextDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(text: FileTextEntity)

    @Query("SELECT * FROM file_texts WHERE fileId = :fileId")
    suspend fun byId(fileId: String): FileTextEntity?

    /** Photos with a copy on this device that were never read, newest first. */
    @Query(
        """SELECT files.* FROM files LEFT JOIN file_texts ON file_texts.fileId = files.id
           WHERE file_texts.fileId IS NULL AND files.category = 'IMAGE' AND files.localPath IS NOT NULL
             AND files.trashedAt IS NULL AND files.chatId IS :chatId AND files.id NOT IN (:skip)
           ORDER BY files.addedAt DESC LIMIT :limit"""
    )
    suspend fun unreadPhotos(chatId: Long?, limit: Int, skip: List<String>): List<FileEntity>

    @Query(
        """SELECT COUNT(*) FROM file_texts JOIN files ON files.id = file_texts.fileId
           WHERE files.trashedAt IS NULL AND files.category = 'IMAGE' AND files.chatId IS :chatId"""
    )
    fun observeReadCount(chatId: Long?): Flow<Int>

    @Query("DELETE FROM file_texts WHERE fileId IN (:fileIds)")
    suspend fun deleteOf(fileIds: List<String>)

    @Query("DELETE FROM file_texts")
    suspend fun clear()
}
