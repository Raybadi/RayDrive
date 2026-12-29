package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FolderBytes
import com.drdisagree.teledrive.data.local.dao.FolderDao
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.DuplicateGroup
import com.drdisagree.teledrive.domain.model.FolderUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Hidden and archived files stay out of every figure, as on the home screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class StorageAnalyzer(
    private val fileDao: FileDao,
    private val folderDao: FolderDao,
    private val activeChannel: ActiveChannel
) {

    fun observeLargest(limit: Int = LARGEST_LIMIT): Flow<List<DriveFile>> =
        activeChannel.observe().flatMapLatest { chatId ->
            fileDao.observeLargest(limit, chatId).map { rows -> rows.map { it.toDomain() } }
        }

    fun observeFolderUsage(): Flow<List<FolderUsage>> =
        activeChannel.observe().flatMapLatest { chatId ->
            fileDao.observeFolderBytes(chatId).map { direct ->
                rollUp(folderDao.allFolders(chatId).map { it.toDomain() }, direct)
            }
        }.flowOn(Dispatchers.Default)

    fun observeDuplicates(): Flow<List<DuplicateGroup>> =
        activeChannel.observe().flatMapLatest { chatId ->
            fileDao.observeSameSizeFiles(chatId).map { rows -> groupDuplicates(rows.map { it.toDomain() }) }
        }.flowOn(Dispatchers.Default)

    companion object {
        private const val LARGEST_LIMIT = 50
        private const val MAX_DEPTH = 64

        internal fun rollUp(folders: List<DriveFolder>, direct: List<FolderBytes>): List<FolderUsage> {
            val byId = folders.associateBy { it.id }
            val bytes = HashMap<String, Long>()
            val counts = HashMap<String, Int>()
            for (row in direct) {
                var cursor = byId[row.folderId]
                val seen = HashSet<String>()
                while (cursor != null && seen.size < MAX_DEPTH && seen.add(cursor.id)) {
                    bytes.merge(cursor.id, row.totalBytes, Long::plus)
                    counts.merge(cursor.id, row.fileCount, Int::plus)
                    cursor = cursor.parentId?.let(byId::get)
                }
            }
            return bytes.entries
                .mapNotNull { (id, total) ->
                    val folder = byId[id]?.takeIf { it.trashedAt == null && total > 0 }
                    folder?.let { FolderUsage(it, pathOf(it, byId), total, counts[id] ?: 0) }
                }
                .sortedWith(compareByDescending<FolderUsage> { it.totalBytes }.thenBy { it.path })
        }

        private fun pathOf(folder: DriveFolder, byId: Map<String, DriveFolder>): String {
            val names = ArrayDeque<String>()
            var cursor: DriveFolder? = folder
            while (cursor != null && names.size < MAX_DEPTH) {
                names.addFirst(cursor.name)
                cursor = cursor.parentId?.let(byId::get)
            }
            return names.joinToString("/")
        }

        /** Files with a checksum are compared by it alone, so a shared name never links them. */
        internal fun groupDuplicates(files: List<DriveFile>): List<DuplicateGroup> {
            val hashed = files.filter { it.contentHash != null }
            val exact = hashed.groupBy { it.contentHash to it.sizeBytes }
                .values.filter { it.size > 1 }
                .map { groupOf(it, exact = true) }
            val grouped = exact.flatMapTo(HashSet()) { group -> group.copies.map { it.id } + group.keep.id }
            val possible = files.filterNot { it.id in grouped }
                .groupBy { it.name.lowercase() to it.sizeBytes }
                .values.filter { group -> group.size > 1 && group.any { it.contentHash == null } }
                .map { groupOf(it, exact = false) }
            return exact.sortedByDescending { it.reclaimableBytes } +
                    possible.sortedByDescending { it.reclaimableBytes }
        }

        private fun groupOf(files: List<DriveFile>, exact: Boolean): DuplicateGroup {
            val ordered = files.sortedWith(
                compareByDescending<DriveFile> { it.hasRemoteCopy }
                    .thenByDescending { it.isFavorite }
                    .thenBy { it.addedAt }
                    .thenBy { it.id }
            )
            return DuplicateGroup(ordered.first(), ordered.drop(1), exact)
        }
    }
}
