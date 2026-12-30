package com.drdisagree.teledrive.core.documents

import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.mapNotNull

/** Writes simple Word and Excel files that open anywhere, without any library. */
object OfficeFiles {

    class Sheet(val name: String, val rows: List<List<String>>)

    /**
     * The first row of a sheet is its heading. Plain numbers and dates like 2026-01-31 become real ones, and
     * =SUM(B2:B9) and its few relatives are formulas. Anything else that looks like one stays text, because
     * cells often come from files of other people.
     */
    fun spreadsheet(target: File, sheets: List<Sheet>) {
        require(sheets.isNotEmpty() && sheets.all { it.rows.isNotEmpty() })
        val names = mutableListOf<String>()
        sheets.forEachIndexed { index, sheet ->
            val clean = sheet.name.filterNot { it in "[]:*?/\\'" }.trim().take(MAX_SHEET_NAME).ifEmpty { "Sheet${index + 1}" }
            names += if (names.any { it.equals(clean, ignoreCase = true) }) "${clean.take(MAX_SHEET_NAME - 4)} ${index + 1}" else clean
        }
        zip(target) {
            part(
                "[Content_Types].xml",
                types(
                    "xl/workbook.xml" to "$SHEET_ML.sheet.main+xml", "xl/styles.xml" to "$SHEET_ML.styles+xml",
                    *Array(sheets.size) { "xl/worksheets/sheet${it + 1}.xml" to "$SHEET_ML.worksheet+xml" }
                )
            )
            part("_rels/.rels", links("officeDocument" to "xl/workbook.xml"))
            part(
                "xl/workbook.xml",
                "<workbook xmlns=\"$MAIN\" xmlns:r=\"$REL\"><sheets>" +
                        names.mapIndexed { index, name -> "<sheet name=\"${esc(name)}\" sheetId=\"${index + 1}\" r:id=\"rId${index + 1}\"/>" }.joinToString("") +
                        "</sheets><calcPr calcId=\"0\" fullCalcOnLoad=\"1\"/></workbook>"
            )
            part(
                "xl/_rels/workbook.xml.rels",
                links(*Array(sheets.size) { "worksheet" to "worksheets/sheet${it + 1}.xml" }, "styles" to "styles.xml")
            )
            part("xl/styles.xml", STYLES)
            sheets.forEachIndexed { index, sheet -> part("xl/worksheets/sheet${index + 1}.xml", sheetXml(sheet.rows)) }
        }
    }

