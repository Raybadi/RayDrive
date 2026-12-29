package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.publish.PublishScheduler
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.TagDao
import com.drdisagree.teledrive.data.local.entity.TagEntity
import com.drdisagree.teledrive.domain.model.FileTag
import com.drdisagree.teledrive.domain.model.TagColor
import com.drdisagree.teledrive.domain.model.Tags
import com.drdisagree.teledrive.domain.repository.TagRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
class TagRepositoryImpl(
    private val tagDao: TagDao,
    private val fileDao: FileDao,
    private val activeChannel: ActiveChannel,
    private val publishScheduler: PublishScheduler
) : TagRepository {

    override fun observeTags(): Flow<List<FileTag>> =
        activeChannel.observe().flatMapLatest { chatId ->
            combine(tagDao.observeAll(), tagDao.observeUsed(chatId)) { known, used ->
                merge(known, used)
            }
        }.distinctUntilChanged()

    private fun merge(known: List<TagEntity>, used: List<String>): List<FileTag> {
        val names = known.associate { it.name.lowercase() to it.name }.toMutableMap()
        val counts = mutableMapOf<String, Int>()
        used.flatMap(Tags::unpack).forEach { name ->
            names.getOrPut(name.lowercase()) { name }
            counts.merge(name.lowercase(), 1, Int::plus)
        }
        val colors = known.associate { it.name.lowercase() to TagColor.at(it.color) }
        return names.map { (key, name) ->
            FileTag(name, colors[key] ?: TagColor.forName(name), counts[key] ?: 0)
        }.sortedBy { it.name.lowercase() }
    }

    override suspend fun create(name: String, color: TagColor?): FileTag? {
        val clean = Tags.clean(name) ?: return null
        val existing = tagDao.all().firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val chosen = color ?: existing?.let { TagColor.at(it.color) } ?: TagColor.forName(clean)
        val stored = existing?.name ?: clean
        tagDao.upsert(TagEntity(stored, chosen.ordinal, existing?.createdAt ?: System.currentTimeMillis()))
        return FileTag(stored, chosen)
    }

    override suspend fun setColor(name: String, color: TagColor) {
        create(name, color)
    }

    override suspend fun rename(name: String, newName: String) {
        val clean = Tags.clean(newName) ?: return
        val color = tagDao.all().firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?.let { TagColor.at(it.color) }
        editFiles(filesWith(name)) { tags ->
            tags.map { if (it.equals(name, ignoreCase = true)) clean else it }
        }
        tagDao.delete(name)
        create(clean, color)
    }

    override suspend fun delete(name: String) {
        editFiles(filesWith(name)) { tags -> tags.filterNot { it.equals(name, ignoreCase = true) } }
        tagDao.delete(name)
    }

    override suspend fun addToFiles(fileIds: List<String>, tags: List<String>) {
        val added = tags.mapNotNull { create(it)?.name }
        if (added.isEmpty()) return
        editFiles(fileIds) { current -> current + added }
    }

    override suspend fun removeFromFiles(fileIds: List<String>, tags: List<String>) {
        editFiles(fileIds) { current ->
            current.filterNot { tag -> tags.any { it.equals(tag, ignoreCase = true) } }
        }
    }

    private suspend fun filesWith(name: String): List<String> {
        val escaped = name.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return tagDao.fileIdsMatching("%|$escaped|%")
    }

    private suspend fun editFiles(ids: List<String>, edit: (List<String>) -> List<String>) {
        val changed = ids.chunked(SQL_BATCH).flatMap { fileDao.byIds(it) }.mapNotNull { file ->
            val packed = Tags.pack(edit(Tags.unpack(file.tags)))
            if (packed == file.tags) return@mapNotNull null
            tagDao.setFileTags(file.id, packed)
            file.id
        }
        if (changed.isEmpty()) return
        changed.chunked(SQL_BATCH).forEach { fileDao.markPendingPublish(it) }
        publishScheduler.kick()
    }

    private companion object {
        const val SQL_BATCH = 500
    }
}
