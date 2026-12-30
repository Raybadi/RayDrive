package com.drdisagree.teledrive.core.documents

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficeFilesTest {

    private val folder = Files.createTempDirectory("office").toFile()

    @After
    fun close() {
        System.getenv("OFFICE_OUT")?.let { out -> folder.listFiles()!!.forEach { it.copyTo(File(out, it.name), overwrite = true) } }
        folder.deleteRecursively()
    }

    private fun part(file: File, name: String) = ZipFile(file).use { it.getInputStream(it.getEntry(name)).readBytes().decodeToString() }

    @Test
    fun `numbers count, phone numbers keep their zeros and strange formulas stay text`() {
        val file = File(folder, "a.xlsx")
        OfficeFiles.spreadsheet(
            file,
            listOf(
                OfficeFiles.Sheet(
                    "Struk: Januari/2026",
                    listOf(
                        listOf("Tanggal", "Toko & warung", "Jumlah"), listOf("2026-01-31", "Toko <A>", "15000"),
                        listOf("2026-13-40", "081234567890", "12.5"), listOf("", "=HYPERLINK(\"http://x\")", "=sum(C2:C3)")
                    )
                ),
                OfficeFiles.Sheet("struk januari2026", listOf(listOf("A")))
            )
        )
        val sheet = part(file, "xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("<c r=\"A2\" s=\"3\"><v>46053</v></c>"))
        assertTrue(sheet.contains("<c r=\"C2\" s=\"2\"><v>15000</v></c>"))
        assertTrue(sheet.contains("<f>SUM(C2:C3)</f><v>15012.5</v>"))
        assertEquals(1, Regex("<f>").findAll(sheet).count())
        val sections = DocumentReader.read(file)
        assertEquals(2, sections.size)
        assertTrue(sections[0].text, sections[0].text.contains("081234567890") && sections[0].text.contains("Toko <A>"))
    }

    @Test
    fun `a document keeps its words, marks and tables`() {
        val file = File(folder, "a.docx")
        OfficeFiles.document(
            file, "# Laporan\n\nHalo **Budi**, 3 * 4 * 5 dan *miring*.\n- satu\n  - dua\n1. tiga\n- [x] beres\n\n| Nama | Harga |\n|---|---:|\n| Kopi | 5 |\n\u0001Akhir"
        )
        val xml = part(file, "word/document.xml")
        assertTrue(xml.contains("<w:rPr><w:b/></w:rPr><w:t xml:space=\"preserve\">Budi</w:t>"))
        assertTrue(xml.contains("<w:rPr><w:i/></w:rPr><w:t xml:space=\"preserve\">miring</w:t>"))
        assertEquals(1, Regex("<w:i/>").findAll(xml).count())
        assertEquals(2, Regex("<w:tr>").findAll(xml).count())
        val text = DocumentReader.read(file).single().text
        listOf("Laporan", "3 * 4 * 5", "☑ beres", "Kopi", "Akhir").forEach { assertTrue("$it in $text", text.contains(it)) }
    }
}
