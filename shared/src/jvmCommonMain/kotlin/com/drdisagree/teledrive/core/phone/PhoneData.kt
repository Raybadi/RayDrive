package com.drdisagree.teledrive.core.phone

import com.drdisagree.teledrive.domain.model.CalendarEvent
import java.io.File

/** The address book and calendars of the phone. Only phones have one. */
interface PhoneData {

    fun canReadContacts(): Boolean

    fun canReadCalendar(): Boolean

    /** All contacts as one vCard text; null when there are none. */
    suspend fun contacts(): String?

    suspend fun events(): List<CalendarEvent>

    /** Hands the file to the phone's own contacts app, which asks before it adds anything. */
    fun openContacts(file: File)

    /** Adds the events that are not there yet and returns how many that were; null without a calendar to put them in. */
    suspend fun addEvents(events: List<CalendarEvent>): Int?
}
