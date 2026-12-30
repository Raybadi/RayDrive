package com.drdisagree.teledrive.domain.model


data class CalendarEvent(
    val calendar: String,
    val title: String,
    val description: String,
    val location: String,
    val startsAt: Long,
    /** Null for repeating events, which carry a [duration] instead. */
    val endsAt: Long?,
    val allDay: Boolean,
    val timeZone: String,
    /** An iCalendar rule such as FREQ=YEARLY, empty when it happens once. */
    val repeats: String = "",
    val duration: String = ""
)
