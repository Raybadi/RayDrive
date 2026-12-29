package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun all(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tag: TagEntity)

    @Query("DELETE FROM tags WHERE name = :name")
    suspend fun delete(name: String)

    /** The packed tag column of every file that has one; see [com.drdisagree.teledrive.domain.model.Tags]. */
    @Query("SELECT tags FROM files WHERE tags != '' AND trashedAt IS NULL AND chatId IS :chatId")
    fun observeUsed(chatId: Long?): Flow<List<String>>

    @Query("SELECT id FROM files WHERE tags LIKE :pattern ESCAPE '\\'")
    suspend fun fileIdsMatching(pattern: String): List<String>

    @Query("UPDATE files SET tags = :tags WHERE id = :id")
    suspend fun setFileTags(id: String, tags: String)
}
