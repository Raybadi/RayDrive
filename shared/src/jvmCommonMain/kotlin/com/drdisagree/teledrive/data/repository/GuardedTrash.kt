package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.domain.repository.TrashRepository

/** The trash of a drive that can only be read, or of a folder that is still locked, stays as it is. */
class GuardedTrash(
    private val inner: TrashRepository,
    private val access: DriveAccess,
    private val locks: FolderLock
) : TrashRepository by inner {

    override suspend fun moveFilesToTrash(ids: List<String>): AppResult<Unit> =
        access.writing { inner.moveFilesToTrash(ids) }

    /** The trash shows what is inside a folder, so throwing one away must not be a way around its lock. */
    override suspend fun moveFolderToTrash(id: String): AppResult<Unit> = access.writing {
        if (locks.isClosed(id)) AppResult.Failure(AppError.FolderLocked) else inner.moveFolderToTrash(id)
    }

    override suspend fun restoreFiles(ids: List<String>): AppResult<Unit> = access.writing { inner.restoreFiles(ids) }

    override suspend fun restoreFolder(id: String): AppResult<Unit> = access.writing { inner.restoreFolder(id) }

    override suspend fun deleteFilesPermanently(ids: List<String>): AppResult<Unit> =
        access.writing { inner.deleteFilesPermanently(ids) }

    override suspend fun deleteFolderPermanently(id: String): AppResult<Unit> =
        access.writing { inner.deleteFolderPermanently(id) }

    override suspend fun emptyTrash(): AppResult<Unit> = access.writing { inner.emptyTrash() }
}
