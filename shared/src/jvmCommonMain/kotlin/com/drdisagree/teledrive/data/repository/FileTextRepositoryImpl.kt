package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.FileTextDao
import com.drdisagree.teledrive.data.local.entity.FileTextEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
class FileTextRepositoryImpl(
    private val dao: FileTextDao,
    private val activeChannel: ActiveChannel
) : FileTextRepository {

    override fun observeReadCount(): Flow<Int> =
        activeChannel.observe().flatMapLatest(dao::observeReadCount)

    override suspend fun textOf(fileId: String): String? =
        dao.byId(fileId)?.text?.takeIf { it.isNotBlank() }

    /** An empty text is stored too, so a photo without words is not read again. */
    override suspend fun save(fileId: String, text: String) =
        dao.upsert(FileTextEntity(fileId, text.trim().take(MAX_TEXT), System.currentTimeMillis()))

    override suspend fun unreadPhotos(limit: Int, skip: List<String>): List<DriveFile> =
        dao.unreadPhotos(activeChannel.id(), limit, skip).map { it.toDomain() }

    override suspend fun clear() = dao.clear()

    private companion object {
        const val MAX_TEXT = 100_000
    }
}
