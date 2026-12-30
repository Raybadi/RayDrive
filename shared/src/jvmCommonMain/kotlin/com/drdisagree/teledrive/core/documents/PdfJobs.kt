package com.drdisagree.teledrive.core.documents

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.domain.model.DriveFile
import io.github.yuroyami.kitepdf.PdfDocument
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** PDF work on files of the drive; every result is a new file and the originals stay. */
class PdfJobs(
    private val fetcher: FileFetcher,
    private val generated: GeneratedFiles,
    private val photos: PhotoCodec
) {

    class NotFetched : Exception("A file could not be fetched")

    suspend fun pageCount(file: DriveFile): Int =
        fetcher.withFile(file) { withContext(Dispatchers.IO) { PdfTools.pageCount(it) } } ?: throw NotFetched()

    suspend fun merge(files: List<DriveFile>, name: String, folderId: String?): AppResult<DriveFile> =
        generated.save(pdfName(name), folderId) { target -> withAll(files) { PdfTools.merge(it, target) } }

    suspend fun arrange(
        file: DriveFile,
        pages: List<PdfTools.PagePick>,
        name: String,
        folderId: String?
    ): AppResult<DriveFile> = generated.save(pdfName(name), folderId) { target ->
        fetcher.withFile(file) { PdfTools.arrange(it, pages, target) } ?: throw NotFetched()
    }

    suspend fun fromPhotos(files: List<DriveFile>, name: String, folderId: String?): AppResult<DriveFile> =
        generated.save(pdfName(name), folderId) { target ->
            // One at a time, because a full photo can take a hundred megabytes while it is decoded.
            val pages = files.map { file ->
                fetcher.withFile(file) { photos.jpeg(it, MAX_PHOTO_SIDE) } ?: throw NotFetched()
            }
            PdfTools.fromPhotos(pages, target)
        }

    suspend fun needsPassword(file: DriveFile): Boolean =
        fetcher.withFile(file) { withContext(Dispatchers.IO) { PdfTools.needsPassword(it) } } ?: throw NotFetched()

    suspend fun protect(file: DriveFile, password: String, name: String): AppResult<DriveFile> =
        fromOne(file, name) { source, target -> PdfTools.protect(source, password, target) }

    suspend fun unprotect(file: DriveFile, password: String, name: String): AppResult<DriveFile> =
        fromOne(file, name) { source, target -> PdfTools.unprotect(source, password, target) }

    suspend fun watermark(file: DriveFile, text: String, name: String): AppResult<DriveFile> =
        fromOne(file, name) { source, target -> PdfTools.watermark(source, text, target) }

    suspend fun sign(file: DriveFile, ink: Ink, place: PdfTools.Place, name: String): AppResult<DriveFile> =
        fromOne(file, name) { source, target -> PdfTools.sign(source, ink, place, target) }

    suspend fun mark(file: DriveFile, marks: List<PdfMark>, name: String): AppResult<DriveFile> =
        fromOne(file, name) { source, target -> PdfTools.mark(source, marks, target) }

    /** Colors every place where one of [texts] stands; returns null when none of them does. */
    suspend fun highlight(file: DriveFile, texts: List<String>, rgb: Int, name: String): AppResult<DriveFile>? {
        val marks = fetcher.withFile(file) { copy ->
            withContext(Dispatchers.IO) {
                PdfDocument.open(copy.readBytes()).use { document ->
                    document.pages.flatMapIndexed { index, page ->
                        val words = PdfTools.wordsOf(page)
                        texts.flatMap { words.find(it) }.map { PdfMark.Highlight(index, it, rgb) }
                    }
                }
            }
        } ?: throw NotFetched()
        return if (marks.isEmpty()) null else mark(file, marks, name)
    }

    private suspend fun fromOne(file: DriveFile, name: String, make: (File, File) -> Unit): AppResult<DriveFile> =
        generated.save(pdfName(name), file.folderId) { target -> fetcher.withFile(file) { make(it, target) } ?: throw NotFetched() }

    /** Fetched copies vanish when their block ends, so the blocks are nested until all are there. */
    private suspend fun withAll(rest: List<DriveFile>, ready: List<File> = emptyList(), use: suspend (List<File>) -> Unit) {
        if (rest.isEmpty()) return use(ready)
        fetcher.withFile(rest.first()) { withAll(rest.drop(1), ready + it, use) } ?: throw NotFetched()
    }

    private fun pdfName(name: String): String {
        val clean = name.trim().ifEmpty { "Document" }
        return if (clean.endsWith(".pdf", ignoreCase = true)) clean else "$clean.pdf"
    }

    private companion object {
        const val MAX_PHOTO_SIDE = 2_400
    }
}
