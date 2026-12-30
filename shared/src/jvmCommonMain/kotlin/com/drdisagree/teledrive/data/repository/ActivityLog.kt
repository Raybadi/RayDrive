package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.data.local.dao.ActivityDao
import com.drdisagree.teledrive.data.local.entity.ActivityEntity
import com.drdisagree.teledrive.domain.model.Activity
import com.drdisagree.teledrive.domain.model.ActivityKind
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** What was done to the files of each drive, on this device, and how to take it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityLog(
    private val dao: ActivityDao,
    private val files: FileRepository,
    private val trash: TrashRepository,
    private val tags: TagRepository,
    private val activeChannel: ActiveChannel,
    private val locks: FolderLock,
    private val now: () -> Long = System::currentTimeMillis
) {

    /** Only the fields a kind needs are set. */
    @Serializable
    data class Undo(
        val files: List<String> = emptyList(),
        val folders: List<String> = emptyList(),
        val name: String? = null,
        /** Where each file or folder was; the empty name stands for the top of the drive. */
        val places: Map<String, List<String>> = emptyMap(),
        /** Files that got a tag they did not have, by tag. */
        val tags: Map<String, List<String>> = emptyMap()
    ) {
        val size: Int get() = files.size + folders.size + places.values.sumOf { it.size } + tags.values.sumOf { it.size }
    }

    fun observe(limit: Int = SHOWN): Flow<List<Activity>> = activeChannel.observe()
        .flatMapLatest { dao.observe(it, limit) }
        .map { rows -> rows.map { it.toDomain() } }

    private fun ActivityEntity.toDomain() =
        Activity(id, kind, title, detail, count, undo != null && undoneAt == null, undoneAt != null, createdAt)

    /** Names from locked folders never end up here, where no PIN protects them. */
    suspend fun add(
        kind: ActivityKind,
        title: String,
        count: Int = 1,
        detail: String? = null,
        folderId: String? = null,
        undo: Undo? = null
    ) {
        if (count == 0 || locks.covers(folderId)) return
        val chatId = activeChannel.id()
        val latest = dao.latest(chatId)
        if (kind == ActivityKind.ADDED && latest?.kind == kind && now() - latest.createdAt < SAME_BATCH_MS) {
            dao.addOneTo(latest.id, now())
            return
        }
        dao.add(
            ActivityEntity(
                chatId = chatId,
                kind = kind,
                title = title,
                detail = detail,
                count = count,
                undo = undo?.takeIf { it.size in 1..MAX_UNDO }?.let { json.encodeToString(Undo.serializer(), it) },
                createdAt = now()
            )
        )
        dao.trim(now() - KEEP_MS, KEEP_ROWS)
    }

    suspend fun undo(id: Long): AppResult<Unit> {
        val row = dao.byId(id) ?: return AppResult.Failure(AppError.NotFound)
        if (row.undoneAt != null) return AppResult.Success(Unit)
        val undo = row.undo?.let { json.decodeFromString(Undo.serializer(), it) }
            ?: return AppResult.Failure(AppError.UnsupportedOperation("This cannot be undone"))
        val result = takeBack(row.kind, undo)
        if (result is AppResult.Success) dao.markUndone(id, now())
        return result
    }

    private suspend fun takeBack(kind: ActivityKind, undo: Undo): AppResult<Unit> {
        val steps: List<suspend () -> AppResult<Unit>> = when (kind) {
            ActivityKind.RENAMED -> {
                val name = undo.name.orEmpty()
                undo.files.map { id -> suspend { files.renameFile(id, name) } } +
                    undo.folders.map { id -> suspend { files.renameFolder(id, name) } }
            }
            ActivityKind.MOVED -> undo.places.map { (folder, ids) ->
                suspend { moveBack(folder.ifEmpty { null }, ids, areFolders = undo.folders.isNotEmpty()) }
            }
            ActivityKind.TRASHED, ActivityKind.EXPIRED ->
                listOf<suspend () -> AppResult<Unit>>({ trash.restoreFiles(undo.files) }) +
                    undo.folders.map { id -> suspend { trash.restoreFolder(id) } }
            ActivityKind.RESTORED ->
                listOf<suspend () -> AppResult<Unit>>({ trash.moveFilesToTrash(undo.files) }) +
                    undo.folders.map { id -> suspend { trash.moveFolderToTrash(id) } }
            ActivityKind.HIDDEN, ActivityKind.UNHIDDEN -> listOf {
                val hide = kind == ActivityKind.UNHIDDEN
                if (undo.files.isNotEmpty()) files.setFilesHidden(undo.files, hide)
                undo.folders.forEach { files.setFolderHidden(it, hide) }
                AppResult.Success(Unit)
            }
            ActivityKind.ARCHIVED, ActivityKind.UNARCHIVED -> listOf {
                val archive = kind == ActivityKind.UNARCHIVED
                if (undo.files.isNotEmpty()) files.setFilesArchived(undo.files, archive)
                undo.folders.forEach { files.setFolderArchived(it, archive) }
                AppResult.Success(Unit)
            }
            ActivityKind.TAGGED -> undo.tags.map { (tag, ids) ->
                suspend { tags.removeFromFiles(ids, listOf(tag)); AppResult.Success(Unit) }
            }
            ActivityKind.UNTAGGED -> undo.tags.map { (tag, ids) ->
                suspend { tags.addToFiles(ids, listOf(tag)); AppResult.Success(Unit) }
            }
            ActivityKind.ADDED, ActivityKind.COPIED, ActivityKind.DELETED, ActivityKind.FOLDER_CREATED ->
                return AppResult.Failure(AppError.UnsupportedOperation("This cannot be undone"))
        }
        for (step in steps) {
            val result = step()
            if (result is AppResult.Failure) return result
        }
        return AppResult.Success(Unit)
    }

    private suspend fun moveBack(to: String?, ids: List<String>, areFolders: Boolean): AppResult<Unit> {
        if (to != null && files.getFolder(to)?.isTrashed != false) return AppResult.Failure(AppError.NotFound)
        if (!areFolders) return files.moveFiles(ids, to)
        for (id in ids) {
            val moved = files.moveFolder(id, to)
            if (moved is AppResult.Failure) return moved
        }
        return AppResult.Success(Unit)
    }

    suspend fun clear() = dao.clear(activeChannel.id())

    private companion object {
        const val SHOWN = 300
        const val MAX_UNDO = 2_000
        const val KEEP_ROWS = 1_000
        const val KEEP_MS = 90L * 24 * 60 * 60_000
        const val SAME_BATCH_MS = 2 * 60_000L
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}
