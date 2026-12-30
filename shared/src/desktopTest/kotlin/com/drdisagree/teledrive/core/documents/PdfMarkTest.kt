package com.drdisagree.teledrive.core.documents

import io.github.yuroyami.kitepdf.PdfAnnotation
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.writer.PdfBuilder
import io.github.yuroyami.kitepdf.writer.StandardFont
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfMarkTest {

    private val folder = Files.createTempDirectory("marks").toFile()

    @After
    fun close() {
        folder.deleteRecursively()
    }

    private fun sample(turn: Int = 0): File {
        val bytes = PdfBuilder().apply {
            page(400.0, 600.0) {
                beginText()
                setFont(StandardFont.Helvetica, 20.0)
                moveText(40.0, 540.0)
                showText("Harga total Rp500 jatuh tempo")
                moveText(0.0, -40.0)
                showText("besok pagi saja")
                endText()
            }
        }.build()
        val plain = File(folder, "plain.pdf").apply { writeBytes(bytes) }
        if (turn == 0) return plain
        return File(folder, "turned.pdf").also { PdfTools.arrange(plain, listOf(PdfTools.PagePick(0, turn)), it) }
    }

    private fun words(file: File) = PdfDocument.open(file.readBytes()).use { PdfTools.wordsOf(it.pages[0]) }

    @Test
    fun `words are where they are seen`() {
        val first = words(sample()).all.first()
        assertEquals("Harga", first.text)
        assertEquals(40 / 400f, first.box.left, 0.02f)
        // The baseline is 60 points from the top.
        assertTrue("${first.box}", first.box.top in 0.05f..0.09f && first.box.bottom in 0.095f..0.12f)
    }

    @Test
    fun `picking runs over lines and reads backwards too`() {
        val words = words(sample())
        val jatuh = words.all.first { it.text == "jatuh" }.box
        val pagi = words.all.first { it.text == "pagi" }.box
        val (lines, text) = words.between(jatuh.left, jatuh.top, pagi.right, pagi.bottom)!!
        assertEquals("jatuh tempo besok pagi", text)
        assertEquals(2, lines.size)
        assertEquals(text, words.between(pagi.right, pagi.bottom, jatuh.left, jatuh.top)!!.second)
        assertNull(words.between(0.5f, 0.9f, 0.9f, 0.95f))
        assertEquals(1, words.find("jatuh  Tempo,").size)
        assertEquals(0, words.find("tempo jatuh").size)
    }

    @Test
    fun `marks lie over the words on turned pages as well`() {
        for (turn in 0..3) {
            val file = sample(turn)
            val word = words(file).all.first { it.text.startsWith("Rp") }.box
            val target = File(folder, "marked$turn.pdf")
            PdfTools.mark(
                file, listOf(PdfMark.Highlight(0, listOf(word), 0xFFE066), PdfMark.Note(0, 0.5f, 0.5f, "Cek lagi — penting ✓")), target
            )
            PdfDocument.open(target.readBytes()).use { document ->
                val notes = document.pages[0].annotations
                assertEquals(2, notes.size)
                assertEquals("Cek lagi — penting ✓", notes.first { it.subtype == PdfAnnotation.Subtype.Text }.contents)
                val quad = notes.first { it.subtype == PdfAnnotation.Subtype.Highlight }.quadPoints!!
                // In the page's own coordinates the word stands in the same place however it is turned.
                val left = quad.filterIndexed { i, _ -> i % 2 == 0 }.min()
                val bottom = quad.filterIndexed { i, _ -> i % 2 == 1 }.min()
                assertTrue("turn $turn: $left $bottom", left in 130.0..175.0 && bottom in 528.0..541.0)
            }
        }
    }
}
