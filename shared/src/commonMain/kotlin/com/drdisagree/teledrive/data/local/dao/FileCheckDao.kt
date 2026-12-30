package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileCheckEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.domain.model.FileCheckResult
import kotlinx.coroutines.flow.Flow

@Dao
interface FileCheckDao {

    /** Never checked first, then the ones checked longest ago. */
    @Query(
        """SELECT files.* FROM files LEFT JOIN file_checks ON file_checks.fileId = files.id
            WHERE files.chatId = :chatId AND files.backupState = 'BACKED_UP' AND files.messageId IS NOT NULL
              AND files.trashedAt IS NULL AND COALESCE(file_checks.checkedAt, 0) < :before
            ORDER BY COALESCE(file_checks.checkedAt, 0) ASC, files.addedAt ASC LIMIT :limit"""
    )
    suspend fun due(chatId: Long, before: Long, limit: Int): List<FileEntity>

    @Query(
        """SELECT COUNT(*) FROM files
            WHERE chatId = :chatId AND backupState = 'BACKED_UP' AND messageId IS NOT NULL AND trashedAt IS NULL"""
    )
    suspend fun checkable(chatId: Long): Int

    @Query(
        """SELECT files.* FROM file_checks JOIN files ON files.id = file_checks.fileId
            WHERE file_checks.result = :result AND files.chatId = :chatId AND files.trashedAt IS NULL
            ORDER BY files.name COLLATE NOCASE ASC"""
    )
    fun observe(chatId: Long?, result: FileCheckResult): Flow<List<FileEntity>>

    @Query(
        """SELECT MAX(file_checks.checkedAt) FROM file_checks JOIN files ON files.id = file_checks.fileId
            WHERE files.chatId = :chatId"""
    )
    fun observeLastCheck(chatId: Long?): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(checks: List<FileCheckEntity>)

    @Query("DELETE FROM file_checks WHERE fileId IN (:fileIds)")
    suspend fun forgetFiles(fileIds: List<String>)
}
