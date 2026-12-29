package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.BatchRename
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.TagColor
import com.drdisagree.teledrive.domain.model.TrashItem
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import com.drdisagree.teledrive.domain.usecase.MakeAvailableOfflineUseCase
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Everything that changes files, folders, tags, notes and playlists. */
class OrganizeTools(
    private val files: FileRepository,
    private val trash: TrashRepository,
    private val transfers: TransferRepository,
    private val tags: TagRepository,
    private val playlists: PlaylistRepository,
    private val versions: FileVersionRepository,
    private val texts: FileTextRepository,
    private val makeAvailableOffline: MakeAvailableOfflineUseCase,
    private val select: FileSelector
) {

    private val ids get() = select.ids

    fun all(): List<AppTool> = listOf(
        createFolder(), renameFiles(), renamePattern(), renameFolder(), moveFiles(), moveFolder(), copyFiles(),
        organize(), markFiles(), markFolder(), tagFiles(), editTag(), writeNote(), rememberText(), playlist(),
        restoreVersion(), trashFiles(), trashFolder(), listTrash(), restoreTrash(), deleteForever(), emptyTrash()
    )

    private fun AppResult<*>.orFail() {
        if (this is AppResult.Failure) throw ToolException("It did not work: $error")
    }

    private suspend fun folder(args: ToolArgs, key: String = "folder_id"): DriveFolder {
        val id = ids.folderId(args.need(key)) ?: throw ToolException("The top of the drive cannot be changed.")
        return files.getFolder(id)?.takeIf { !it.isTrashed && !it.isHidden } ?: throw ToolException("That folder is gone.")
    }

    private fun List<DriveFile>.names() = take(SAMPLE).map { it.name }

    private fun createFolder() = tool(
        "create_folder",
        "Create a folder, or get the existing one with that name. Returns its id.",
        {
            text("name", "Name; use / for nested folders", need = true)
            text("parent_id", "Where to create it; default the top of the drive")
        }
    ) { args ->
        val parent = args.text("parent_id")?.let(ids::folderId)
        val path = args.need("name")
        Prepared(AiAction(AiActionKind.CREATE_FOLDER, names = listOf(path)), AiRisk.CHANGE) {
            val id = files.resolveImportFolder(path, parent) ?: throw ToolException("Give the folder a name.")
            ToolOutput(buildJsonObject {
                put("id", ids.folder(id))
                put("path", select.pathOf(id))
            }.toString())
        }
    }

    private fun renameFiles() = tool(
        "rename_files",
        "Give files new names. Keep each extension.",
        {
            children("files", "One entry per file", need = true) {
                text("file_id", "File id", need = true)
                text("new_name", "New name with extension", need = true)
            }
        }
    ) { args ->
        val wanted = args.children("files").associate { ids.fileId(it.need("file_id")) to it.need("new_name") }
        rename(wanted)
    }

    private fun renamePattern() = tool(
        "rename_by_pattern",
        "Rename many files at once by a pattern or by replacing text. The extension stays.",
        {
            selection()
            text("pattern", "Such as \"Bali {n}\" or \"{date} {name}\": {n} counts up, {name} is the old name, {date} the day it was taken")
            number("start", "First number, default 1")
            text("find", "Instead of a pattern: text to replace in each name")
            text("replace_with", "What to put there; empty removes it")
        }
    ) { args ->
        val chosen = select.chosen(args).sortedWith(compareBy<DriveFile> { it.createdAt }.thenBy { it.name })
        val plan = BatchRename(
            pattern = args.text("pattern") ?: "{name}",
            start = args.number("start")?.toInt() ?: 1,
            find = args.text("find").orEmpty(),
            replaceWith = args.text("replace_with").orEmpty()
        )
        if (chosen.size > 1 && !plan.tellsApart) throw ToolException("Add {n} or {name}, or all names would be the same.")
        rename(plan.plan(chosen) { FileSelector.day(it.createdAt) })
    }

    private suspend fun rename(wanted: Map<String, String>): Prepared {
        val old = files.getFiles(wanted.keys.toList()).filter { !it.isTrashed && !it.isHidden }
        if (old.isEmpty()) throw ToolException("No name would change.")
        return Prepared(
            AiAction(AiActionKind.RENAME, old.size, old.take(SAMPLE).map { "${it.name} → ${wanted[it.id]}" }),
            AiRisk.CHANGE
        ) {
            old.forEach { files.renameFile(it.id, wanted.getValue(it.id)).orFail() }
            ToolOutput("Renamed ${old.size} files.", undo = {
                old.forEach { files.renameFile(it.id, it.name) }
            })
        }
    }

    private fun renameFolder() = tool(
        "rename_folder", "Rename a folder.",
        {
            text("folder_id", "Folder id", need = true)
            text("new_name", "New name", need = true)
        }
    ) { args ->
        val folder = folder(args)
        val name = args.need("new_name")
        Prepared(AiAction(AiActionKind.RENAME, names = listOf("${folder.name} → $name")), AiRisk.CHANGE) {
            files.renameFolder(folder.id, name).orFail()
            ToolOutput("Renamed.", undo = { files.renameFolder(folder.id, folder.name) })
        }
    }

    private suspend fun target(args: ToolArgs): String? {
        val id = ids.folderId(args.need("to_folder_id")) ?: return null
        if (files.getFolder(id)?.isTrashed != false) throw ToolException("The target folder is gone.")
        return id
    }

    private fun undoMove(moved: List<DriveFile>): suspend () -> Unit = {
        moved.groupBy { it.folderId }.forEach { (folderId, group) ->
            files.moveFiles(group.map { it.id }, folderId?.takeIf { files.getFolder(it) != null })
        }
    }

    private fun moveFiles() = tool(
        "move_files", "Move files into a folder.",
        {
            selection()
            text("to_folder_id", "Target folder id, or \"root\"", need = true)
        }
    ) { args ->
        val to = target(args)
        val chosen = select.chosen(args).filter { it.folderId != to }
        if (chosen.isEmpty()) throw ToolException("They are already there.")
        Prepared(AiAction(AiActionKind.MOVE, chosen.size, chosen.names(), select.pathOf(to)), AiRisk.CHANGE) {
            files.moveFiles(chosen.map { it.id }, to).orFail()
            ToolOutput("Moved ${chosen.size} files.", undo = undoMove(chosen))
        }
    }

    private fun moveFolder() = tool(
        "move_folder", "Move a folder with everything inside into another folder.",
        {
            text("folder_id", "Folder id", need = true)
            text("to_folder_id", "Target folder id, or \"root\"", need = true)
        }
    ) { args ->
        val folder = folder(args)
        val to = target(args)
        Prepared(AiAction(AiActionKind.MOVE, names = listOf(folder.name), target = select.pathOf(to)), AiRisk.CHANGE) {
            files.moveFolder(folder.id, to).orFail()
            ToolOutput("Moved.", undo = { files.moveFolder(folder.id, folder.parentId) })
        }
    }

    private fun copyFiles() = tool(
        "copy_files", "Copy files into a folder. The copies take no new upload.",
        {
            selection()
            text("to_folder_id", "Target folder id, or \"root\"", need = true)
        }
    ) { args ->
        val to = target(args)
        val chosen = select.chosen(args)
        Prepared(AiAction(AiActionKind.COPY, chosen.size, chosen.names(), select.pathOf(to)), AiRisk.CHANGE) {
            val result = files.copyFiles(chosen.map { it.id }, to)
            result.orFail()
            ToolOutput("Copied ${result.getOrNull()} of ${chosen.size} files.")
        }
    }

    private fun organize() = tool(
        "organize_files",
        "Sort files into subfolders by a rule, creating the folders. Best way to tidy many files.",
        {
            selection()
            choice("by", "year: 2026; month: 2026/03 March; type: Photos, Videos; extension: PDF", RULES, need = true)
            text("into_folder_id", "Folder the subfolders go in; default the top of the drive")
        }
    ) { args ->
        val base = args.text("into_folder_id")?.let(ids::folderId)
        val by = args.need("by").takeIf { it in RULES } ?: throw ToolException("Unknown rule.")
        val chosen = select.chosen(args)
        val groups = chosen.groupBy { folderNameFor(it, by) }
        Prepared(
            AiAction(
                AiActionKind.ORGANIZE,
                chosen.size,
                groups.entries.sortedBy { it.key }.take(SAMPLE).map { "${it.key} (${it.value.size})" },
                select.pathOf(base)
            ),
            AiRisk.CHANGE
        ) {
            groups.forEach { (path, group) ->
                val folderId = files.resolveImportFolder(path, base)
                val away = group.filter { it.folderId != folderId }.map { it.id }
                if (away.isNotEmpty()) files.moveFiles(away, folderId).orFail()
            }
            ToolOutput("Sorted ${chosen.size} files into ${groups.size} folders.", undo = undoMove(chosen))
        }
    }

    private fun folderNameFor(file: DriveFile, by: String): String {
        val day = Instant.ofEpochMilli(file.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
        return when (by) {
            "year" -> day.year.toString()
            "month" -> "%d/%02d %s".format(
                Locale.ROOT, day.year, day.monthValue,
                day.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
            )

            "type" -> file.category.name.lowercase().replaceFirstChar { it.uppercase() }
            else -> file.extension.uppercase().ifEmpty { "Other" }
        }
    }

    private fun markFiles() = tool(
        "mark_files", "Mark files as favorite, archived, hidden or kept offline, or take the mark off.",
        {
            selection()
            choice("mark", "What to mark", MARKS, need = true)
            flag("on", "true to set, false to take off", need = true)
        }
    ) { args ->
        val chosen = select.chosen(args)
        val mark = args.need("mark")
        val on = args.flag("on") ?: true
        Prepared(AiAction(AiActionKind.MARK, chosen.size, chosen.names(), if (on) mark else "-$mark"), AiRisk.CHANGE) {
            mark(chosen.map { it.id }, mark, on)
            val before = chosen.partition { it.isMarked(mark) }
            ToolOutput("Done.", undo = {
                if (before.first.isNotEmpty()) mark(before.first.map { it.id }, mark, true)
                if (before.second.isNotEmpty()) mark(before.second.map { it.id }, mark, false)
            })
        }
    }

    private fun DriveFile.isMarked(mark: String) = when (mark) {
        "favorite" -> isFavorite
        "archived" -> isArchived
        "hidden" -> isHidden
        else -> isAvailableOffline
    }

    private suspend fun mark(list: List<String>, mark: String, on: Boolean) {
        when (mark) {
            "favorite" -> files.setFilesFavorite(list, on)
            "archived" -> files.setFilesArchived(list, on)
            "hidden" -> files.setFilesHidden(list, on)
            "offline" -> makeAvailableOffline(list, available = on)
            else -> throw ToolException("Unknown mark.")
        }
    }

    private fun markFolder() = tool(
        "mark_folder", "Mark a folder as favorite, archived, hidden or kept offline, or take the mark off.",
        {
            text("folder_id", "Folder id", need = true)
            choice("mark", "What to mark", MARKS, need = true)
            flag("on", "true to set, false to take off", need = true)
        }
    ) { args ->
        val folder = folder(args)
        val mark = args.need("mark")
        val on = args.flag("on") ?: true
        suspend fun apply(value: Boolean) = when (mark) {
            "favorite" -> files.setFolderFavorite(folder.id, value)
            "archived" -> files.setFolderArchived(folder.id, value)
            "hidden" -> files.setFolderHidden(folder.id, value)
            "offline" -> {
                makeAvailableOffline(emptyList(), listOf(folder.id), value)
                Unit
            }

            else -> throw ToolException("Unknown mark.")
        }
        Prepared(AiAction(AiActionKind.MARK, names = listOf(folder.name), target = if (on) mark else "-$mark"), AiRisk.CHANGE) {
            apply(on)
            ToolOutput("Done.", undo = { apply(!on) })
        }
    }

    private fun tagFiles() = tool(
        "tag_files", "Put tags on files or take them off. New tags are created.",
        {
            selection()
            texts("add", "Tags to put on, each at most 24 letters")
            texts("remove", "Tags to take off")
        }
    ) { args ->
        val chosen = select.chosen(args)
        val add = args.texts("add")
        val remove = args.texts("remove")
        if (add.isEmpty() && remove.isEmpty()) throw ToolException("Say which tags to add or remove.")
        Prepared(
            AiAction(
                AiActionKind.TAG, chosen.size, chosen.names(),
                (add.map { "#$it" } + remove.map { "-#$it" }).joinToString(" ")
            ),
            AiRisk.CHANGE
        ) {
            val list = chosen.map { it.id }
            if (add.isNotEmpty()) tags.addToFiles(list, add)
            if (remove.isNotEmpty()) tags.removeFromFiles(list, remove)
            ToolOutput("Done.", undo = {
                chosen.groupBy { it.tags }.forEach { (before, group) ->
                    val groupIds = group.map { it.id }
                    val added = add.filter { name -> before.none { it.equals(name, ignoreCase = true) } }
                    if (added.isNotEmpty()) tags.removeFromFiles(groupIds, added)
                    val removed = before.filter { name -> remove.any { it.equals(name, ignoreCase = true) } }
                    if (removed.isNotEmpty()) tags.addToFiles(groupIds, removed)
                }
            })
        }
    }

    private fun editTag() = tool(
        "edit_tag", "Rename a tag, change its color, or delete it. Deleting a tag keeps the files.",
        {
            text("tag", "Tag name", need = true)
            text("new_name", "New name")
            choice("color", "New color", TagColor.entries.map { it.name.lowercase() })
            flag("delete", "true to delete the tag")
        }
    ) { args ->
        val name = args.need("tag").trimStart('#')
        val delete = args.flag("delete") == true
        Prepared(
            AiAction(AiActionKind.TAG, names = listOf("#$name"), target = if (delete) "×" else args.text("new_name")),
            if (delete) AiRisk.CONFIRM else AiRisk.CHANGE
        ) {
            if (delete) {
                tags.delete(name)
            } else {
                args.text("color")?.let { color ->
                    tags.setColor(name, TagColor.entries.first { it.name.equals(color, ignoreCase = true) })
                }
                args.text("new_name")?.let { tags.rename(name, it) }
            }
            ToolOutput("Done.")
        }
    }

    private fun writeNote() = tool(
        "write_note",
        "Create a note (Markdown) in the drive, or replace the text of an existing note. The old text stays in its version history.",
        {
            text("title", "Title", need = true)
            text("body", "The whole text in Markdown", need = true)
            text("folder_id", "Folder for a new note; default the top of the drive")
            text("file_id", "An existing note to replace")
        }
    ) { args ->
        val existing = args.text("file_id")?.let(ids::fileId)?.let { files.getFile(it) }
        if (existing != null && existing.extension.lowercase() !in NOTE_TYPES) {
            throw ToolException("Only notes can be rewritten.")
        }
        val title = args.need("title")
        Prepared(AiAction(AiActionKind.WRITE_NOTE, names = listOf(title)), AiRisk.CHANGE) {
            val folderId = existing?.folderId ?: args.text("folder_id")?.let(ids::folderId)
            val saved = files.saveNote(existing?.id, folderId, title, args.need("body"))
            saved.orFail()
            val id = saved.getOrNull()!!
            transfers.enqueueUpload(id)
            ToolOutput("Saved as ${ids.file(id)}.", files = listOf(id))
        }
    }

    private fun rememberText() = tool(
        "remember_photo_text",
        "Store words for a photo (what it shows, text visible in it) so the app's own search finds it later. " +
                "Use after look_at_photos.",
        {
            children("photos", "One entry per photo", need = true) {
                text("file_id", "File id", need = true)
                text("text", "Words to find it by, in the user's language", need = true)
            }
        }
    ) { args ->
        val entries = args.children("photos").map { ids.fileId(it.need("file_id")) to it.need("text") }
        Prepared(AiAction(AiActionKind.REMEMBER_TEXT, entries.size), AiRisk.CHANGE) {
            entries.forEach { (id, text) -> texts.save(id, text) }
            ToolOutput("Stored.")
        }
    }

    private fun playlist() = tool(
        "edit_playlist",
        "List playlists, or create one and add or remove audio and video files. Without a name it lists them.",
        {
            text("name", "Playlist name; created if missing")
            texts("add_file_ids", "Files to add")
            texts("remove_file_ids", "Files to remove")
            flag("delete", "true to delete the playlist; the files stay")
        }
    ) { args ->
        val name = args.text("name")
        val add = args.texts("add_file_ids").map(ids::fileId)
        val remove = args.texts("remove_file_ids").map(ids::fileId)
        val delete = args.flag("delete") == true
        Prepared(
            AiAction(AiActionKind.PLAYLIST, add.size.takeIf { it > 0 }, listOfNotNull(name)),
            when {
                name == null -> AiRisk.NONE
                delete -> AiRisk.CONFIRM
                else -> AiRisk.CHANGE
            }
        ) {
            if (name != null) {
                if (delete) {
                    playlists.observePlaylists().first().firstOrNull { it.name.equals(name, ignoreCase = true) }
                        ?.let { playlists.delete(it.id) } ?: throw ToolException("No such playlist.")
                } else {
                    val id = playlists.create(name)
                    if (add.isNotEmpty()) playlists.add(id, add)
                    if (remove.isNotEmpty()) playlists.remove(id, remove)
                }
            }
            ToolOutput(buildJsonArray {
                playlists.observePlaylists().first().forEach { playlist ->
                    add(buildJsonObject {
                        put("name", playlist.name)
                        put("tracks", playlist.trackCount)
                    })
                }
            }.toString())
        }
    }

    private fun restoreVersion() = tool(
        "restore_version",
        "Bring back an earlier version of a file. The current one stays in the history.",
        {
            text("file_id", "File id", need = true)
            text("version_id", "From file_details", need = true)
        }
    ) { args ->
        val file = files.getFile(ids.fileId(args.need("file_id"))) ?: throw ToolException("That file is gone.")
        val version = args.need("version_id").toLongOrNull() ?: throw ToolException("Unknown version.")
        Prepared(AiAction(AiActionKind.RESTORE_VERSION, names = listOf(file.name)), AiRisk.CHANGE) {
            versions.restore(file.id, version).orFail()
            ToolOutput("Restored.", undo = file.messageId?.let { current -> { versions.restore(file.id, current) } })
        }
    }

    private fun trashFiles() = tool(
        "trash_files", "Move files to the trash. They can be restored until the trash is emptied.",
        { selection() }
    ) { args ->
        val chosen = select.chosen(args)
        Prepared(AiAction(AiActionKind.TRASH, chosen.size, chosen.names()), AiRisk.CONFIRM) {
            trash.moveFilesToTrash(chosen.map { it.id }).orFail()
            ToolOutput("Moved ${chosen.size} files to the trash.", undo = { trash.restoreFiles(chosen.map { it.id }) })
        }
    }

    private fun trashFolder() = tool(
        "trash_folder", "Move a folder and everything inside to the trash.",
        { text("folder_id", "Folder id", need = true) }
    ) { args ->
        val folder = folder(args)
        val inside = files.fileIdsInTree(folder.id).size
        Prepared(AiAction(AiActionKind.TRASH, inside, listOf(select.pathOf(folder.id))), AiRisk.CONFIRM) {
            trash.moveFolderToTrash(folder.id).orFail()
            ToolOutput("Moved to the trash.", undo = { trash.restoreFolder(folder.id) })
        }
    }

    private suspend fun trashed(): List<TrashItem> = trash.observeTrash().first().filterNot {
        it is TrashItem.File && it.file.isHidden || it is TrashItem.Folder && it.folder.isHidden
    }

    private fun listTrash() = tool("list_trash", "What is in the trash, newest first.") {
        Prepared(AiAction(AiActionKind.BROWSE)) {
            val items = trashed()
            ToolOutput(buildJsonObject {
                put("total", items.size)
                put("items", buildJsonArray {
                    items.take(TRASH_SHOWN).forEach { item ->
                        add(buildJsonObject {
                            put("id", if (item is TrashItem.File) ids.file(item.id) else ids.folder(item.id))
                            put("name", item.name)
                            put("trashed", FileSelector.day(item.trashedAt))
                        })
                    }
                })
            }.toString())
        }
    }

    private suspend fun trashed(args: ToolArgs): List<TrashItem> {
        val wanted = args.texts("item_ids").map { if (it.startsWith("d")) ids.folderId(it) else ids.fileId(it) }
        val items = trashed().filter { it.id in wanted }
        if (items.isEmpty()) throw ToolException("None of these are in the trash.")
        return items
    }

    private fun restoreTrash() = tool(
        "restore_from_trash", "Put items from the trash back where they were.",
        { texts("item_ids", "Ids from list_trash", need = true) }
    ) { args ->
        val items = trashed(args)
        Prepared(AiAction(AiActionKind.RESTORE, items.size, items.take(SAMPLE).map { it.name }), AiRisk.CHANGE) {
            val (list, folders) = items.partition { it is TrashItem.File }
            if (list.isNotEmpty()) trash.restoreFiles(list.map { it.id }).orFail()
            folders.forEach { trash.restoreFolder(it.id).orFail() }
            ToolOutput("Restored ${items.size} items.")
        }
    }

    private fun deleteForever() = tool(
        "delete_forever", "Delete items that are already in the trash, for good. Cannot be undone.",
        { texts("item_ids", "Ids from list_trash", need = true) }
    ) { args ->
        val items = trashed(args)
        Prepared(AiAction(AiActionKind.DELETE_FOREVER, items.size, items.take(SAMPLE).map { it.name }), AiRisk.CONFIRM) {
            val (list, folders) = items.partition { it is TrashItem.File }
            if (list.isNotEmpty()) trash.deleteFilesPermanently(list.map { it.id }).orFail()
            folders.forEach { trash.deleteFolderPermanently(it.id).orFail() }
            ToolOutput("Deleted ${items.size} items for good.")
        }
    }

    private fun emptyTrash() = tool("empty_trash", "Delete everything in the trash for good. Cannot be undone.") {
        val items = trash.observeTrash().first()
        if (items.isEmpty()) throw ToolException("The trash is already empty.")
        Prepared(AiAction(AiActionKind.EMPTY_TRASH, items.size, items.take(SAMPLE).map { it.name }), AiRisk.CONFIRM) {
            trash.emptyTrash().orFail()
            ToolOutput("The trash is empty.")
        }
    }

    private companion object {
        const val SAMPLE = 5
        const val TRASH_SHOWN = 100
        val RULES = listOf("year", "month", "type", "extension")
        val MARKS = listOf("favorite", "archived", "hidden", "offline")
        val NOTE_TYPES = setOf("md", "txt")
    }
}
