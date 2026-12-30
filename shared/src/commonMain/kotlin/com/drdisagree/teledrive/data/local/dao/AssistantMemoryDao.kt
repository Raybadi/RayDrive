package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.AssistantMemoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AssistantMemoryDao {

    @Query("SELECT * FROM assistant_memories ORDER BY id")
    fun observe(): Flow<List<AssistantMemoryEntity>>

    @Query("SELECT * FROM assistant_memories ORDER BY id")
    suspend fun all(): List<AssistantMemoryEntity>

    @Insert
    suspend fun add(memory: AssistantMemoryEntity): Long

    @Query("DELETE FROM assistant_memories WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("DELETE FROM assistant_memories")
    suspend fun clear()
}
