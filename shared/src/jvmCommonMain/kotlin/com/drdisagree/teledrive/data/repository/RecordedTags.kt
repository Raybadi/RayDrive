package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.domain.model.ActivityKind
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TagRepository

class RecordedTags(
    private val inner: TagRepository,
    private val files: FileRepository,
    private val log: ActivityLog
) : TagRepository by inner {

    override suspend fun addToFiles(fileIds: List<String>, tags: List<String>) {
        val before = files.filesByIds(fileIds)
        inner.addToFiles(fileIds, tags)
        note(ActivityKind.TAGGED, before, tags) { file, tag -> file.tags.none { it.equals(tag, ignoreCase = true) } }
    }

    override suspend fun removeFromFiles(fileIds: List<String>, tags: List<String>) {
        val before = files.filesByIds(fileIds)
        inner.removeFromFiles(fileIds, tags)
        note(ActivityKind.UNTAGGED, before, tags) { file, tag -> file.tags.any { it.equals(tag, ignoreCase = true) } }
    }

    private suspend fun note(
        kind: ActivityKind,
        before: List<DriveFile>,
        tags: List<String>,
        changes: (DriveFile, String) -> Boolean
    ) {
        val byTag = tags.associateWith { tag -> before.filter { changes(it, tag) }.map { it.id } }.filterValues { it.isNotEmpty() }
        val touched = byTag.values.flatten().toSet()
        val first = before.firstOrNull { it.id in touched } ?: return
        log.add(kind, first.name, touched.size, byTag.keys.joinToString(", "), first.folderId, ActivityLog.Undo(tags = byTag))
    }
}
