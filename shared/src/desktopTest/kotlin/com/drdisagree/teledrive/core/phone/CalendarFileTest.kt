package com.drdisagree.teledrive.core.phone

import com.drdisagree.teledrive.domain.model.CalendarEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarFileTest {

    private val day = 1_798_588_800_000L

    @Test
    fun `events come back the way they were`() {
        val events = listOf(
            CalendarEvent("Pribadi", "Rapat; anggaran, 2027", "Baris 1\nBaris 2 \\ akhir", "Ruang A", day + 9 * 3_600_000, day + 10 * 3_600_000, false, "Asia/Jakarta"),
            CalendarEvent("Pribadi", "Ulang tahun Ibu 🎂", "", "", day, null, true, "UTC", "FREQ=YEARLY", "P1D"),
            CalendarEvent("Kerja", "x".repeat(200) + "é".repeat(60), "", "", day, day + 86_400_000, true, "UTC")
        )
        val text = CalendarFile.write(events)
        assertTrue(text.lines().all { it.encodeToByteArray().size <= 76 })
        assertEquals(events, CalendarFile.read(text))
    }

    @Test
    fun `calendars from other apps are understood`() {
        val text = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nDTSTART:20261230T020000Z\nDTEND:20261230T030000Z\nSUMMARY;LANGUAGE=id:Kelas\nEND:VEVENT\n" +
                "BEGIN:VEVENT\nSUMMARY:tanpa waktu\nEND:VEVENT\nEND:VCALENDAR"
        val event = CalendarFile.read(text).single()
        assertEquals("Kelas", event.title)
        assertEquals(3_600_000L, event.endsAt!! - event.startsAt)
        assertEquals("UTC", event.timeZone)
    }
}
