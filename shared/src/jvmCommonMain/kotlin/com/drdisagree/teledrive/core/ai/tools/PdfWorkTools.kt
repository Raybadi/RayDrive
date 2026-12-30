package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PageRange
import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class PdfWorkTools(private val jobs: PdfJobs, private val select: FileSelector) {

    private val ids get() = select.ids

    fun all(): List<AppTool> = listOf(merge(), arrange(), fromPhotos())

    private fun ToolSchema.output() {
        text("name", "Name of the new file", need = true)
        text("folder_id", "Where to put it; default next to the first file")
    }

    private fun merge() = tool(
        "merge_pdfs", "Join PDF files into a new one, in the given order. The originals stay.",
        {
            texts("file_ids", "PDF files in order, at most $MAX_FILES", need = true)
            output()
        }
    ) { args ->
        val chosen = inOrder(args).onEach(::needPdf)
        if (chosen.size !in 2..MAX_FILES) throw ToolException("Give 2 to $MAX_FILES files.")
        make(args, chosen) { name, folder -> jobs.merge(chosen, name, folder) }
    }

    private fun arrange() = tool(
        "arrange_pdf",
        "Make a new PDF from chosen pages of one PDF: to split it, take pages out, change their order or turn " +
                "them. The original stays.",
        {
            text("file_id", "PDF file", need = true)
            text("pages", "Pages to keep in the wanted order, such as \"1-3,7,5\"", need = true)
            number("turn", "Degrees to turn these pages clockwise: 90, 180 or 270")
            output()
        }
    ) { args ->
        val file = select.chosen(ToolArgs(JsonObject(mapOf("file_ids" to JsonArray(listOf(JsonPrimitive(args.need("file_id")))))))).single()
        needPdf(file)
        val count = reading { jobs.pageCount(file) }
        val pages = PageRange.parse(args.need("pages"), count)
            ?: throw ToolException("Pages must look like 1-3,7 and lie between 1 and $count.")
        val turn = (args.number("turn")?.toInt() ?: 0) / 90
        make(args, listOf(file)) { name, folder ->
            jobs.arrange(file, pages.map { PdfTools.PagePick(it - 1, turn) }, name, folder)
        }
    }

    private fun fromPhotos() = tool(
        "photos_to_pdf", "Make a PDF with one page per photo, in the given order. The photos stay.",
        {
            texts("file_ids", "Photos in order, at most $MAX_PHOTOS", need = true)
            output()
        }
    ) { args ->
        val chosen = inOrder(args)
        if (chosen.any { it.category != FileCategory.IMAGE }) throw ToolException("Only photos can be used.")
        if (chosen.size > MAX_PHOTOS) throw ToolException("At most $MAX_PHOTOS photos at a time.")
        make(args, chosen) { name, folder -> jobs.fromPhotos(chosen, name, folder) }
    }

    private suspend fun inOrder(args: ToolArgs): List<DriveFile> = select.chosen(args)

    private fun needPdf(file: DriveFile) {
        if (!file.extension.equals("pdf", ignoreCase = true)) throw ToolException("${file.name} is not a PDF.")
    }

    private suspend fun <T> reading(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: PdfJobs.NotFetched) {
        throw ToolException("A file could not be fetched. The device may be offline.")
    } catch (e: Exception) {
        SafeLog.w(TAG, "A PDF could not be worked on", e)
        throw ToolException("A file is damaged or locked with a password.")
    }

    private fun make(
        args: ToolArgs,
        from: List<DriveFile>,
        run: suspend (String, String?) -> AppResult<DriveFile>
    ): Prepared {
        val name = args.need("name")
        val folder = args.text("folder_id")?.let { ids.folderId(it) } ?: from.first().folderId.takeIf { args.text("folder_id") == null }
        return Prepared(
            AiAction(AiActionKind.PDF, from.size, from.take(SAMPLE).map { it.name }, name), AiRisk.CHANGE
        ) {
            when (val made = reading { run(name, folder) }) {
                is AppResult.Success -> ToolOutput("Made ${ids.file(made.value.id)} ${made.value.name}.", files = listOf(made.value.id))
                is AppResult.Failure -> throw ToolException("It did not work: ${made.error}")
            }
        }
    }

    private companion object {
        const val TAG = "PdfWorkTools"
        const val SAMPLE = 5
        const val MAX_FILES = 30
        const val MAX_PHOTOS = 60
    }
}
