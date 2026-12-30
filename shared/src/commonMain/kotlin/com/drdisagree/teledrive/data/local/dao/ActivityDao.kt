package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.ActivityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {

    @Query("SELECT * FROM activities WHERE chatId IS :chatId ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observe(chatId: Long?, limit: Int): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun byId(id: Long): ActivityEntity?

    @Query("SELECT * FROM activities WHERE chatId IS :chatId ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun latest(chatId: Long?): ActivityEntity?

    @Insert
    suspend fun add(activity: ActivityEntity): Long

    @Query("UPDATE activities SET count = count + 1, createdAt = :at WHERE id = :id")
    suspend fun addOneTo(id: Long, at: Long)

    @Query("UPDATE activities SET undoneAt = :at WHERE id = :id")
    suspend fun markUndone(id: Long, at: Long)

    @Query("DELETE FROM activities WHERE chatId IS :chatId")
    suspend fun clear(chatId: Long?)

    @Query(
        """DELETE FROM activities WHERE createdAt < :before
            OR id NOT IN (SELECT id FROM activities ORDER BY createdAt DESC, id DESC LIMIT :keep)"""
    )
    suspend fun trim(before: Long, keep: Int)
}
