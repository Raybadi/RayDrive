package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.domain.model.DriveFile
import kotlinx.coroutines.flow.Flow

/** Words found inside photos, kept on this device so search can use them. */
interface FileTextRepository {

    fun observeReadCount(): Flow<Int>

    suspend fun textOf(fileId: String): String?

    suspend fun save(fileId: String, text: String)

    suspend fun unreadPhotos(limit: Int, skip: List<String>): List<DriveFile>

    suspend fun clear()
}
