package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.AutomationDao
import com.drdisagree.teledrive.data.local.entity.SmartFolderEntity
import com.drdisagree.teledrive.domain.model.SmartFolder
import com.drdisagree.teledrive.domain.repository.SmartFolderRepository
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SmartFolderRepositoryImpl(private val dao: AutomationDao) : SmartFolderRepository {

    override fun observeSmartFolders(): Flow<List<SmartFolder>> =
        dao.observeSmartFolders().map { rows -> rows.map { it.toDomain() } }

    override suspend fun smartFolder(id: String): SmartFolder? = dao.smartFolder(id)?.toDomain()

    override suspend fun save(folder: SmartFolder): SmartFolder {
        val before = folder.id.takeIf { it.isNotEmpty() }?.let { dao.smartFolder(it) }
        val row = SmartFolderEntity(
            id = folder.id.ifEmpty { UUID.randomUUID().toString() },
            name = folder.name.trim().take(MAX_NAME).ifEmpty { folder.query.take(MAX_NAME) },
            query = folder.query.trim(),
            category = folder.category,
            tag = folder.tag,
            createdAt = before?.createdAt ?: System.currentTimeMillis()
        )
        dao.upsert(row)
        return row.toDomain()
    }

    override suspend fun delete(id: String) = dao.deleteSmartFolder(id)

    private fun SmartFolderEntity.toDomain() = SmartFolder(id, name, query, category, tag)

    private companion object {
        const val MAX_NAME = 60
    }
}
