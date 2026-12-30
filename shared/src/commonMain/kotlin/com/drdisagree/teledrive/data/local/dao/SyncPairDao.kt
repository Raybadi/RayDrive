package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.SyncItemEntity
import com.drdisagree.teledrive.data.local.entity.SyncPairEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncPairDao {

    @Query("SELECT * FROM sync_pairs WHERE chatId IS :chatId ORDER BY createdAt")
    fun observe(chatId: Long?): Flow<List<SyncPairEntity>>

    @Query("SELECT * FROM sync_pairs ORDER BY createdAt")
    fun observeAll(): Flow<List<SyncPairEntity>>

    @Query("SELECT * FROM sync_pairs WHERE id = :id")
    suspend fun byId(id: String): SyncPairEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(pair: SyncPairEntity)

    @Query("UPDATE sync_pairs SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query(
        """UPDATE sync_pairs SET lastRunAt = :at, problem = :problem, heldLocal = :heldLocal,
            heldDrive = :heldDrive WHERE id = :id"""
    )
    suspend fun finished(id: String, at: Long, problem: String?, heldLocal: Int, heldDrive: Int)

    @Query("DELETE FROM sync_pairs WHERE id = :id")
    suspend fun remove(id: String)

    @Query("SELECT * FROM sync_items WHERE pairId = :pairId")
    suspend fun items(pairId: String): List<SyncItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun remember(item: SyncItemEntity)

    @Query("DELETE FROM sync_items WHERE pairId = :pairId AND path = :path")
    suspend fun forget(pairId: String, path: String)

    @Query("DELETE FROM sync_items WHERE pairId = :pairId")
    suspend fun forgetAll(pairId: String)
}
