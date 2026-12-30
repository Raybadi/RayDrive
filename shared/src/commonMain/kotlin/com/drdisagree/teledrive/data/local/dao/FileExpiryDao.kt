package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileExpiryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileExpiryDao {

    @Query(
        """SELECT file_expiries.* FROM file_expiries JOIN files ON files.id = file_expiries.fileId
            WHERE files.trashedAt IS NULL AND files.chatId IS :chatId AND $FILES_NOT_LOCKED
            ORDER BY expiresAt"""
    )
    fun observe(chatId: Long?): Flow<List<FileExpiryEntity>>

    /** Of every drive, because time also passes for the ones that are not open. */
    @Query(
        """SELECT file_expiries.fileId FROM file_expiries JOIN files ON files.id = file_expiries.fileId
            WHERE files.trashedAt IS NULL AND expiresAt <= :now"""
    )
    suspend fun due(now: Long): List<String>

    @Query("SELECT expiresAt FROM file_expiries WHERE fileId = :fileId")
    fun observeOf(fileId: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(rows: List<FileExpiryEntity>)

    @Query("DELETE FROM file_expiries WHERE fileId IN (:fileIds)")
    suspend fun forget(fileIds: List<String>)

    /** A file thrown away by hand and brought back is wanted again, so its date goes with it. */
    @Query("DELETE FROM file_expiries WHERE fileId NOT IN (SELECT id FROM files WHERE trashedAt IS NULL)")
    suspend fun forgetGone()
}
