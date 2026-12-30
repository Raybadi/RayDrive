package com.drdisagree.teledrive.core.phone

import com.drdisagree.teledrive.core.files.Hashing
import com.drdisagree.teledrive.domain.model.CalendarEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Writes and reads calendars in the iCalendar format, which other calendar apps understand too. */
object CalendarFile {

    fun write(events: List<CalendarEvent>): String = buildString {
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//RayDrive//Phone backup//EN")
        events.forEach { event ->
            line("BEGIN:VEVENT")
            line("UID:${uid(event)}")
            line("DTSTAMP:${stamp(event.startsAt, "UTC")}Z")
            line(moment("DTSTART", event.startsAt, event))
            if (event.duration.isNotEmpty()) line("DURATION:${event.duration}") else event.endsAt?.let { line(moment("DTEND", it, event)) }
            if (event.repeats.isNotEmpty()) line("RRULE:${event.repeats}")
            line("SUMMARY:${escape(event.title)}")
            if (event.description.isNotEmpty()) line("DESCRIPTION:${escape(event.description)}")
            if (event.location.isNotEmpty()) line("LOCATION:${escape(event.location)}")
            line("X-RAYDRIVE-CALENDAR:${escape(event.calendar)}")
            line("END:VEVENT")
        }
        line("END:VCALENDAR")
    }

    fun read(text: String): List<CalendarEvent> {
        val events = mutableListOf<CalendarEvent>()
        var fields: MutableMap<String, Pair<String, String>>? = null
        text.replace("\r\n", "\n").replace(Regex("\n[ \t]"), "").lineSequence().forEach { line ->
            when {
                line == "BEGIN:VEVENT" -> fields = mutableMapOf()
                line == "END:VEVENT" -> {
                    fields?.let(::event)?.let { events += it }
                    fields = null
                }
                else -> {
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val head = line.substring(0, colon)
                        fields?.put(head.substringBefore(';').uppercase(), head.substringAfter(';', "") to line.substring(colon + 1))
                    }
                }
            }
        }
        return events
    }

    private fun event(fields: Map<String, Pair<String, String>>): CalendarEvent? {
        val (startParams, startText) = fields["DTSTART"] ?: return null
        val allDay = "VALUE=DATE" in startParams.uppercase().split(';') || startText.length == DATE.length
        val zone = zoneOf(startParams, startText, allDay)
        val startsAt = parse(startText, zone, allDay) ?: return null
        fun text(name: String) = fields[name]?.second?.let(::unescape).orEmpty()
        return CalendarEvent(
            calendar = text("X-RAYDRIVE-CALENDAR"),
            title = text("SUMMARY"),
            description = text("DESCRIPTION"),
            location = text("LOCATION"),
            startsAt = startsAt,
            endsAt = fields["DTEND"]?.let { (params, value) -> parse(value, zoneOf(params, value, allDay), allDay) },
            allDay = allDay,
            timeZone = zone,
            repeats = fields["RRULE"]?.second.orEmpty(),
            duration = fields["DURATION"]?.second.orEmpty()
        )
    }

    private fun zoneOf(params: String, value: String, allDay: Boolean): String = when {
        allDay || value.endsWith("Z") -> "UTC"
        else -> params.split(';').firstOrNull { it.startsWith("TZID=", ignoreCase = true) }?.substringAfter('=')?.trim('"')
            ?: TimeZone.getDefault().id
    }

    private fun moment(name: String, at: Long, event: CalendarEvent): String {
        if (event.allDay) return "$name;VALUE=DATE:${format(DATE, "UTC").format(Date(at))}"
        val zone = event.timeZone.ifEmpty { "UTC" }
        return if (zone == "UTC") "$name:${stamp(at, zone)}Z" else "$name;TZID=$zone:${stamp(at, zone)}"
    }

    private fun stamp(at: Long, zone: String) = format(TIME, zone).format(Date(at))

    private fun parse(value: String, zone: String, allDay: Boolean): Long? = runCatching {
        format(if (allDay) DATE else TIME, zone).parse(value.removeSuffix("Z"))?.time
    }.getOrNull()

    private fun format(pattern: String, zone: String) =
        SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = TimeZone.getTimeZone(zone) }

    private fun uid(event: CalendarEvent) =
        (Hashing.sha256("${event.calendar}|${event.title}|${event.startsAt}".byteInputStream()) ?: event.startsAt.toString()).take(32) + "@raydrive"

    private fun escape(text: String) =
        text.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun unescape(text: String) = buildString {
        var i = 0
        while (i < text.length) {
            val char = text[i++]
            if (char != '\\' || i >= text.length) append(char) else when (val next = text[i++]) {
                'n', 'N' -> append('\n')
                else -> append(next)
            }
        }
    }

    /** Lines longer than 75 bytes go on after a line break and a space. */
    private fun StringBuilder.line(text: String) {
        var used = 0
        var i = 0
        while (i < text.length) {
            val step = Character.charCount(text.codePointAt(i))
            val char = text.substring(i, i + step)
            val bytes = char.encodeToByteArray().size
            if (used + bytes > MAX_LINE) {
                append("\r\n ")
                used = 1
            }
            append(char)
            used += bytes
            i += step
        }
        append("\r\n")
    }

    private const val DATE = "yyyyMMdd"
    private const val TIME = "yyyyMMdd'T'HHmmss"
    private const val MAX_LINE = 75
}
