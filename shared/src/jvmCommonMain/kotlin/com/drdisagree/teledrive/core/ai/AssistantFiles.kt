package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.repository.FileRepository

/**
 * What the assistant can reach. An id it learned earlier must not open something that was locked since,
 * so files in locked folders are simply not there until the user opens the folder.
 */
class AssistantFiles(private val inner: FileRepository, private val locks: FolderLock) : FileRepository by inner {

    private suspend fun isAway(folderId: String?) = !locks.open.value && locks.covers(folderId)

    override suspend fun getFile(id: String): DriveFile? = inner.getFile(id)?.takeUnless { isAway(it.folderId) }

    override suspend fun getFiles(ids: List<String>): List<DriveFile> = inner.getFiles(ids).filterNot { isAway(it.folderId) }

    override suspend fun filesByIds(ids: List<String>): List<DriveFile> = inner.filesByIds(ids).filterNot { isAway(it.folderId) }

    override suspend fun getFolder(id: String): DriveFolder? = inner.getFolder(id)?.takeUnless { isAway(it.id) }

    override suspend fun readNote(fileId: String): AppResult<String> =
        if (getFile(fileId) == null) AppResult.Failure(AppError.NotFound) else inner.readNote(fileId)
}
