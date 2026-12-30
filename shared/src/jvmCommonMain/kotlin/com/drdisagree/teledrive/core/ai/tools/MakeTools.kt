package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiDestination
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.documents.OfficeFiles
import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.files.Checklist
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.media.CollageMaker
import com.drdisagree.teledrive.core.media.VideoCutter
import com.drdisagree.teledrive.core.media.VideoJobs
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import java.io.File
import kotlinx.coroutines.CancellationException

/** New things made for the user: tables, documents, clips, collages, marked PDFs and to-do lists. */
class MakeTools(
    private val generated: GeneratedFiles,
    private val pdfs: PdfJobs,
    private val videos: VideoJobs,
    private val collages: CollageMaker?,
    private val files: FileRepository,
    private val transfers: TransferRepository,
    private val select: FileSelector
) {

    private val ids get() = select.ids

    fun all(): List<AppTool> = listOfNotNull(
        writeTable(), writeDocument(), checklist(), highlight(), cutVideo(), collages?.let(::collage), slideshow()
    )

    private suspend fun file(args: ToolArgs, key: String = "file_id"): DriveFile =
        files.getFile(ids.fileId(args.need(key)))?.takeIf { !it.isTrashed && !it.isHidden } ?: throw ToolException("That file is gone.")

    private fun AppResult<DriveFile>.made(): ToolOutput = when (this) {
        is AppResult.Success -> ToolOutput("Made ${ids.file(value.id)} \"${value.name}\".", files = listOf(value.id))
        is AppResult.Failure -> throw ToolException("It did not work: $error")
    }

    private suspend fun <T> fetching(block: suspend () -> T): T = try {
        block()
    } catch (e: PdfJobs.NotFetched) {
        throw ToolException("The file could not be fetched. The device may be offline.")
    } catch (e: VideoJobs.NotFetched) {
        throw ToolException("The video could not be fetched. The device may be offline.")
    }

    /** Saves a new file, or a new version of the one in file_id. */
    private suspend fun office(args: ToolArgs, extension: String, kind: AiActionKind, write: (File) -> Unit): Prepared {
        val old = if (args.text("file_id") != null) file(args) else null
        if (old != null && !old.extension.equals(extension, ignoreCase = true)) throw ToolException("${old.name} is not a .$extension file.")
        val name = args.need("name").removeSuffix(".$extension") + ".$extension"
        val folder = args.text("folder_id")?.let(ids::folderId)
        return Prepared(AiAction(kind, names = listOf(old?.name ?: name), target = if (old == null) select.pathOf(folder) else null), AiRisk.CHANGE) {
            if (old == null) return@Prepared generated.save(name, folder) { write(it) }.made()
            when (val saved = generated.replace(old) { write(it) }) {
                is AppResult.Success -> ToolOutput("Saved as a new version of ${ids.file(old.id)}.", files = listOf(old.id))
                is AppResult.Failure -> throw ToolException("It did not work: ${saved.error}")
            }
        }
    }

    private fun writeTable() = tool(
        "write_table",
        "Make an Excel file (.xlsx), for example a list of receipts with dates, shops, amounts and a total. " +
                "The numbers must come from files you read or from the user, never from guesses.",
        {
            text("name", "File name", need = true)
            children("sheets", "At least one", need = true) {
                text("name", "Sheet name", need = true)
                texts(
                    "rows",
                    "One text per row with | between the cells. The first row is the heading. Amounts as plain numbers such as " +
                            "15000 or 12.5, days as 2026-01-31. Formulas: =SUM(C2:C9), also AVERAGE, COUNT, MIN, MAX",
                    need = true
                )
            }
            text("folder_id", "Where to put it; default the top of the drive")
            text("file_id", "An .xlsx file to replace instead of making a new one; its old version is kept")
        }
    ) { args ->
        val sheets = args.children("sheets").map { sheet ->
            OfficeFiles.Sheet(sheet.text("name").orEmpty(), sheet.texts("rows").map { row -> row.trim().trim('|').split('|').map(String::trim) })
        }
        if (sheets.isEmpty() || sheets.any { it.rows.isEmpty() }) throw ToolException("Give at least one sheet with rows.")
        if (sheets.sumOf { it.rows.size } > MAX_ROWS) throw ToolException("At most $MAX_ROWS rows.")
        office(args, "xlsx", AiActionKind.TABLE) { OfficeFiles.spreadsheet(it, sheets) }
    }

    private fun writeDocument() = tool(
        "write_document",
        "Make a Word file (.docx) such as a letter, report or summary. For quick notes use write_note.",
        {
            text("name", "File name", need = true)
            text("body", "The whole text in simple Markdown: # headings, lists, **bold**, *italic*, | tables |", need = true)
            text("folder_id", "Where to put it; default the top of the drive")
            text("file_id", "A .docx file to replace instead of making a new one; its old version is kept")
        }
    ) { args ->
        val body = args.need("body")
        office(args, "docx", AiActionKind.DOCUMENT) { OfficeFiles.document(it, body) }
    }

    private fun checklist() = tool(
        "edit_checklist",
        "Make a to-do list as a note, or add tasks to one and tick them off. To see the tasks of a list, use read_file.",
        {
            text("file_id", "An existing note; leave it out to make a new list")
            text("title", "Title of a new list")
            text("folder_id", "Where to put a new list; default the top of the drive")
            texts("add", "New tasks")
            texts("done", "Tasks to tick off, in the exact words of the note")
            texts("not_done", "Tasks to open again, in the exact words of the note")
            flag("remove_done", "true takes out everything that is ticked off")
        }
    ) { args ->
        val old = if (args.text("file_id") != null) file(args) else null
        if (old != null && old.extension.lowercase() !in NOTES) throw ToolException("${old.name} is not a note.")
        val before = old?.let { note ->
            (files.readNote(note.id) as? AppResult.Success)?.value ?: throw ToolException("The note could not be read. The device may be offline.")
        }.orEmpty()
        val title = old?.name?.substringBeforeLast('.') ?: args.need("title")
        var body = Checklist.add(before, args.texts("add"))
        var found = 0
        listOf(args.texts("done") to true, args.texts("not_done") to false).forEach { (names, done) ->
            if (names.isNotEmpty()) Checklist.mark(body, names, done).let { (next, count) ->
                body = next
                found += count
            }
        }
        val wanted = args.texts("done").size + args.texts("not_done").size
        if (wanted > 0 && found == 0) throw ToolException("None of these tasks is in the note. Read it first and use its exact words.")
        if (args.flag("remove_done") == true) body = Checklist.withoutDone(body)
        if (body == before) throw ToolException("Nothing would change.")
        val shown = (args.texts("add") + args.texts("done") + args.texts("not_done")).take(SAMPLE)
        Prepared(AiAction(AiActionKind.CHECKLIST, names = listOf(title), target = shown.joinToString().ifEmpty { null }), AiRisk.CHANGE) {
            when (val saved = files.saveNote(old?.id, old?.folderId ?: args.text("folder_id")?.let(ids::folderId), title, body)) {
                is AppResult.Success -> {
                    transfers.enqueueUpload(saved.value)
                    val open = Checklist.read(body).count { it.isTask && !it.done }
                    ToolOutput("Saved as ${ids.file(saved.value)}. $open tasks are open. ${wanted - found} were not found.", files = listOf(saved.value))
                }

                is AppResult.Failure -> throw ToolException("It did not work: ${saved.error}")
            }
        }
    }

    private fun highlight() = tool(
        "highlight_pdf",
        "Color words or sentences in a copy of a PDF. Read the PDF first and use its exact words. The original stays.",
        {
            text("file_id", "PDF file", need = true)
            texts("texts", "What to color, each at most one sentence", need = true)
            choice("color", "Default yellow", COLORS.keys.toList())
            text("name", "Name of the copy", need = true)
        }
    ) { args ->
        val file = file(args)
        if (!file.extension.equals("pdf", ignoreCase = true)) throw ToolException("${file.name} is not a PDF.")
        val texts = args.texts("texts").take(MAX_MARKS).ifEmpty { throw ToolException("Say what to color.") }
        val color = COLORS[args.text("color")] ?: COLORS.getValue("yellow")
        Prepared(AiAction(AiActionKind.PDF, names = listOf(file.name), target = args.need("name")), AiRisk.CHANGE) {
            fetching { pdfs.highlight(file, texts, color, args.need("name")) }?.made()
                ?: throw ToolException("None of these words were found. It may be a scan, or the words are written differently.")
        }
    }

    private fun cutVideo() = tool(
        "cut_video",
        "Save a part of a video, or only its sound, as a new file. The original stays.",
        {
            text("file_id", "An MP4, M4V, MOV or 3GP video", need = true)
            number("from_second", "Default the start")
            number("to_second", "Default the end")
            flag("sound_only", "true saves the sound as .m4a")
            text("name", "Name of the new file without extension", need = true)
        }
    ) { args ->
        val file = file(args)
        if (!VideoCutter.canCut(file)) throw ToolException("Only MP4, M4V, MOV and 3GP videos can be cut.")
        val length = fetching { videos.durationMs(file) }
        val from = ((args.number("from_second") ?: 0.0) * 1000).toLong().coerceAtLeast(0)
        val to = args.number("to_second")?.let { (it * 1000).toLong() }?.coerceAtMost(length) ?: length
        if (to - from < SHORTEST_MS) throw ToolException("The video is ${length / 1000} seconds long; choose a part of it.")
        Prepared(AiAction(AiActionKind.VIDEO, names = listOf(file.name), target = args.need("name")), AiRisk.CHANGE) {
            try {
                fetching { videos.cut(file, from, to, args.flag("sound_only") == true, args.need("name")) }.made()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ToolException) {
                throw e
            } catch (e: Exception) {
                throw ToolException("This video cannot be cut, or it has no sound.")
            }
        }
    }

    private suspend fun photos(args: ToolArgs): List<DriveFile> =
        select.chosen(args).filter { it.category == FileCategory.IMAGE }.ifEmpty { throw ToolException("Only photos can be used.") }

    private fun collage(maker: CollageMaker) = tool(
        "make_collage", "Put 2 to ${CollageMaker.MOST} photos together into one picture.",
        {
            texts("file_ids", "The photos, the most important one first", need = true)
            flag("first_large", "true shows the first one large with the others beside it")
            text("name", "Name of the picture without extension", need = true)
        }
    ) { args ->
        val chosen = photos(args)
        if (chosen.size !in 2..CollageMaker.MOST) throw ToolException("Choose 2 to ${CollageMaker.MOST} photos.")
        Prepared(AiAction(AiActionKind.COLLAGE, chosen.size, chosen.take(SAMPLE).map { it.name }, args.need("name")), AiRisk.CHANGE) {
            maker.make(chosen, args.flag("first_large") == true, args.need("name")).made()
        }
    }

    private fun slideshow() = tool("play_slideshow", "Show photos one after the other on the whole screen.", { selection() }) { args ->
        val chosen = photos(args).take(MAX_SLIDES)
        Prepared(AiAction(AiActionKind.OPEN, chosen.size, target = "slideshow")) {
            ToolOutput("Opened with ${chosen.size} photos.", open = AiDestination.Slideshow(chosen.map { it.id }))
        }
    }

    private companion object {
        const val SAMPLE = 5
        const val MAX_ROWS = 5_000
        const val MAX_MARKS = 40
        const val MAX_SLIDES = 300
        const val SHORTEST_MS = 500
        val NOTES = setOf("md", "txt", "markdown")
        val COLORS = mapOf("yellow" to 0xFFE066, "green" to 0xA8E6A1, "pink" to 0xFFB3C7, "blue" to 0xA5D8FF)
    }
}
