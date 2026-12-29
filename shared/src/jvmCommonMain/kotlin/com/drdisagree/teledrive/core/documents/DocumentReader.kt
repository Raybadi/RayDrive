package com.drdisagree.teledrive.core.documents

import io.github.yuroyami.kitepdf.PdfDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/** Gets the plain words out of PDF, Office, OpenDocument and EPUB files, all on this device. */
object DocumentReader {

    val extensions = setOf("pdf", "docx", "xlsx", "pptx", "odt", "ods", "odp", "epub")

    /** Throws when the file is damaged or locked with a password. */
    fun read(file: File, extension: String = file.extension): List<DocumentSection> {
        val sections = when (extension.lowercase()) {
            "pdf" -> pdf(file)
            "docx" -> zip(file) { listOf(DocumentSection(null, it.words("word/document.xml", Word))) }
            "pptx" -> zip(file, ::slides)
            "xlsx" -> zip(file, ::sheets)
            "odt", "ods", "odp" -> zip(file) { listOf(DocumentSection(null, it.words("content.xml", OpenDocument))) }
            "epub" -> zip(file, ::chapters)
            else -> emptyList()
        }
        return sections.map { it.copy(text = it.text.tidy()) }.filter { it.text.isNotEmpty() }
    }

    private fun pdf(file: File): List<DocumentSection> = PdfDocument.open(file.readBytes()).use { document ->
        document.pages.mapIndexed { index, page -> DocumentSection("Page ${index + 1}", page.extractText()) }
    }

    private fun <T> zip(file: File, read: (ZipFile) -> T): T = ZipFile(file).use(read)

    private fun slides(zip: ZipFile): List<DocumentSection> = zip.numbered("ppt/slides/slide")
        .mapIndexed { index, name -> DocumentSection("Slide ${index + 1}", zip.words(name, Slide)) }

    private fun ZipFile.numbered(prefix: String): List<String> = entries().asSequence().map { it.name }
        .filter { it.startsWith(prefix) && it.endsWith(".xml") }
        .mapNotNull { name -> name.removePrefix(prefix).removeSuffix(".xml").toIntOrNull()?.let { it to name } }
        .sortedBy { it.first }.map { it.second }.toList()

    private fun sheets(zip: ZipFile): List<DocumentSection> {
        val shared = SharedStrings().also { zip.parse("xl/sharedStrings.xml", it) }.values
        val names = SheetNames().also { zip.parse("xl/workbook.xml", it) }.values
        return zip.numbered("xl/worksheets/sheet").mapIndexed { index, name ->
            val rows = SheetRows(shared).also { zip.parse(name, it) }.text
            DocumentSection("Sheet " + (names.getOrNull(index) ?: "${index + 1}"), rows.toString())
        }
    }

    private fun chapters(zip: ZipFile): List<DocumentSection> = zip.entries().asSequence()
        .filter { entry -> CHAPTERS.any { entry.name.endsWith(it, ignoreCase = true) } }
        .map { entry ->
            val html = zip.bytes(entry.name)?.decodeToString().orEmpty()
            DocumentSection(
                null,
                html.replace(NOT_TEXT, " ").replace(LINE_ENDS, "\n").replace(TAGS, "")
                    .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            )
        }.toList()

    /** Which elements hold words and which end a line, by local name. */
    private open class Shape(val text: Set<String>, val lines: Set<String>, val tabs: Set<String>)
    private object Word : Shape(setOf("t"), setOf("p", "br", "tr"), setOf("tab", "tc"))
    private object Slide : Shape(setOf("t"), setOf("p", "br", "tr"), setOf("tc"))
    private object OpenDocument : Shape(setOf("p", "h", "span", "a"), setOf("p", "h", "table-row"), setOf("tab", "table-cell"))

    private fun ZipFile.words(name: String, shape: Shape): String =
        Words(shape).also { parse(name, it) }.result.toString()

    private class Words(private val shape: Shape) : DefaultHandler() {
        val result = StringBuilder()
        private var inside = 0

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            if (local(qName) in shape.text) inside++
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            val name = local(qName)
            if (name in shape.text) inside--
            if (name in shape.tabs) result.append('\t')
            if (name in shape.lines) result.append('\n')
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inside > 0) result.append(ch, start, length)
        }
    }

    private class SharedStrings : DefaultHandler() {
        val values = mutableListOf<String>()
        private val current = StringBuilder()
        private var inside = false

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            when (local(qName)) {
                "si" -> current.clear()
                "t" -> inside = true
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            when (local(qName)) {
                "si" -> values += current.toString()
                "t" -> inside = false
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inside) current.append(ch, start, length)
        }
    }

    private class SheetNames : DefaultHandler() {
        val values = mutableListOf<String>()

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            if (local(qName) == "sheet") values += attributes?.getValue("name").orEmpty()
        }
    }

    private class SheetRows(private val shared: List<String>) : DefaultHandler() {
        val text = StringBuilder()
        private val value = StringBuilder()
        private var type: String? = null
        private var column = 0
        private var written = 0
        private var inside = false

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            when (local(qName)) {
                "row" -> written = 0
                "c" -> {
                    type = attributes?.getValue("t")
                    column = attributes?.getValue("r")?.let(::columnOf) ?: written
                    value.clear()
                }

                "v", "t" -> inside = true
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            when (local(qName)) {
                "v", "t" -> inside = false
                "row" -> text.append('\n')
                "c" -> {
                    // Empty cells are left out of the file, so the gap is filled to keep columns apart.
                    while (written < minOf(column, MAX_COLUMNS)) {
                        text.append('\t')
                        written++
                    }
                    text.append(if (type == "s") shared.getOrNull(value.toString().toIntOrNull() ?: -1).orEmpty() else value)
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inside) value.append(ch, start, length)
        }

        private fun columnOf(cell: String): Int =
            cell.takeWhile { it.isLetter() }.fold(0) { sum, char -> sum * 26 + (char.uppercaseChar() - 'A' + 1) } - 1
    }

    private fun ZipFile.bytes(name: String): ByteArray? {
        val entry = getEntry(name) ?: return null
        // The stated size can lie, so the reading itself stops at the limit too.
        val bytes = getInputStream(entry).use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                if (output.size() > MAX_PART_BYTES) throw IOException("A part of this document is too large")
            }
            output.toByteArray()
        }
        return bytes
    }

    private fun ZipFile.parse(name: String, handler: DefaultHandler) {
        val bytes = bytes(name) ?: return
        // Office files never declare a DOCTYPE; one is only there to expand into something harmful.
        if ("<!DOCTYPE" in bytes.decodeToString(0, minOf(bytes.size, PROLOG_BYTES))) throw IOException("Unexpected DOCTYPE")
        val factory = SAXParserFactory.newInstance()
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        factory.newSAXParser().parse(ByteArrayInputStream(bytes), handler)
    }

    private fun local(name: String): String = name.substringAfter(':')

    private fun String.tidy(): String = lineSequence().map { it.trimEnd() }.joinToString("\n")
        .replace(BLANK_LINES, "\n\n").trim()

    private const val MAX_PART_BYTES = 48 * 1024 * 1024
    private const val PROLOG_BYTES = 4 * 1024
    private const val MAX_COLUMNS = 200
    private val CHAPTERS = listOf(".xhtml", ".html", ".htm")
    private val NOT_TEXT = Regex("(?is)<(script|style|head)\\b.*?</\\1>")
    private val LINE_ENDS = Regex("(?i)</(p|div|h[1-6]|li|tr)>|<br\\s*/?>")
    private val TAGS = Regex("<[^>]*>")
    private val BLANK_LINES = Regex("\n{3,}")
}
