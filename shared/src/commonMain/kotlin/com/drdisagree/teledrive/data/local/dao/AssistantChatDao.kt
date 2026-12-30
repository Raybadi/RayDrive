package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.AssistantChatEntity

@Dao
interface AssistantChatDao {

    @Query("SELECT * FROM assistant_chats ORDER BY updatedAt DESC")
    suspend fun all(): List<AssistantChatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chat: AssistantChatEntity)

    @Query("DELETE FROM assistant_chats WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM assistant_chats")
    suspend fun clear()
}
