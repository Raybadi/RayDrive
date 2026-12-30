package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.data.repository.SyncHarness
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTasksTest {

    private val harness = SyncHarness()
    private val zone = ZoneId.of("Asia/Jakarta")
    private var clock = at("2026-03-04T10:00") // a Wednesday
    private var alarm: Long? = null
    private val asked = mutableListOf<String>()
    private var problem: AiException.Reason? = null
    private val tasks = AssistantTasks(harness.database.assistantTaskDao(), { alarm = it }, { zone }, { clock }) { title, _, chat ->
        asked += title
        AssistantSession.TaskOutcome(chat ?: "chat-$title", "Beres", 0, problem)
    }

    private fun at(time: String) = LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()

    @After
    fun close() = harness.close()

    @Test
    fun `it runs on its days, once however late, and never twice`() = runBlocking {
        val task = tasks.save(null, "", "Rapikan unduhan\ndan kabari", 9 * 60, setOf(5))
        assertEquals("Rapikan unduhan", task.title)
        assertEquals(at("2026-03-06T09:00"), task.nextRunAt)
        assertEquals(task.nextRunAt, alarm)

        tasks.runDue()
        assertTrue(asked.isEmpty())
        // The device was off for two weeks.
        clock = at("2026-03-22T20:00")
        tasks.runDue()
        tasks.runDue()
        assertEquals(1, asked.size)
        val after = tasks.byId(task.id)!!
        assertEquals(at("2026-03-27T09:00"), after.nextRunAt)
        assertEquals("chat-Rapikan unduhan", after.chatId)
        assertEquals(clock, after.lastRunAt)
        assertEquals(after.nextRunAt, alarm)
    }

    @Test
    fun `later today counts, and switching off silences it`() = runBlocking {
        val task = tasks.save(null, "A", "a", 11 * 60, emptySet())
        assertEquals(at("2026-03-04T11:00"), task.nextRunAt)
        tasks.setEnabled(task.id, false)
        assertNull(alarm)
        clock = at("2026-03-04T12:00")
        tasks.runDue()
        assertTrue(asked.isEmpty())
        tasks.setEnabled(task.id, true)
        assertEquals(at("2026-03-05T11:00"), tasks.byId(task.id)!!.nextRunAt)
    }

    @Test
    fun `without a connection it tries again soon`() = runBlocking {
        val task = tasks.save(null, "A", "a", 11 * 60, emptySet())
        clock = at("2026-03-04T11:00")
        problem = AiException.Reason.NETWORK
        tasks.runDue()
        assertEquals(at("2026-03-04T11:30"), tasks.byId(task.id)!!.nextRunAt)
        assertNull(tasks.byId(task.id)!!.lastRunAt)
        problem = null
        clock = at("2026-03-04T11:30")
        tasks.runDue()
        assertEquals(at("2026-03-05T11:00"), tasks.byId(task.id)!!.nextRunAt)
    }
}