    private fun sheetXml(rows: List<List<String>>): String = buildString {
        append("<worksheet xmlns=\"$MAIN\"><sheetViews><sheetView workbookViewId=\"0\">")
        append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols>")
        for (column in 0 until rows.maxOf { it.size }.coerceAtLeast(1)) {
            val widest = rows.maxOf { it.getOrNull(column)?.length ?: 0 }
            append("<col min=\"${column + 1}\" max=\"${column + 1}\" width=\"${(widest + 3).coerceIn(9, 60)}\" customWidth=\"1\"/>")
        }
        append("</cols><sheetData>")
        rows.forEachIndexed { at, row ->
            append("<row r=\"${at + 1}\">")
            row.forEachIndexed { column, value -> append(cell("${letters(column)}${at + 1}", value.trim(), at == 0, rows)) }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun cell(place: String, value: String, heading: Boolean, rows: List<List<String>>): String {
        if (value.isEmpty()) return ""
        if (!heading) {
            if (NUMBER.matches(value)) return "<c r=\"$place\" s=\"2\"><v>$value</v></c>"
            if (DAY.matches(value)) runCatching { LocalDate.parse(value) }.getOrNull()?.let {
                return "<c r=\"$place\" s=\"3\"><v>${ChronoUnit.DAYS.between(FIRST_DAY, it)}</v></c>"
            }
            FORMULA.matchEntire(value.uppercase())?.let { found ->
                val result = calculate(found.groupValues, rows)
                return "<c r=\"$place\" s=\"4\"><f>${found.value.drop(1)}</f>${result?.let { "<v>$it</v>" }.orEmpty()}</c>"
            }
        }
        return "<c r=\"$place\" t=\"inlineStr\" s=\"${if (heading) 1 else 0}\"><is><t xml:space=\"preserve\">${esc(value)}</t></is></c>"
    }

    /** For readers that show the stored result instead of working it out; null where that needs another formula. */
    private fun calculate(parts: List<String>, rows: List<List<String>>): String? {
        val (_, name, left, top, right, bottom) = parts
        val cells = (top.toInt()..bottom.toInt().coerceAtMost(rows.size)).flatMap { row ->
            (number(left)..number(right)).mapNotNull { rows.getOrNull(row - 1)?.getOrNull(it)?.trim() }
        }
        if (cells.any { it.startsWith("=") }) return null
        val numbers = cells.filter(NUMBER::matches).map(String::toBigDecimal)
        val sum = numbers.fold(BigDecimal.ZERO, BigDecimal::add)
        return when (name) {
            "SUM" -> sum
            "COUNT" -> numbers.size.toBigDecimal()
            "MIN" -> numbers.minOrNull()
            "MAX" -> numbers.maxOrNull()
            else -> if (numbers.isEmpty()) null else sum.divide(numbers.size.toBigDecimal(), MathContext.DECIMAL64)
        }?.toPlainString()
    }

    private operator fun <T> List<T>.component6() = this[5]

    private fun number(letters: String) = letters.fold(0) { all, letter -> all * 26 + (letter - 'A' + 1) } - 1

    private fun letters(column: Int): String =
        if (column < 26) "${'A' + column}" else letters(column / 26 - 1) + ('A' + column % 26)

    /** Turns simple Markdown into a Word file: headings, lists, tasks, tables, bold and italic. */
    fun document(target: File, markdown: String) {
        val lines = markdown.lines()
        val body = StringBuilder()
        var at = 0
        while (at < lines.size) {
            val line = lines[at].trimEnd()
            if (isRow(line)) {
                val table = lines.drop(at).takeWhile(::isRow)
                body.append(table(table))
                at += table.size
                continue
            }
            at++
            val heading = HEADING.matchEntire(line)
            val task = TASK.matchEntire(line)
            val bullet = BULLET.matchEntire(line)
            val numbered = NUMBERED.matchEntire(line)
            body.append(
                when {
                    line.isBlank() || line.trim() == "---" -> ""
                    heading != null -> paragraph(heading.groupValues[2], "Heading${heading.groupValues[1].length.coerceAtMost(3)}")
                    task != null -> paragraph((if (task.groupValues[2] == " ") "☐ " else "☑ ") + task.groupValues[3], indent = level(task.groupValues[1]))
                    bullet != null -> paragraph("•\t" + bullet.groupValues[2], indent = level(bullet.groupValues[1]))
                    numbered != null -> paragraph("${numbered.groupValues[2]}.\t" + numbered.groupValues[3], indent = level(numbered.groupValues[1]))
                    line.startsWith("> ") -> paragraph("*${line.drop(2)}*", indent = 1)
                    else -> paragraph(line)
                }
            )
        }
        zip(target) {
            part("[Content_Types].xml", types("word/document.xml" to "$WORD_ML.document.main+xml", "word/styles.xml" to "$WORD_ML.styles+xml"))
            part("_rels/.rels", links("officeDocument" to "word/document.xml"))
            part("word/_rels/document.xml.rels", links("styles" to "styles.xml"))
            part("word/styles.xml", WORD_STYLES)
            part(
                "word/document.xml",
                "<w:document xmlns:w=\"$WORD\"><w:body>$body<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
                        "<w:pgMar w:top=\"1440\" w:right=\"1300\" w:bottom=\"1440\" w:left=\"1300\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>" +
                        "</w:sectPr></w:body></w:document>"
            )
        }
    }

    private fun level(space: String) = 1 + space.replace("\t", "    ").length / 2

    private fun isRow(line: String) = line.trim().let { it.length > 2 && it.startsWith("|") && it.endsWith("|") }

    private fun table(lines: List<String>): String {
        val rows = lines.map { it.trim().trim('|').split('|').map(String::trim) }
            .filterNot { row -> row.all { cell -> cell.isNotEmpty() && cell.all { it in "-:" } } }
        val columns = rows.maxOfOrNull { it.size } ?: return ""
        val width = TEXT_WIDTH / columns
        return buildString {
            append("<w:tbl><w:tblPr><w:tblStyle w:val=\"Table\"/><w:tblW w:w=\"$TEXT_WIDTH\" w:type=\"dxa\"/></w:tblPr><w:tblGrid>")
            repeat(columns) { append("<w:gridCol w:w=\"$width\"/>") }
            append("</w:tblGrid>")
            rows.forEachIndexed { index, row ->
                append("<w:tr>")
                repeat(columns) { column ->
                    val text = row.getOrElse(column) { "" }
                    append("<w:tc><w:tcPr><w:tcW w:w=\"$width\" w:type=\"dxa\"/></w:tcPr>")
                    append(paragraph(if (index == 0 && text.isNotEmpty()) "**${text.replace("**", "")}**" else text)).append("</w:tc>")
                }
                append("</w:tr>")
            }
            append("</w:tbl><w:p/>")
        }
    }

    private fun paragraph(text: String, style: String? = null, indent: Int = 0): String {
        val look = style?.let { "<w:pStyle w:val=\"$it\"/>" }.orEmpty() +
                if (indent > 0) "<w:tabs><w:tab w:val=\"left\" w:pos=\"${indent * 360}\"/></w:tabs><w:ind w:left=\"${indent * 360}\" w:hanging=\"360\"/>" else ""
        return "<w:p>${if (look.isEmpty()) "" else "<w:pPr>$look</w:pPr>"}${runs(text)}</w:p>"
    }

    private fun runs(text: String): String = buildString {
        var from = 0
        fun plain(piece: String, look: String = "") {
            if (piece.isEmpty()) return
            append("<w:r>").append(if (look.isEmpty()) "" else "<w:rPr>$look</w:rPr>")
            piece.split('\t').forEachIndexed { index, part ->
                if (index > 0) append("<w:tab/>")
                append("<w:t xml:space=\"preserve\">${esc(part)}</w:t>")
            }
            append("</w:r>")
        }
        STRESS.findAll(text).forEach { found ->
            plain(text.substring(from, found.range.first))
            val bold = found.groupValues[1]
            if (bold.isNotEmpty()) plain(bold, "<w:b/>") else plain(found.groupValues[2], "<w:i/>")
            from = found.range.last + 1
        }
        plain(text.substring(from))
    }

    private class Parts(private val zip: ZipOutputStream) {
        fun part(name: String, xml: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n$xml".encodeToByteArray())
            zip.closeEntry()
        }
    }

    private fun zip(target: File, write: Parts.() -> Unit) = ZipOutputStream(target.outputStream().buffered()).use { Parts(it).write() }

    private fun types(vararg parts: Pair<String, String>) =
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                parts.joinToString("") { (name, type) -> "<Override PartName=\"/$name\" ContentType=\"$type\"/>" } + "</Types>"

    private fun links(vararg targets: Pair<String, String>) =
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                targets.withIndex().joinToString("") { (index, link) ->
                    "<Relationship Id=\"rId${index + 1}\" Type=\"$REL/${link.first}\" Target=\"${link.second}\"/>"
                } + "</Relationships>"

    /** Letters that XML does not allow at all would make the whole file unreadable. */
    private fun esc(text: String) = text.filter { it >= ' ' || it == '\t' || it == '\n' }.filterNot { it == '\uFFFE' || it == '\uFFFF' }
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private const val MAX_SHEET_NAME = 31
    private const val TEXT_WIDTH = 9_306
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val SHEET_ML = "application/vnd.openxmlformats-officedocument.spreadsheetml"
    private const val WORD_ML = "application/vnd.openxmlformats-officedocument.wordprocessingml"
    private val FIRST_DAY = LocalDate.of(1899, 12, 30)

    /** Leading zeros and very long numbers are phone or account numbers and must keep every digit. */
    private val NUMBER = Regex("-?(0|[1-9]\\d{0,14})(\\.\\d{1,10})?")
    private val DAY = Regex("\\d{4}-\\d{2}-\\d{2}")
    private val FORMULA = Regex("=(SUM|AVERAGE|COUNT|MIN|MAX)\\(([A-Z]{1,2})([1-9]\\d{0,5}):([A-Z]{1,2})([1-9]\\d{0,5})\\)")
    private val HEADING = Regex("(#{1,6}) +(.+?)#*")
    private val TASK = Regex("(\\s*)[-*+] \\[([ xX])] ?(.*)")
    private val BULLET = Regex("(\\s*)[-*+] +(.*)")
    private val NUMBERED = Regex("(\\s*)(\\d{1,3})[.)] +(.*)")
    private val STRESS = Regex("\\*\\*(.+?)\\*\\*|(?<![*\\w])\\*([^*\\s][^*]*?)\\*(?![*\\w])")

    private const val STYLES = "<styleSheet xmlns=\"$MAIN\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
            "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
            "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>" +
            "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE3EAFF\"/></patternFill></fill></fills>" +
            "<borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"5\"><xf/>" +
            "<xf fontId=\"1\" fillId=\"2\" applyFont=\"1\" applyFill=\"1\"/><xf numFmtId=\"0\"/>" +
            "<xf numFmtId=\"14\" applyNumberFormat=\"1\"/><xf fontId=\"1\" applyFont=\"1\"/></cellXfs>" +
            "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>"

    private fun heading(level: Int, size: Int) = "<w:style w:type=\"paragraph\" w:styleId=\"Heading$level\"><w:name w:val=\"heading $level\"/>" +
            "<w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:pPr><w:keepNext/><w:spacing w:before=\"280\" w:after=\"100\"/>" +
            "<w:outlineLvl w:val=\"${level - 1}\"/></w:pPr><w:rPr><w:b/><w:sz w:val=\"$size\"/></w:rPr></w:style>"

    private val WORD_STYLES = "<w:styles xmlns:w=\"$WORD\"><w:docDefaults><w:rPrDefault><w:rPr>" +
            "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/><w:sz w:val=\"22\"/></w:rPr></w:rPrDefault>" +
            "<w:pPrDefault><w:pPr><w:spacing w:after=\"120\" w:line=\"264\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
            "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>" +
            heading(1, 36) + heading(2, 28) + heading(3, 24) +
            "<w:style w:type=\"table\" w:styleId=\"Table\"><w:name w:val=\"Table Grid\"/><w:tblPr><w:tblBorders>" +
            listOf("top", "left", "bottom", "right", "insideH", "insideV").joinToString("") {
                "<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"BFC7DA\"/>"
            } + "</w:tblBorders><w:tblCellMar><w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr></w:style></w:styles>"
}
