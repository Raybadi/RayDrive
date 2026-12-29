package com.drdisagree.teledrive.core.documents

import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.writer.PdfBuilder
import io.github.yuroyami.kitepdf.writer.StandardFont
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentToolsTest {

    private val folder = Files.createTempDirectory("documents").toFile()

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun pdf(name: String, vararg pages: String): File = File(folder, name).apply {
        val builder = PdfBuilder()
        pages.forEach { text ->
            builder.page(300.0, 400.0) { text(StandardFont.Helvetica, 12.0, 40.0, 300.0, text) }
        }
        writeBytes(builder.build())
    }

    private fun zip(name: String, vararg parts: Pair<String, String>): File = File(folder, name).apply {
        ZipOutputStream(outputStream()).use { zip ->
            parts.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun words(file: File) = DocumentReader.read(file).map { it.text.trim() }

    @Test
    fun `pdf pages are merged, picked, reordered and turned`() {
        val merged = File(folder, "merged.pdf")
        PdfTools.merge(listOf(pdf("a.pdf", "Alpha one", "Alpha two"), pdf("b.pdf", "Beta one")), merged)
        assertEquals(listOf("Alpha one", "Alpha two", "Beta one"), words(merged))

        val arranged = File(folder, "arranged.pdf")
        PdfTools.arrange(merged, listOf(PdfTools.PagePick(2, turn = 1), PdfTools.PagePick(0)), arranged)
        assertEquals(listOf("Beta one", "Alpha one"), words(arranged))
        PdfDocument.open(arranged.readBytes()).use {
            assertEquals(90, it.pages[0].rotationNormalized)
            assertEquals(0, it.pages[1].rotationNormalized)
        }
        assertTrue("Alpha two" !in arranged.readBytes().decodeToString())
    }

    @Test
    fun `photos become one page each`() {
        val image = BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB)
        val bytes = ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
        val target = File(folder, "photos.pdf")
        PdfTools.fromPhotos(List(2) { JpegPhoto(bytes, 40, 20) }, target)
        assertEquals(2, PdfTools.pageCount(target))
    }

    @Test
    fun `office files give up their words`() {
        val word = zip("a.docx", "word/document.xml" to "<w:d xmlns:w='w'><w:p><w:r><w:t>Total due</w:t></w:r></w:p><w:p><w:t>Rp 500</w:t></w:p></w:d>")
        assertEquals(listOf("Total due\nRp 500"), words(word))

        val sheet = zip(
            "a.xlsx",
            "xl/workbook.xml" to "<w><sheets><sheet name='Costs'/></sheets></w>",
            "xl/sharedStrings.xml" to "<sst><si><t>Rent</t></si></sst>",
            "xl/worksheets/sheet1.xml" to "<w><row><c r='A1' t='s'><v>0</v></c><c r='C1'><v>250</v></c></row></w>"
        )
        assertEquals(DocumentSection("Sheet Costs", "Rent\t\t250"), DocumentReader.read(sheet).single())

        val slides = zip("a.pptx", *(10 downTo 1).map { "ppt/slides/slide$it.xml" to "<a><p><t>Number $it</t></p></a>" }.toTypedArray())
        assertEquals((1..10).map { "Number $it" }, words(slides))
    }

    @Test(expected = IOException::class)
    fun `a document type declaration is refused`() {
        DocumentReader.read(zip("bad.docx", "word/document.xml" to "<!DOCTYPE x [<!ENTITY a 'b'>]><x>&a;</x>"))
    }
}
