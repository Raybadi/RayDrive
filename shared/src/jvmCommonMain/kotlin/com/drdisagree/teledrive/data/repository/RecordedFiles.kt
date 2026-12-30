package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.ActivityKind
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.repository.FileRepository

/** Notes every change that worked, together with what is needed to take it back. */
class RecordedFiles(
    private val inner: FileRepository,
    private val log: ActivityLog
) : FileRepository by inner {

    private suspend fun folderName(id: String?): String? = id?.let { inner.getFolder(it)?.name }

    private inline fun <T> AppResult<T>.onDone(note: (T) -> Unit): AppResult<T> {
        if (this is AppResult.Success) note(value)
        return this
    }

    override suspend fun createFolder(parentId: String?, name: String): AppResult<DriveFolder> =
        inner.createFolder(parentId, name).onDone { log.add(ActivityKind.FOLDER_CREATED, it.name, folderId = parentId) }

    override suspend fun renameFile(id: String, newName: String): AppResult<Unit> {
        val before = inner.getFile(id)
        return inner.renameFile(id, newName).onDone {
            val after = inner.getFile(id)
            if (before != null && after != null && before.name != after.name) {
                val undo = ActivityLog.Undo(files = listOf(id), name = before.name)
                log.add(ActivityKind.RENAMED, after.name, detail = before.name, folderId = before.folderId, undo = undo)
            }
        }
    }

    override suspend fun renameFolder(id: String, newName: String): AppResult<Unit> {
        val before = inner.getFolder(id)
        return inner.renameFolder(id, newName).onDone {
            if (before != null && before.name != newName) {
                val undo = ActivityLog.Undo(folders = listOf(id), name = before.name)
                log.add(ActivityKind.RENAMED, newName, detail = before.name, folderId = before.parentId, undo = undo)
            }
        }
    }

    override suspend fun moveFiles(ids: List<String>, targetFolderId: String?): AppResult<Unit> {
        val before = inner.filesByIds(ids).filter { it.folderId != targetFolderId }
        return inner.moveFiles(ids, targetFolderId).onDone {
            val undo = ActivityLog.Undo(places = before.groupBy({ it.folderId.orEmpty() }, { it.id }))
            before.firstOrNull()?.let {
                log.add(ActivityKind.MOVED, it.name, before.size, folderName(targetFolderId), it.folderId ?: targetFolderId, undo)
            }
        }
    }

    override suspend fun moveFolder(id: String, targetParentId: String?): AppResult<Unit> {
        val before = inner.getFolder(id)
        return inner.moveFolder(id, targetParentId).onDone {
            if (before != null && before.parentId != targetParentId) {
                val undo = ActivityLog.Undo(folders = listOf(id), places = mapOf(before.parentId.orEmpty() to listOf(id)))
                log.add(ActivityKind.MOVED, before.name, 1, folderName(targetParentId), before.parentId ?: targetParentId, undo)
            }
        }
    }

    override suspend fun copyFiles(ids: List<String>, targetFolderId: String?): AppResult<Int> {
        val first = ids.firstOrNull()?.let { inner.getFile(it) }
        return inner.copyFiles(ids, targetFolderId).onDone { copied ->
            first?.let { log.add(ActivityKind.COPIED, it.name, copied, folderName(targetFolderId), it.folderId ?: targetFolderId) }
        }
    }

    override suspend fun importLocalFile(localPath: String, folderId: String?, displayName: String?): AppResult<DriveFile> =
        inner.importLocalFile(localPath, folderId, displayName).onDone {
            log.add(ActivityKind.ADDED, it.name, folderId = folderId)
        }

    override suspend fun setFilesHidden(ids: List<String>, hidden: Boolean) {
        val changed = inner.filesByIds(ids).filter { it.isHidden != hidden }
        inner.setFilesHidden(ids, hidden)
        // The name of a hidden file would give it away here.
        changed.firstOrNull()?.takeIf { !hidden }?.let {
            log.add(ActivityKind.UNHIDDEN, it.name, changed.size, folderId = it.folderId, undo = ActivityLog.Undo(changed.map { file -> file.id }))
        }
    }

    override suspend fun setFilesArchived(ids: List<String>, archived: Boolean) {
        val changed = inner.filesByIds(ids).filter { it.isArchived != archived }
        inner.setFilesArchived(ids, archived)
        changed.firstOrNull()?.let {
            val kind = if (archived) ActivityKind.ARCHIVED else ActivityKind.UNARCHIVED
            log.add(kind, it.name, changed.size, folderId = it.folderId, undo = ActivityLog.Undo(changed.map { file -> file.id }))
        }
    }

    override suspend fun setFolderHidden(id: String, hidden: Boolean) {
        val before = inner.getFolder(id)
        inner.setFolderHidden(id, hidden)
        if (before != null && before.isHidden && !hidden) {
            log.add(ActivityKind.UNHIDDEN, before.name, folderId = before.parentId, undo = ActivityLog.Undo(folders = listOf(id)))
        }
    }

    override suspend fun setFolderArchived(id: String, archived: Boolean) {
        val before = inner.getFolder(id)
        inner.setFolderArchived(id, archived)
        if (before != null && before.isArchived != archived) {
            val kind = if (archived) ActivityKind.ARCHIVED else ActivityKind.UNARCHIVED
            log.add(kind, before.name, folderId = before.parentId, undo = ActivityLog.Undo(folders = listOf(id)))
        }
    }
}
