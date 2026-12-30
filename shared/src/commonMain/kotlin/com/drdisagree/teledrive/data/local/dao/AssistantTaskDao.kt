package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.AssistantTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AssistantTaskDao {

    @Query("SELECT * FROM assistant_tasks ORDER BY createdAt")
    fun observe(): Flow<List<AssistantTaskEntity>>

    @Query("SELECT * FROM assistant_tasks WHERE id = :id")
    suspend fun byId(id: String): AssistantTaskEntity?

    @Query("SELECT * FROM assistant_tasks WHERE enabled = 1 AND nextRunAt <= :now ORDER BY nextRunAt")
    suspend fun due(now: Long): List<AssistantTaskEntity>

    @Query("SELECT MIN(nextRunAt) FROM assistant_tasks WHERE enabled = 1")
    fun observeNext(): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(task: AssistantTaskEntity)

    @Query("DELETE FROM assistant_tasks WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM assistant_tasks")
    suspend fun clear()
}
