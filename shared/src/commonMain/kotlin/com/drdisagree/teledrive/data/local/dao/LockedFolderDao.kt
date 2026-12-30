package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.LockedFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LockedFolderDao {

    @Query("SELECT folderId FROM locked_folders")
    fun observeIds(): Flow<List<String>>

    /** The locked folders with everything below them. */
    @Query("SELECT id FROM folders WHERE id IN $LOCKED_IDS")
    suspend fun treeIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(folder: LockedFolderEntity)

    @Query("DELETE FROM locked_folders WHERE folderId = :folderId")
    suspend fun remove(folderId: String)

    @Query("DELETE FROM locked_folders")
    suspend fun removeAll()
}
