package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.PlaylistDao
import com.drdisagree.teledrive.data.local.entity.PlaylistEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistItemEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.Playlist
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class PlaylistRepositoryImpl(private val dao: PlaylistDao) : PlaylistRepository {

    override fun observePlaylists(): Flow<List<Playlist>> =
        dao.observeAll().map { rows -> rows.map { Playlist(it.id, it.name, it.trackCount) } }

    override fun observeTracks(id: String): Flow<List<DriveFile>> =
        dao.observeTracks(id).map { rows -> rows.map { it.toDomain() } }

    override suspend fun name(id: String): String? = dao.byId(id)?.name

    override suspend fun create(name: String): String {
        val clean = name.trim().take(MAX_NAME).ifEmpty { DEFAULT_NAME }
        dao.observeAll().first().firstOrNull { it.name.equals(clean, ignoreCase = true) }
            ?.let { return it.id }
        val playlist = PlaylistEntity(UUID.randomUUID().toString(), clean, System.currentTimeMillis())
        dao.upsert(playlist)
        return playlist.id
    }

    override suspend fun rename(id: String, name: String) {
        name.trim().take(MAX_NAME).takeIf { it.isNotEmpty() }?.let { dao.rename(id, it) }
    }

    override suspend fun delete(id: String) = dao.delete(id)

    override suspend fun add(id: String, fileIds: List<String>) = dao.append(id, fileIds)

    override suspend fun remove(id: String, fileIds: List<String>) = dao.removeItems(id, fileIds)

    override suspend fun reorder(id: String, fileIds: List<String>) =
        dao.replaceItems(fileIds.mapIndexed { index, fileId -> PlaylistItemEntity(id, fileId, index) })

    private companion object {
        const val MAX_NAME = 60
        const val DEFAULT_NAME = "Playlist"
    }
}
