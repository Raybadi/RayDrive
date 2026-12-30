package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.SortDirection
import com.drdisagree.teledrive.domain.repository.FileRepository
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Turns the shared "which files" part of a tool call into files, and files into short JSON. */
class FileSelector(
    private val files: FileRepository,
    private val paths: FolderPathResolver,
    val ids: IdBook
) {

    /** Hidden files are never listed to the model, whatever it asks. */
    fun spec(args: ToolArgs): FileQuerySpec {
        val folder = args.text("folder_id")
        val folderId = folder?.let(ids::folderId)
        val deep = args.flag("include_subfolders") ?: true
        val sort = SORTS[args.text("sort")] ?: (FileSortField.DATE_TAKEN to SortDirection.DESCENDING)
        return FileQuerySpec(
            content = ContentFilter(
                terms = args.texts("words"),
                tags = args.texts("tags").map { it.trimStart('#') },
                categories = args.texts("types").mapNotNull { name ->
                    FileCategory.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                },
                extensions = args.texts("extensions").map { it.trimStart('.').lowercase() },
                minSizeBytes = args.number("min_mb")?.let { (it * MEGABYTE).toLong() },
                maxSizeBytes = args.number("max_mb")?.let { (it * MEGABYTE).toLong() },
                createdAfter = args.day("after"),
                createdBefore = args.day("before"),
                favoritesOnly = args.flag("favorites") == true,
                notBackedUpOnly = args.flag("not_backed_up") == true
            ),
            folderId = folderId.takeIf { !deep },
            filterByFolder = folder != null && !deep,
            underFolderId = folderId.takeIf { deep },
            showArchived = true,
            sortField = sort.first,
            sortDirection = sort.second
        )
    }

    /** The files named one by one, or everything the filter matches. */
    suspend fun chosen(args: ToolArgs): List<DriveFile> {
        val named = args.texts("file_ids")
        val filter = args.child("filter")
        val found = when {
            named.isNotEmpty() -> {
                val real = named.map(ids::fileId).distinct()
                val rows = files.getFiles(real).associateBy { it.id }
                real.mapNotNull(rows::get)
            }

            filter != null -> {
                val spec = spec(filter)
                if (filter.isEmpty) {
                    throw ToolException("An empty filter would mean the whole drive. Use folder_id root if that is meant.")
                }
                files.listFiles(spec)
            }

            else -> throw ToolException("Give file_ids or a filter.")
        }.filter { !it.isTrashed && !it.isHidden }
        if (found.isEmpty()) throw ToolException("No files match.")
        return found
    }

    suspend fun describe(list: List<DriveFile>): JsonArray {
        val folders = HashMap<String?, String>()
        return JsonArray(list.map { file ->
            val folder = folders.getOrPut(file.folderId) { paths.pathOf(file.folderId).ifEmpty { "/" } }
            describe(file, folder)
        })
    }

    private fun describe(file: DriveFile, folder: String): JsonObject = buildJsonObject {
        put("id", ids.file(file.id))
        put("name", file.name)
        put("folder", folder)
        put("type", file.category.name.lowercase())
        put("mb", megabytes(file.sizeBytes))
        put("date", day(file.createdAt))
        if (file.tags.isNotEmpty()) put("tags", JsonArray(file.tags.map(::JsonPrimitive)))
        if (file.isFavorite) put("favorite", true)
        if (!file.hasRemoteCopy) put("backed_up", false)
    }

    suspend fun pathOf(folderId: String?): String = paths.pathOf(folderId).ifEmpty { "/" }

    companion object {
        const val MEGABYTE = 1024.0 * 1024

        val SORTS = mapOf(
            "newest" to (FileSortField.DATE_TAKEN to SortDirection.DESCENDING),
            "oldest" to (FileSortField.DATE_TAKEN to SortDirection.ASCENDING),
            "largest" to (FileSortField.SIZE to SortDirection.DESCENDING),
            "smallest" to (FileSortField.SIZE to SortDirection.ASCENDING),
            "name" to (FileSortField.NAME to SortDirection.ASCENDING),
            "recently_added" to (FileSortField.DATE_ADDED to SortDirection.DESCENDING)
        )

        fun megabytes(bytes: Long): Double = Math.round(bytes / MEGABYTE * 100) / 100.0

        fun day(at: Long): String =
            Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }
}

/** The filter fields every tool that works on files shares. */
internal fun ToolSchema.filterFields() {
    texts("words", "Words that must all appear in the name, a tag, the folder name or text read from the file")
    texts("tags", "Tags the file must have")
    texts("types", "Kinds of file, any of them", values = FileCategory.entries.map { it.name.lowercase() })
    texts("extensions", "File extensions such as pdf, any of them")
    number("min_mb", "Smallest size in MB")
    number("max_mb", "Largest size in MB")
    text("after", "Taken or created on or after this day, YYYY-MM-DD")
    text("before", "Taken or created before this day (not including it), YYYY-MM-DD")
    text("folder_id", "Only inside this folder; \"root\" for the top of the drive")
    flag("include_subfolders", "Default true")
    flag("favorites", "Only favorites")
    flag("not_backed_up", "Only files not yet stored in Telegram")
}

internal fun ToolSchema.selection() {
    texts("file_ids", "Ids of the files, from earlier results")
    child("filter", "Instead of file_ids: every file that matches", fill = { filterFields() })
}
