package com.drdisagree.teledrive.core.automation

import com.drdisagree.teledrive.data.local.dao.AutomationDao
import com.drdisagree.teledrive.data.local.dao.ReminderRow
import com.drdisagree.teledrive.data.local.entity.ReminderEntity
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.domain.repository.ReminderRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class Reminders(
    private val dao: AutomationDao,
    private val alarm: ReminderAlarm,
    private val zone: () -> ZoneId = ZoneId::systemDefault
) : ReminderRepository {

    override fun observeReminders(): Flow<List<Reminder>> =
        dao.observeReminders().map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(reminder: Reminder): Reminder {
        val before = reminder.id.takeIf { it.isNotEmpty() }?.let { dao.reminder(it) }
        val row = ReminderEntity(
            id = reminder.id.ifEmpty { UUID.randomUUID().toString() },
            fileId = reminder.fileId,
            note = reminder.note.trim().take(MAX_NOTE),
            dueAt = dayStart(dayOf(reminder.dueAt)),
            daysBefore = reminder.daysBefore.coerceIn(0, MAX_DAYS_BEFORE),
            repeats = reminder.repeats,
            notifiedFor = null,
            createdAt = before?.createdAt ?: System.currentTimeMillis()
        )
        dao.upsert(row)
        plan()
        return reminder.copy(id = row.id, note = row.note, dueAt = row.dueAt, daysBefore = row.daysBefore)
    }

    override suspend fun complete(id: String) {
        val row = dao.reminder(id) ?: return
        val day = dayOf(row.dueAt)
        val today = LocalDate.now(zone())
        val step: (Long) -> LocalDate = when (row.repeats) {
            ReminderRepeat.NEVER -> {
                dao.deleteReminder(id)
                plan()
                return
            }

            // Counted from the first date, so the 31st does not slide to the 28th for good.
            ReminderRepeat.MONTHLY -> day::plusMonths
            ReminderRepeat.YEARLY -> day::plusYears
        }
        val next = generateSequence(1L) { it + 1 }.map(step).first { it > today }
        dao.upsert(row.copy(dueAt = dayStart(next), notifiedFor = null))
        plan()
    }

    override suspend fun delete(id: String) {
        dao.deleteReminder(id)
        plan()
    }

    override suspend fun takeDue(now: Long): List<Reminder> {
        val due = dao.observeReminders().first()
            .filter { it.reminder.notifiedFor != it.reminder.dueAt && notifyAt(it.reminder) <= now }
        due.forEach { dao.upsert(it.reminder.copy(notifiedFor = it.reminder.dueAt)) }
        return due.map { it.toDomain() }
    }

    override suspend fun nextNotification(): Long? = dao.observeReminders().first()
        .filter { it.reminder.notifiedFor != it.reminder.dueAt }
        .minOfOrNull { notifyAt(it.reminder) }

    suspend fun plan() = alarm.setFor(nextNotification())

    private fun notifyAt(row: ReminderEntity): Long =
        dayOf(row.dueAt).minusDays(row.daysBefore.toLong()).atTime(NOTIFY_HOUR, 0).atZone(zone()).toInstant().toEpochMilli()

    private fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate()

    private fun dayStart(day: LocalDate): Long = day.atStartOfDay(zone()).toInstant().toEpochMilli()

    private fun ReminderRow.toDomain() = Reminder(
        reminder.id, reminder.fileId, fileName, reminder.note, reminder.dueAt, reminder.daysBefore, reminder.repeats
    )

    private companion object {
        const val MAX_NOTE = 200
        const val MAX_DAYS_BEFORE = 90
        const val NOTIFY_HOUR = 9
    }
}
