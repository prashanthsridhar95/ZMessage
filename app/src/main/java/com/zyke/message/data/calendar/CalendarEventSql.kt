package com.zyke.message.data.calendar

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.CalendarContract
import com.zyke.message.domain.calendar.EventAttendee
import com.zyke.message.domain.calendar.EventDraft
import com.zyke.message.domain.calendar.EventDuration
import com.zyke.message.domain.calendar.EventReminder

/** The event row's own details: its reminders and guests, and the values written for a draft. Conversion and plumbing, no decisions. */
internal class CalendarEventSql(private val resolver: ContentResolver) {
    fun eventUri(id: Long): Uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)

    fun reminders(id: Long): List<EventReminder> = resolver.query(
        CalendarContract.Reminders.CONTENT_URI, CalendarRows.reminderColumns,
        "${CalendarContract.Reminders.EVENT_ID} = ?", arrayOf(id.toString()), "${CalendarContract.Reminders.MINUTES} ASC"
    )?.use { c -> c.mapRows(CalendarRows::reminder) }.orEmpty()

    fun attendees(id: Long): List<EventAttendee> = resolver.query(
        CalendarContract.Attendees.CONTENT_URI, CalendarRows.attendeeColumns,
        "${CalendarContract.Attendees.EVENT_ID} = ?", arrayOf(id.toString()), null
    )?.use { c -> c.mapRows(CalendarRows::attendee).filterNotNull() }.orEmpty()

    /** A repeating event has a DURATION and no end time; a single one the other way round. An all-day event is in UTC. */
    fun values(draft: EventDraft): ContentValues = ContentValues().apply {
        put(CalendarContract.Events.CALENDAR_ID, draft.calendarId)
        put(CalendarContract.Events.TITLE, draft.title.trim())
        put(CalendarContract.Events.DTSTART, draft.startMillis)
        put(CalendarContract.Events.ALL_DAY, if (draft.allDay) 1 else 0)
        put(CalendarContract.Events.EVENT_TIMEZONE, if (draft.allDay) "UTC" else draft.zone)
        put(CalendarContract.Events.EVENT_LOCATION, draft.location?.trim()?.takeIf { it.isNotEmpty() })
        put(CalendarContract.Events.DESCRIPTION, draft.description?.trim()?.takeIf { it.isNotEmpty() })
        put(CalendarContract.Events.HAS_ALARM, if (draft.reminders.isEmpty()) 0 else 1)
        val rule = draft.repeatRule?.takeIf { it.isNotBlank() }
        put(CalendarContract.Events.RRULE, rule)
        if (rule == null) {
            put(CalendarContract.Events.DTEND, draft.endMillis)
            putNull(CalendarContract.Events.DURATION)
        } else {
            putNull(CalendarContract.Events.DTEND)
            put(CalendarContract.Events.DURATION, EventDuration.format(draft.endMillis - draft.startMillis, draft.allDay))
        }
    }

    fun writeReminders(id: Long, draft: EventDraft) {
        for (reminder in draft.reminders) {
            val values = ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, id)
                put(CalendarContract.Reminders.MINUTES, reminder.minutesBefore)
                put(CalendarContract.Reminders.METHOD, CalendarRows.reminderMethod(reminder.method))
            }
            resolver.insert(CalendarContract.Reminders.CONTENT_URI, values)
        }
    }
}
