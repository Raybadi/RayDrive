package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.domain.model.SmartFolder
import kotlinx.coroutines.flow.Flow

interface SmartFolderRepository {

    fun observeSmartFolders(): Flow<List<SmartFolder>>

    suspend fun smartFolder(id: String): SmartFolder?

    /** An empty [SmartFolder.id] makes a new one. */
    suspend fun save(folder: SmartFolder): SmartFolder

    suspend fun delete(id: String)
}
