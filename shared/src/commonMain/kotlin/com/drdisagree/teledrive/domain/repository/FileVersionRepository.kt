package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.FileVersion
import kotlinx.coroutines.flow.Flow

interface FileVersionRepository {

    fun observeVersions(fileId: String): Flow<List<FileVersion>>

    suspend fun versions(fileId: String): List<FileVersion>

    /** Files Telegram stores in several messages keep no history. */
    suspend fun canReplace(fileId: String): Boolean

    /** Makes [localPath] the current content; the caller still queues the upload. */
    suspend fun replaceContent(fileId: String, localPath: String): AppResult<Unit>

    /** Swaps the current content with an earlier one without moving any data. */
    suspend fun restore(fileId: String, messageId: Long): AppResult<Unit>

    suspend fun deleteVersion(fileId: String, messageId: Long): AppResult<Unit>
}
