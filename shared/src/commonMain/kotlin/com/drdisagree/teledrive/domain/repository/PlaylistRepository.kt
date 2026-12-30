package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.Playlist
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {

    fun observePlaylists(): Flow<List<Playlist>>

    fun observeTracks(id: String): Flow<List<DriveFile>>

    suspend fun name(id: String): String?

    /** Returns the id of the playlist, reusing one that already has this name. */
    suspend fun create(name: String): String

    suspend fun rename(id: String, name: String)

    suspend fun delete(id: String)

    suspend fun add(id: String, fileIds: List<String>)

    suspend fun remove(id: String, fileIds: List<String>)

    suspend fun reorder(id: String, fileIds: List<String>)
}
