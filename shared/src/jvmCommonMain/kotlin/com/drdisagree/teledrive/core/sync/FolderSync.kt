package com.drdisagree.teledrive.core.sync

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.DeviceName
import com.drdisagree.teledrive.core.files.FileNameUtils
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.files.Hashing
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FolderDao
import com.drdisagree.teledrive.data.local.dao.SyncPairDao
import com.drdisagree.teledrive.data.local.entity.SyncItemEntity
import com.drdisagree.teledrive.data.local.entity.SyncPairEntity
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.data.repository.DriveAccess
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.SyncPair
import com.drdisagree.teledrive.domain.model.SyncProblem
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps folders of this computer and folders of the drive the same in both directions. Removing
 * goes to a trash on either side, and more than a few removals at once wait for the user.
 */
class FolderSync(
    private val dao: SyncPairDao,
    private val folders: FolderDao,
    private val fileRows: FileDao,
    private val files: FileRepository,
    private val versions: FileVersionRepository,
    private val generated: GeneratedFiles,
    private val trash: TrashRepository,
    private val access: DriveAccess,
    private val activeChannel: ActiveChannel,
    private val settings: SettingsRepository,
    private val deviceName: DeviceName,
    private val now: () -> Long = System::currentTimeMillis,
    /** Hands the content of a file to its second argument; false when it cannot be had now. */
    private val fetch: suspend (DriveFile, suspend (File) -> Unit) -> Boolean
) {

    private val running = Mutex()
    private val _busy = MutableStateFlow<String?>(null)

    /** The pair being worked on. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<List<SyncPair>> = settings.preferences.map { it.storageChatId }.distinctUntilChanged()
        .flatMapLatest { chatId -> dao.observe(chatId) }
        .map { rows ->
            rows.map { row ->
                SyncPair(
                    row.id, row.folderId, folders.byId(row.folderId)?.name.orEmpty(), row.localPath, row.enabled, row.lastRunAt,
                    SyncProblem.entries.firstOrNull { it.name == row.problem }, row.heldLocal, row.heldDrive
                )
            }
        }

    enum class AddProblem { NOT_A_FOLDER, OVERLAPS, READ_ONLY }

    /** Null when the pair was made. Two pairs must not share files, or they would chase each other. */
    suspend fun add(localPath: String, folderId: String): AddProblem? {
        val root = File(localPath).absoluteFile
        if (!root.isDirectory || !root.canWrite()) return AddProblem.NOT_A_FOLDER
        if (!access.canWrite()) return AddProblem.READ_ONLY
        val taken = dao.observeAll().first()
        if (taken.any { overlap(File(it.localPath), root) } || taken.any { related(it.folderId, folderId) }) return AddProblem.OVERLAPS
        dao.put(SyncPairEntity(UUID.randomUUID().toString(), activeChannel.id(), folderId, root.path, createdAt = now()))
        return null
    }

    private fun overlap(one: File, other: File): Boolean {
        val a = one.canonicalFile.toPath()
        val b = other.canonicalFile.toPath()
        return a.startsWith(b) || b.startsWith(a)
    }

    private suspend fun related(one: String, other: String) = isUnder(one, other) || isUnder(other, one)

    private suspend fun isUnder(folder: String, ancestor: String): Boolean {
        var at: String? = folder
        repeat(MAX_DEPTH) {
            if (at == ancestor) return true
            at = at?.let { folders.byId(it)?.parentId } ?: return false
        }
        return false
    }

    suspend fun setEnabled(id: String, enabled: Boolean) = dao.setEnabled(id, enabled)

    /** Stops keeping the two the same; every file stays where it is. */
    suspend fun remove(id: String) = running.withLock {
        dao.remove(id)
        dao.forgetAll(id)
    }

    /** Answers the question about held removals: [remove] does them, otherwise the files come back. */
    suspend fun answer(id: String, remove: Boolean) {
        if (!remove) running.withLock {
            val pair = dao.byId(id) ?: return
            val state = look(pair, SyncFolder(File(pair.localPath), now)) ?: return
            SyncPlan.of(state.local, state.remote, state.known).forEach { step ->
                if (step is SyncStep.RemoveHere || step is SyncStep.RemoveOnDrive) dao.forget(id, step.path)
            }
        }
        run(id, removeMany = remove)
    }

    suspend fun runAll() {
        dao.observe(activeChannel.id()).first().filter { it.enabled }.forEach { run(it.id) }
    }

    suspend fun run(id: String, removeMany: Boolean = false) {
        running.withLock {
            val pair = dao.byId(id) ?: return
            if (pair.chatId != activeChannel.id()) return
            _busy.value = id
            try {
                withContext(Dispatchers.IO) { sync(pair, removeMany) }
            } finally {
                _busy.value = null
            }
        }
    }

    private class State(
        val local: Map<String, LocalFile>,
        val remote: Map<String, RemoteFile>,
        val known: Map<String, KnownFile>
    )

    private suspend fun sync(pair: SyncPairEntity, removeMany: Boolean) {
        val folder = SyncFolder(File(pair.localPath), now)
        val problem = when {
            !folder.root.isDirectory -> SyncProblem.LOCAL_FOLDER_GONE
            folders.byId(pair.folderId)?.takeIf { it.trashedAt == null } == null -> SyncProblem.DRIVE_FOLDER_GONE
            !access.canWrite() -> SyncProblem.READ_ONLY
            else -> null
        }
        if (problem != null) {
            dao.finished(pair.id, now(), problem.name, pair.heldLocal, pair.heldDrive)
            return
        }
        var failed = 0
        var heldLocal = 0
        var heldDrive = 0
        // A second look picks up what the first one made, such as the copy kept of a conflict.
        repeat(ROUNDS) {
            val state = look(pair, folder) ?: return@repeat
            val steps = SyncPlan.of(state.local, state.remote, state.known)
            val here = steps.count { it is SyncStep.RemoveHere }
            val there = steps.count { it is SyncStep.RemoveOnDrive }
            val hold = !removeMany && isMany(here + there, state.known.size)
            heldLocal = if (hold) here else 0
            heldDrive = if (hold) there else 0
            failed = 0
            for (step in steps) {
                currentCoroutineContext().ensureActive()
                if (hold && (step is SyncStep.RemoveHere || step is SyncStep.RemoveOnDrive)) continue
                val worked = try {
                    apply(pair, folder, step)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(TAG, "One file was not synced", e)
                    false
                }
                if (!worked) failed++
            }
        }
        runCatching { folder.emptyOldTrash() }
        dao.finished(pair.id, now(), SyncProblem.SOME_FAILED.name.takeIf { failed > 0 }, heldLocal, heldDrive)
    }

    private fun isMany(removals: Int, known: Int) = removals > FEW && removals * 4 > known || removals > MANY

    private suspend fun look(pair: SyncPairEntity, folder: SyncFolder): State? {
        if (!folder.root.isDirectory) return null
        val rows = dao.items(pair.id).associateBy { it.path }
        val local = LinkedHashMap<String, LocalFile>()
        val waiting = HashSet<String>()
        for ((path, file) in folder.scan()) {
            val row = rows[path]
            val hash = if (row != null && row.sizeBytes == file.length() && row.modifiedAt == file.lastModified()) {
                row.contentHash
            } else {
                Hashing.sha256(file).takeIf { folder.isSettled(file) }
            }
            // Not readable or still being written: leave both sides alone for now.
            if (hash == null) waiting += path else local[path] = LocalFile(file.length(), hash)
        }
        val remote = remoteFiles(pair).filterKeys { it !in waiting }
        val known = rows.filterKeys { it !in waiting }.mapValues { (_, row) -> KnownFile(row.fileId, row.sizeBytes, row.contentHash) }
        return State(local, remote, known)
    }

    private suspend fun remoteFiles(pair: SyncPairEntity): Map<String, RemoteFile> {
        val found = LinkedHashMap<String, RemoteFile>()
        // Some systems treat "a.txt" and "A.txt" as one file; only the first can be kept there.
        val seen = HashSet<String>()
        suspend fun visit(folderId: String, prefix: String, depth: Int) {
            fileRows.filesInFolder(folderId, pair.chatId).filter { it.trashedAt == null && it.sizeBytes > 0 }.forEach { row ->
                val path = prefix + row.name
                if (!isSafe(row.name) || !seen.add(path.lowercase())) return@forEach
                found[path] = RemoteFile(row.id, row.sizeBytes, row.contentHash, busy = row.messageId == null)
            }
            if (depth < MAX_DEPTH) folders.childrenOf(folderId, pair.chatId).filter { it.trashedAt == null && isSafe(it.name) }
                .forEach { visit(it.id, "$prefix${it.name}/", depth + 1) }
        }
        visit(pair.folderId, "", 0)
        return found
    }

    private fun isSafe(name: String) = name.isNotBlank() && name != "." && name != ".." && FileNameUtils.sanitize(name) == name && !name.startsWith(".")

    private suspend fun apply(pair: SyncPairEntity, folder: SyncFolder, step: SyncStep): Boolean = when (step) {
        is SyncStep.Forget -> true.also { dao.forget(pair.id, step.path) }

        is SyncStep.Link -> true.also { note(pair, step.path, step.fileId, folder.file(step.path)) }

        is SyncStep.Upload -> upload(pair, folder, step.path)

        is SyncStep.NewVersion -> {
            val source = folder.file(step.path)
            val file = files.getFile(step.fileId)
            when {
                file == null -> false
                versions.canReplace(step.fileId) -> {
                    val replaced = generated.replace(file) { source.copyTo(it, overwrite = true) } is AppResult.Success
                    if (replaced) note(pair, step.path, step.fileId, source)
                    replaced
                }
                // Files too large for one message keep no history, so the old one goes to the trash.
                trash.moveFilesToTrash(listOf(step.fileId)) is AppResult.Success -> upload(pair, folder, step.path)
                else -> false
            }
        }

        is SyncStep.Download -> download(pair, folder, step.path, step.fileId)

        is SyncStep.KeepBoth -> {
            folder.rename(step.path, folder.nameBeside(step.path, deviceName.get()))
            dao.forget(pair.id, step.path)
            download(pair, folder, step.path, step.fileId)
        }

        is SyncStep.RenameHere -> {
            folder.rename(step.path, step.to)
            val id = remoteFiles(pair)[step.to]?.id
            dao.forget(pair.id, step.path)
            if (id != null) note(pair, step.to, id, folder.file(step.to))
            true
        }

        is SyncStep.RenameOnDrive -> renameOnDrive(pair, folder, step)

        is SyncStep.RemoveHere -> {
            folder.discard(step.path)
            dao.forget(pair.id, step.path)
            true
        }

        is SyncStep.RemoveOnDrive -> (trash.moveFilesToTrash(listOf(step.fileId)) is AppResult.Success)
            .also { if (it) dao.forget(pair.id, step.path) }
    }

    private suspend fun upload(pair: SyncPairEntity, folder: SyncFolder, path: String): Boolean {
        val source = folder.file(path)
        val parent = files.resolveImportFolder(path.substringBeforeLast('/', ""), pair.folderId) ?: return false
        // A copy goes out, because the app may clean up after an upload and must not touch the original.
        val saved = generated.save(source.name, parent) { source.copyTo(it, overwrite = true) }
        if (saved !is AppResult.Success) return false
        note(pair, path, saved.value.id, source)
        return true
    }

    private suspend fun download(pair: SyncPairEntity, folder: SyncFolder, path: String, fileId: String): Boolean {
        val file = files.getFile(fileId) ?: return false
        var whole = false
        val had = fetch(file) { content ->
            val hash = Hashing.sha256(content)
            whole = hash != null && (file.contentHash == null || hash == file.contentHash)
            if (whole) folder.put(path, content, file.modifiedAt)
        }
        if (!had || !whole) return false
        note(pair, path, fileId, folder.file(path))
        return true
    }

    private suspend fun renameOnDrive(pair: SyncPairEntity, folder: SyncFolder, step: SyncStep.RenameOnDrive): Boolean {
        val from = step.path.substringBeforeLast('/', "")
        val to = step.to.substringBeforeLast('/', "")
        if (from != to) {
            val parent = files.resolveImportFolder(to, pair.folderId) ?: return false
            if (files.moveFiles(listOf(step.fileId), parent) !is AppResult.Success) return false
        }
        val name = step.to.substringAfterLast('/')
        if (name != step.path.substringAfterLast('/') && files.renameFile(step.fileId, name) !is AppResult.Success) return false
        dao.forget(pair.id, step.path)
        note(pair, step.to, step.fileId, folder.file(step.to))
        return true
    }

    private suspend fun note(pair: SyncPairEntity, path: String, fileId: String, file: File) {
        val hash = Hashing.sha256(file) ?: return
        dao.remember(SyncItemEntity(pair.id, path, fileId, file.length(), file.lastModified(), hash))
    }

    private companion object {
        const val TAG = "FolderSync"
        const val ROUNDS = 2
        const val MAX_DEPTH = 40

        /** Up to this many removals are everyday tidying. */
        const val FEW = 5
        const val MANY = 50
    }
}
