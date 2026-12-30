package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

interface ReminderRepository {

    fun observeReminders(): Flow<List<Reminder>>

    /** An empty [Reminder.id] makes a new one. */
    suspend fun save(reminder: Reminder): Reminder

    /** Moves a repeating reminder to its next date and removes any other. */
    suspend fun complete(id: String)

    suspend fun delete(id: String)

    /** Reminders whose notification is due, each handed out once per due date. */
    suspend fun takeDue(now: Long): List<Reminder>

    /** When [takeDue] will next have something; null when nothing is planned. */
    suspend fun nextNotification(): Long?
}
