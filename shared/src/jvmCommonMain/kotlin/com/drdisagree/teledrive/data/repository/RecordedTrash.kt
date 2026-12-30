package com.drdisagree.teledrive.data.repository

import kotlinx.coroutines.flow.first
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.ActivityKind
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository

class RecordedTrash(
    private val inner: TrashRepository,
    private val files: FileRepository,
    private val log: ActivityLog
) : TrashRepository by inner {

    private suspend inline fun <T> aboutFiles(
        kind: ActivityKind,
        ids: List<String>,
        undoable: Boolean,
        change: () -> AppResult<T>
    ): AppResult<T> {
        val before = files.filesByIds(ids).filterNot { it.isHidden }
        val result = change()
        val first = before.firstOrNull()
        if (result is AppResult.Success && first != null) {
            log.add(
                kind, first.name, before.size, folderId = first.folderId,
                undo = if (undoable) ActivityLog.Undo(before.map { it.id }) else null
            )
        }
        return result
    }

    private suspend inline fun <T> aboutFolder(
        kind: ActivityKind,
        id: String,
        undoable: Boolean,
        change: () -> AppResult<T>
    ): AppResult<T> {
        val before = files.getFolder(id)
        val result = change()
        if (result is AppResult.Success && before != null && !before.isHidden) {
            log.add(kind, before.name, folderId = id, undo = if (undoable) ActivityLog.Undo(folders = listOf(id)) else null)
        }
        return result
    }

    override suspend fun moveFilesToTrash(ids: List<String>): AppResult<Unit> =
        aboutFiles(ActivityKind.TRASHED, ids, undoable = true) { inner.moveFilesToTrash(ids) }

    override suspend fun moveFolderToTrash(id: String): AppResult<Unit> =
        aboutFolder(ActivityKind.TRASHED, id, undoable = true) { inner.moveFolderToTrash(id) }

    override suspend fun restoreFiles(ids: List<String>): AppResult<Unit> =
        aboutFiles(ActivityKind.RESTORED, ids, undoable = true) { inner.restoreFiles(ids) }

    override suspend fun restoreFolder(id: String): AppResult<Unit> =
        aboutFolder(ActivityKind.RESTORED, id, undoable = true) { inner.restoreFolder(id) }

    override suspend fun deleteFilesPermanently(ids: List<String>): AppResult<Unit> =
        aboutFiles(ActivityKind.DELETED, ids, undoable = false) { inner.deleteFilesPermanently(ids) }

    override suspend fun deleteFolderPermanently(id: String): AppResult<Unit> =
        aboutFolder(ActivityKind.DELETED, id, undoable = false) { inner.deleteFolderPermanently(id) }

    override suspend fun emptyTrash(): AppResult<Unit> {
        val items = inner.observeTrash().first()
        val result = inner.emptyTrash()
        if (result is AppResult.Success) items.firstOrNull()?.let { log.add(ActivityKind.DELETED, it.name, items.size) }
        return result
    }
}
