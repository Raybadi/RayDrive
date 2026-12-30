package com.drdisagree.teledrive.core.documents

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanReaderTest {

    private val reader = ScanReader { ZoneId.of("Asia/Jakarta") }

    private fun day(date: String) = LocalDate.parse(date).atStartOfDay(ZoneId.of("Asia/Jakarta")).toInstant().toEpochMilli()

    @Test
    fun `a shop receipt is named after the shop the day and the total`() {
        val found = reader.read(
            """
            TOKO MAJU JAYA
            Jl. Merdeka 12
            Telp 0215550123
            12/11/2026 14:33
            Beras 5kg  75.000
            Minyak  32.500
            Sub Total  107.500
            TOTAL  Rp 107.500
            Tunai  150.000
            Kembali  42.500
            """.trimIndent()
        )!!
        assertEquals("Struk Toko Maju Jaya 2026-11-12 Rp107.500", found.name)
        assertEquals("Struk", found.tag)
        assertNull(found.dueAt)
    }

    @Test
    fun `an invoice offers its due date`() {
        val found = reader.read(
            """
            PT Listrik Nusantara
            INVOICE No 8841
            Tanggal: 1 Desember 2026
            Jatuh tempo: 20 Desember 2026
            Total tagihan Rp 1.250.000,00
            """.trimIndent()
        )!!
        assertEquals(day("2026-12-20"), found.dueAt)
        assertEquals("Tagihan PT Listrik Nusantara 2026-12-01 Rp1.250.000", found.name)
    }

    @Test
    fun `a date on the line below still counts`() {
        val found = reader.read("Kartu Garansi Resmi\nBerlaku hingga\n05-03-2028")!!
        assertEquals("Garansi", found.tag)
        assertEquals(day("2028-03-05"), found.dueAt)
    }

    @Test
    fun `an impossible date is no date`() {
        assertNull(reader.read("Invoice untuk Budi\nJatuh tempo 45/17/2026")!!.dueAt)
    }

    @Test
    fun `a page without words gets no suggestion`() {
        assertNull(reader.read(""))
        assertNull(reader.read("12 34"))
    }

    @Test
    fun `an unknown page is named after its first line`() {
        val found = reader.read("Resep Rendang Nenek\nDaging sapi satu kilo\nSantan dua liter")!!
        assertEquals("Resep Rendang Nenek", found.name)
        assertNull(found.tag)
    }
}
