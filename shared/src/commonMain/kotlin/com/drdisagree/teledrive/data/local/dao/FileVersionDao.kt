package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileVersionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileVersionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(version: FileVersionEntity)

    @Query("SELECT * FROM file_versions WHERE fileId = :fileId ORDER BY modifiedAt DESC, messageId DESC")
    fun observeOf(fileId: String): Flow<List<FileVersionEntity>>

    @Query("SELECT * FROM file_versions WHERE fileId = :fileId ORDER BY modifiedAt DESC, messageId DESC")
    suspend fun of(fileId: String): List<FileVersionEntity>

    @Query("SELECT * FROM file_versions WHERE fileId IN (:fileIds)")
    suspend fun ofAll(fileIds: List<String>): List<FileVersionEntity>

    @Query("SELECT * FROM file_versions WHERE chatId = :chatId AND messageId = :messageId")
    suspend fun byMessage(chatId: Long, messageId: Long): FileVersionEntity?

    @Query("SELECT messageId FROM file_versions WHERE chatId = :chatId")
    suspend fun messageIdsIn(chatId: Long): List<Long>

    @Query("SELECT * FROM file_versions WHERE captionPending = 1 AND chatId = :chatId")
    suspend fun captionPending(chatId: Long): List<FileVersionEntity>

    @Query("UPDATE file_versions SET captionPending = 0 WHERE chatId = :chatId AND messageId = :messageId")
    suspend fun captionPublished(chatId: Long, messageId: Long)

    @Query("DELETE FROM file_versions WHERE chatId = :chatId AND messageId IN (:messageIds)")
    suspend fun delete(chatId: Long, messageIds: List<Long>)

    @Query("DELETE FROM file_versions WHERE fileId IN (:fileIds)")
    suspend fun deleteOf(fileIds: List<String>)

    @Query("DELETE FROM file_versions WHERE chatId = :chatId")
    suspend fun deleteInChat(chatId: Long)
}
