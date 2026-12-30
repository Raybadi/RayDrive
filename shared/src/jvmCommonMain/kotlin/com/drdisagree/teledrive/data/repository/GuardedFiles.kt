package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.repository.FileRepository

/**
 * Stops changes to a drive the user may only look at, before anything on this device pretends they
 * worked. Stars, tags and the like stay possible, because they are the viewer's own and go nowhere.
 */
class GuardedFiles(
    private val inner: FileRepository,
    private val access: DriveAccess,
    private val locks: FolderLock
) : FileRepository by inner {

    override suspend fun fileIdsInTree(folderId: String): List<String> =
        if (locks.isClosed(folderId)) emptyList() else inner.fileIdsInTree(folderId)

    override suspend fun createFolder(parentId: String?, name: String): AppResult<DriveFolder> =
        access.writing { inner.createFolder(parentId, name) }

    override suspend fun renameFile(id: String, newName: String): AppResult<Unit> =
        access.writing { inner.renameFile(id, newName) }

    override suspend fun renameFolder(id: String, newName: String): AppResult<Unit> =
        access.writing { inner.renameFolder(id, newName) }

    override suspend fun moveFiles(ids: List<String>, targetFolderId: String?): AppResult<Unit> =
        access.writing { inner.moveFiles(ids, targetFolderId) }

    override suspend fun copyFiles(ids: List<String>, targetFolderId: String?): AppResult<Int> =
        access.writing { inner.copyFiles(ids, targetFolderId) }

    override suspend fun moveFolder(id: String, targetParentId: String?): AppResult<Unit> =
        access.writing { inner.moveFolder(id, targetParentId) }

    override suspend fun importLocalFile(localPath: String, folderId: String?, displayName: String?): AppResult<DriveFile> =
        access.writing { inner.importLocalFile(localPath, folderId, displayName) }

    override suspend fun saveNote(fileId: String?, folderId: String?, title: String, body: String): AppResult<String> =
        access.writing { inner.saveNote(fileId, folderId, title, body) }

    override suspend fun resolveImportFolder(relativePath: String, parentId: String?): String? =
        if (access.canWrite()) inner.resolveImportFolder(relativePath, parentId) else null
}
