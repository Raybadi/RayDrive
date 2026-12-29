package com.drdisagree.teledrive.core.search

import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileSortField
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartQueryParserTest {

    private val zone = ZoneId.of("Asia/Jakarta")
    private fun at(year: Int, month: Int, day: Int) =
        LocalDate.of(year, month, day).atStartOfDay(zone).toInstant().toEpochMilli()

    // A Tuesday.
    private val parser = SmartQueryParser(zone) { at(2026, 12, 29) + 3_600_000 }

    private fun filter(text: String) = parser.parse(text).filter.copy(literalName = null)

    @Test
    fun `an Indonesian sentence becomes type, month and size`() {
        assertEquals(
            ContentFilter(
                categories = listOf(FileCategory.IMAGE),
                createdAfter = at(2026, 11, 1),
                createdBefore = at(2026, 12, 1),
                minSizeBytes = 10L shl 20
            ),
            filter("cari foto bulan lalu yang lebih dari 10 MB")
        )
    }

    @Test
    fun `an English sentence reads the same way`() {
        assertEquals(
            filter("foto bulan lalu di atas 10mb"),
            filter("find my photos from last month over 10 MB")
        )
    }

    @Test
    fun `words it does not know stay search words`() {
        assertEquals(
            ContentFilter(terms = listOf("kontrak", "sewa"), extensions = listOf("pdf")),
            filter("dokumen pdf kontrak sewa")
        )
        assertEquals(ContentFilter(terms = listOf("skripsi")), filter("skripsi"))
        assertTrue(parser.parse("skripsi").understood.isEmpty())
        assertNull(parser.parse("skripsi").filter.literalName)
    }

    @Test
    fun `quotes keep the words literal`() {
        assertEquals(ContentFilter(terms = listOf("foto bulan lalu")), filter("\"foto bulan lalu\""))
    }

    @Test
    fun `a name that reads like a filter still matches by name`() {
        assertEquals("foto liburan", parser.parse("foto liburan").filter.literalName)
    }

    @Test
    fun `dates cover days, months, years and bounds`() {
        assertEquals(at(2025, 3, 12) to at(2025, 3, 13), range("12 maret 2025"))
        assertEquals(at(2025, 3, 1) to at(2025, 4, 1), range("march 2025"))
        assertEquals(at(2024, 1, 1) to at(2025, 1, 1), range("tahun 2024"))
        assertEquals(at(2026, 12, 22) to at(2026, 12, 30), range("7 hari terakhir"))
        assertEquals(at(2026, 12, 22) to at(2026, 12, 30), range("last 7 days"))
        assertEquals(at(2026, 12, 28) to at(2026, 12, 29), range("kemarin"))
        assertEquals(at(2026, 12, 21) to at(2026, 12, 28), range("minggu lalu"))
        assertEquals(at(2026, 10, 1) to at(2026, 11, 1), range("2 bulan lalu"))
        assertEquals(null to at(2023, 1, 1), range("sebelum 2023"))
        assertEquals(at(2026, 6, 1) to null, range("sejak juni 2026"))
        assertEquals(at(2026, 8, 1) to at(2026, 9, 1), range("bulan agustus"))
    }

    private fun range(text: String) = filter(text).let {
        assertTrue("$text left ${it.terms}", it.terms.isEmpty())
        it.createdAfter to it.createdBefore
    }

    @Test
    fun `ordinary words that look like months are left alone`() {
        assertEquals(listOf("may", "report"), filter("may report").terms)
        assertEquals(listOf("mar"), filter("mar").terms)
    }

    @Test
    fun `an impossible date is not taken as a day`() {
        assertEquals(listOf("31"), filter("31 februari 2025").terms)
    }

    @Test
    fun `tags, state and order`() {
        val query = parser.parse("#kuliah tag:tugas_akhir favorit terbesar")
        assertEquals(listOf("kuliah", "tugas akhir"), query.filter.tags)
        assertTrue(query.filter.favoritesOnly)
        assertEquals(FileSortField.SIZE, query.sortField)
        assertEquals(4, query.understood.size)
        assertTrue(filter("foto belum dicadangkan").notBackedUpOnly)
    }

    @Test
    fun `an empty search asks for nothing`() {
        assertTrue(parser.parse("   ").filter.isEmpty)
    }
}
