package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.data.repository.document
import com.drdisagree.teledrive.data.repository.manifest
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {

    private val harness = SyncHarness()
    private val zone = ZoneId.of("Asia/Jakarta")
    private var alarm: Long? = null
    private val reminders = Reminders(harness.database.automationDao(), { alarm = it }, { zone })

    @After
    fun tearDown() = harness.close()

    private fun at(year: Int, month: Int, day: Int, hour: Int = 0) =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun day(millis: Long) = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toString()

    private suspend fun file() {
        harness.telegram.documents = listOf(document(20, harness.caption(manifest("a", "paspor.pdf", size = 5))))
        harness.newSync().fullResync()
    }

    private fun reminder(due: Long, before: Int = 0, repeats: ReminderRepeat = ReminderRepeat.NEVER) =
        Reminder("", "a", "", "Perpanjang", due, before, repeats)

    @Test
    fun `it is announced once, in the morning, the wanted days earlier`() = runBlocking {
        file()
        reminders.save(reminder(at(2030, 5, 20, 15), before = 7))
        assertEquals(at(2030, 5, 13, 9), alarm)
        assertTrue(reminders.takeDue(at(2030, 5, 13, 8)).isEmpty())
        assertEquals("paspor.pdf", reminders.takeDue(at(2030, 5, 13, 9)).single().fileName)
        assertTrue(reminders.takeDue(at(2030, 5, 14, 9)).isEmpty())
        assertEquals(null, reminders.nextNotification())
    }

    @Test
    fun `a monthly one on the 31st stays on the last day`() = runBlocking {
        file()
        val saved = reminders.save(reminder(at(2035, 1, 31), repeats = ReminderRepeat.MONTHLY))
        reminders.complete(saved.id)
        assertEquals("2035-02-28", day(reminders.observeReminders().first().single().dueAt))
    }

    @Test
    fun `finishing one that does not repeat removes it`() = runBlocking {
        file()
        val saved = reminders.save(reminder(at(2030, 1, 1)))
        reminders.complete(saved.id)
        assertTrue(reminders.observeReminders().first().isEmpty())
        assertEquals(null, alarm)
    }
}
