package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query(
        """SELECT playlists.id AS id, playlists.name AS name,
                  (SELECT COUNT(*) FROM playlist_items
                     JOIN files ON files.id = playlist_items.fileId AND files.trashedAt IS NULL
                    WHERE playlist_items.playlistId = playlists.id) AS trackCount
             FROM playlists ORDER BY playlists.name COLLATE NOCASE ASC"""
    )
    fun observeAll(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun byId(id: String): PlaylistEntity?

    @Query(
        """SELECT files.* FROM playlist_items JOIN files ON files.id = playlist_items.fileId
           WHERE playlist_items.playlistId = :id AND files.trashedAt IS NULL
           ORDER BY playlist_items.position ASC"""
    )
    fun observeTracks(id: String): Flow<List<FileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlistId = :id")
    suspend fun lastPosition(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItems(items: List<PlaylistItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE playlistId = :id AND fileId IN (:fileIds)")
    suspend fun removeItems(id: String, fileIds: List<String>)

    @Query("DELETE FROM playlist_items WHERE fileId IN (:fileIds)")
    suspend fun forgetFiles(fileIds: List<String>)

    @Query("DELETE FROM playlist_items WHERE playlistId = :id")
    suspend fun clear(id: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deleteRow(id: String)

    @Transaction
    suspend fun delete(id: String) {
        clear(id)
        deleteRow(id)
    }

    @Transaction
    suspend fun append(id: String, fileIds: List<String>) {
        val start = lastPosition(id) + 1
        addItems(fileIds.mapIndexed { index, fileId -> PlaylistItemEntity(id, fileId, start + index) })
    }
}
