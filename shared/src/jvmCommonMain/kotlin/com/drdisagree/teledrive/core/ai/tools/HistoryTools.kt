package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.domain.repository.FileRepository
import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.documents.ArchiveUnpacker
import com.drdisagree.teledrive.core.files.MimeTypes
import com.drdisagree.teledrive.data.repository.ActivityLog
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What was done to the files, files that go away by themselves, and archives. */
class HistoryTools(
    private val log: ActivityLog,
    private val temporary: TemporaryFiles,
    private val unpacker: ArchiveUnpacker,
    private val files: FileRepository,
    private val select: FileSelector
) {

    private val ids get() = select.ids

    fun all(): List<AppTool> = listOf(recentActivity(), undoActivity(), makeTemporary(), unpackArchive())

    private fun recentActivity() = tool(
        "recent_activity",
        "What was changed in the drive on this device, newest first: renames, moves, deletions and so on, and the " +
                "files that will go to the trash by themselves.",
        { number("limit", "How many, at most $MAX_LISTED; default 20") }
    ) { args ->
        val limit = (args.number("limit")?.toInt() ?: 20).coerceIn(1, MAX_LISTED)
        Prepared(AiAction(AiActionKind.ACTIVITY)) {
            ToolOutput(buildJsonObject {
                put("changes", JsonArray(log.observe(limit).first().map { change ->
                    buildJsonObject {
                        put("id", ids.activity(change.id))
                        put("what", change.kind.name.lowercase())
                        put("name", change.title)
                        if (change.count > 1) put("files", change.count)
                        change.detail?.let { put("detail", it) }
                        put("day", FileSelector.day(change.createdAt))
                        put("can_undo", change.canUndo)
                        if (change.undone) put("undone", true)
                    }
                }))
                put("temporary", JsonArray(temporary.observe().first().take(MAX_LISTED).map {
                    buildJsonObject {
                        put("file_id", ids.file(it.file.id))
                        put("name", it.file.name)
                        put("until", FileSelector.day(it.expiresAt))
                    }
                }))
            }.toString())
        }
    }

    private fun undoActivity() = tool(
        "undo_activity", "Take back one change from recent_activity that can be undone.",
        { text("change_id", "Its id", need = true) }
    ) { args ->
        val id = ids.activityId(args.need("change_id"))
        val change = log.observe().first().firstOrNull { it.id == id } ?: throw ToolException("That change is gone.")
        if (!change.canUndo) throw ToolException("That change cannot be undone.")
        Prepared(AiAction(AiActionKind.UNDO, change.count, listOf(change.title)), AiRisk.CHANGE) {
            when (log.undo(id)) {
                is AppResult.Success -> ToolOutput("Undone.")
                is AppResult.Failure -> throw ToolException("It could not be undone. Something it needs is gone or the drive can only be read.")
            }
        }
    }

    private fun makeTemporary() = tool(
        "make_temporary",
        "Let files go to the trash by themselves after some days, or keep temporary files after all with days 0.",
        {
            texts("file_ids", "The files", need = true)
            number("days", "After how many days, 1 to 365; 0 keeps them", need = true)
        }
    ) { args ->
        val chosen = select.chosen(args)
        if (chosen.isEmpty()) throw ToolException("None of these files are there.")
        val days = args.number("days")?.toInt() ?: throw ToolException("Say after how many days.")
        if (days !in 0..365) throw ToolException("Give 0 to 365 days.")
        Prepared(
            AiAction(AiActionKind.TEMPORARY, chosen.size, chosen.take(3).map { it.name }, days.toString()),
            if (days == 0) AiRisk.CHANGE else AiRisk.CONFIRM
        ) {
            val list = chosen.map { it.id }
            if (days == 0) temporary.keep(list) else temporary.set(list, System.currentTimeMillis() + days * DAY_MS)
            ToolOutput(if (days == 0) "They stay." else "Set. They can be restored from the trash.", undo = { if (days > 0) temporary.keep(list) })
        }
    }

    private fun unpackArchive() = tool(
        "unpack_archive",
        "Take all files out of a ZIP, 7Z, RAR or TAR archive into a new folder next to it. Archives with a password " +
                "have to be opened by the user under Tools, Extract archive.",
        { text("file_id", "The archive", need = true) }
    ) { args ->
        val archive = files.getFile(ids.fileId(args.need("file_id")))?.takeIf { !it.isTrashed } ?: throw ToolException("That file is gone.")
        if (!MimeTypes.isArchive(archive.mimeType)) throw ToolException("That is not an archive.")
        Prepared(AiAction(AiActionKind.UNPACK, names = listOf(archive.name)), AiRisk.CONFIRM) {
            try {
                val names = unpacker.list(archive).items
                if (names.any { it.encrypted }) throw ToolException("It has a password. The user can open it under Tools, Extract archive.")
                when (val result = unpacker.unpack(archive, names.map { it.name }.toSet(), null) { }) {
                    is AppResult.Success -> ToolOutput("${result.value.files} files are in the new folder \"${result.value.folder}\".")
                    is AppResult.Failure -> throw ToolException("It could not be extracted. The drive may only allow looking.")
                }
            } catch (e: ArchiveUnpacker.Failure) {
                throw ToolException("It could not be extracted: ${e.problem.name.lowercase().replace('_', ' ')}.")
            }
        }
    }

    private companion object {
        const val MAX_LISTED = 60
        const val DAY_MS = 24 * 60 * 60_000L
    }
}
