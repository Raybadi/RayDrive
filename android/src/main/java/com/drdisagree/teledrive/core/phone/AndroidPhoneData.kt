package com.drdisagree.teledrive.core.phone

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.ContactsContract.Contacts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.model.CalendarEvent
import java.io.File
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

class AndroidPhoneData(private val context: Context) : PhoneData {

    private val resolver get() = context.contentResolver

    private fun may(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    override fun canReadContacts() = may(Manifest.permission.READ_CONTACTS)

    override fun canReadCalendar() = may(Manifest.permission.READ_CALENDAR)

    override suspend fun contacts(): String? = withContext(Dispatchers.IO) {
        val keys = mutableListOf<String>()
        resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts.LOOKUP_KEY), null, null, Contacts.LOOKUP_KEY)?.use { cursor ->
            while (cursor.moveToNext()) cursor.getString(0)?.let { keys += it }
        }
        val cards = StringBuilder()
        // Always in the same order, so an unchanged address book gives an unchanged file.
        keys.distinct().forEach { key ->
            currentCoroutineContext().ensureActive()
            runCatching {
                resolver.openAssetFileDescriptor(Uri.withAppendedPath(Contacts.CONTENT_VCARD_URI, key), "r")?.use { card ->
                    cards.append(card.createInputStream().readBytes().decodeToString().trimEnd()).append("\r\n")
                }
            }.onFailure { SafeLog.w(TAG, "One contact could not be read", it) }
        }
        cards.toString().ifEmpty { null }
    }

    override suspend fun events(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        val columns = arrayOf(
            Events.CALENDAR_DISPLAY_NAME, Events.TITLE, Events.DESCRIPTION, Events.EVENT_LOCATION, Events.DTSTART, Events.DTEND,
            Events.ALL_DAY, Events.EVENT_TIMEZONE, Events.RRULE, Events.DURATION
        )
        // Holiday and birthday calendars fill themselves again, so only the user's own are kept.
        val own = "${Events.DELETED} = 0 AND ${Events.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}"
        val found = mutableListOf<CalendarEvent>()
        resolver.query(Events.CONTENT_URI, columns, own, null, "${Events.DTSTART}, ${Events.TITLE}")?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.isNull(4)) continue
                found += CalendarEvent(
                    calendar = cursor.getString(0).orEmpty(),
                    title = cursor.getString(1).orEmpty(),
                    description = cursor.getString(2).orEmpty(),
                    location = cursor.getString(3).orEmpty(),
                    startsAt = cursor.getLong(4),
                    endsAt = if (cursor.isNull(5)) null else cursor.getLong(5),
                    allDay = cursor.getInt(6) == 1,
                    timeZone = cursor.getString(7).orEmpty(),
                    repeats = cursor.getString(8).orEmpty(),
                    duration = cursor.getString(9).orEmpty()
                )
            }
        }
        found
    }

    override fun openContacts(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/x-vcard")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    override suspend fun addEvents(events: List<CalendarEvent>): Int? = withContext(Dispatchers.IO) {
        if (!may(Manifest.permission.WRITE_CALENDAR)) return@withContext null
        val calendars = linkedMapOf<String, Long>()
        resolver.query(
            Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME),
            "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}", null, "${Calendars.IS_PRIMARY} DESC"
        )?.use { cursor -> while (cursor.moveToNext()) calendars[cursor.getString(1).orEmpty()] = cursor.getLong(0) }
        val fallback = calendars.values.firstOrNull() ?: return@withContext null
        val here = events().mapTo(HashSet()) { it.title to it.startsAt }
        var added = 0
        events.filter { here.add(it.title to it.startsAt) }.forEach { event ->
            val values = ContentValues().apply {
                put(Events.CALENDAR_ID, calendars[event.calendar] ?: fallback)
                put(Events.TITLE, event.title)
                put(Events.DESCRIPTION, event.description)
                put(Events.EVENT_LOCATION, event.location)
                put(Events.DTSTART, event.startsAt)
                put(Events.ALL_DAY, if (event.allDay) 1 else 0)
                put(Events.EVENT_TIMEZONE, event.timeZone.ifEmpty { TimeZone.getDefault().id })
                // A repeating event must have a duration and no end, any other one the opposite.
                if (event.repeats.isNotEmpty()) {
                    put(Events.RRULE, event.repeats)
                    put(Events.DURATION, event.duration.ifEmpty { "PT${((event.endsAt ?: event.startsAt) - event.startsAt) / 1000}S" })
                } else {
                    put(Events.DTEND, event.endsAt ?: event.startsAt)
                }
            }
            if (runCatching { resolver.insert(Events.CONTENT_URI, values) }.getOrNull() != null) added++
        }
        added
    }

    private companion object {
        const val TAG = "PhoneData"
    }
}
