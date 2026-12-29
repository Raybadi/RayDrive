package com.drdisagree.teledrive.core.documents

import androidx.datastore.preferences.core.edit
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.writer.PdfBuilder
import io.github.yuroyami.kitepdf.writer.PdfImage
import java.io.File

/** Rearranges PDF files without turning pages into pictures, so text stays text. */
object PdfTools {

    /** [index] counts from 0 in the original; [turn] is in steps of 90 degrees clockwise. */
    data class PagePick(val index: Int, val turn: Int = 0)

    fun pageCount(file: File): Int = open(file).use { it.pageCount }

    fun merge(files: List<File>, target: File) {
        require(files.size > 1)
        val opened = mutableListOf<PdfDocument>()
        try {
            files.mapTo(opened, ::open)
            val editor = opened.first().edit()
            opened.drop(1).forEach(editor::mergeDocument)
            target.writeBytes(editor.saveRewritten())
        } finally {
            opened.forEach { runCatching { it.close() } }
        }
    }

    /** Keeps only [pages], in that order. */
    fun arrange(file: File, pages: List<PagePick>, target: File) {
        require(pages.isNotEmpty() && pages.distinctBy { it.index }.size == pages.size)
        open(file).use { document ->
            val editor = document.edit()
            pages.filter { it.turn.mod(4) != 0 }.forEach { pick ->
                val page = document.pages[pick.index]
                editor.rotatePage(page, (page.rotationNormalized + pick.turn.mod(4) * 90) % 360)
            }
            editor.setPageOrder(pages.map { requireNotNull(document.pages[it.index].reference) })
            target.writeBytes(editor.saveRewritten())
        }
    }

    /** One A4 page per photo, turned to fit the photo and with a small margin. */
    fun fromPhotos(photos: List<JpegPhoto>, target: File) {
        require(photos.isNotEmpty())
        val builder = PdfBuilder()
        photos.forEach { photo ->
            val wide = photo.width > photo.height
            val pageWidth = if (wide) A4_LONG else A4_SHORT
            val pageHeight = if (wide) A4_SHORT else A4_LONG
            val scale = minOf((pageWidth - 2 * MARGIN) / photo.width, (pageHeight - 2 * MARGIN) / photo.height)
            val width = photo.width * scale
            val height = photo.height * scale
            builder.page(pageWidth, pageHeight) {
                drawImage(
                    PdfImage.jpeg(photo.bytes, photo.width, photo.height),
                    x = (pageWidth - width) / 2,
                    y = (pageHeight - height) / 2,
                    width = width,
                    height = height
                )
            }
        }
        target.writeBytes(builder.build())
    }

    private fun open(file: File): PdfDocument = PdfDocument.open(file.readBytes())

    private const val A4_SHORT = 595.0
    private const val A4_LONG = 842.0
    private const val MARGIN = 24.0
}
