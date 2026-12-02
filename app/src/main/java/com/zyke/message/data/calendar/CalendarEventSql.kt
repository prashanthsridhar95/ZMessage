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
        put(CalendarContract.Events.AVAILABILITY, CalendarRows.availabilityValue(draft.availability))
        put(CalendarContract.Events.ACCESS_LEVEL, CalendarRows.visibilityValue(draft.visibility))
        val color = draft.colorArgb
        if (color != null) put(CalendarContract.Events.EVENT_COLOR, color) else putNull(CalendarContract.Events.EVENT_COLOR)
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

    fun writeReminders(id: Long, draft: EventDraft) = writeReminders(id, draft.reminders)

    fun replaceReminders(id: Long, reminders: List<EventReminder>) {
        resolver.delete(CalendarContract.Reminders.CONTENT_URI, "${CalendarContract.Reminders.EVENT_ID} = ?", arrayOf(id.toString()))
        writeReminders(id, reminders)
        val flag = ContentValues().apply { put(CalendarContract.Events.HAS_ALARM, if (reminders.isEmpty()) 0 else 1) }
        resolver.update(eventUri(id), flag, null, null)
    }

    /** Adds the people to invite to a new event; the sync adapter of the calendar's account sends the invitations. */
    fun writeGuests(id: Long, emails: List<String>) {
        for (email in emails.map { it.trim() }.filter { it.contains('@') }.distinct()) {
            val values = ContentValues().apply {
                put(CalendarContract.Attendees.EVENT_ID, id)
                put(CalendarContract.Attendees.ATTENDEE_EMAIL, email)
                put(CalendarContract.Attendees.ATTENDEE_TYPE, CalendarContract.Attendees.TYPE_REQUIRED)
                put(CalendarContract.Attendees.ATTENDEE_RELATIONSHIP, CalendarContract.Attendees.RELATIONSHIP_ATTENDEE)
                put(CalendarContract.Attendees.ATTENDEE_STATUS, CalendarContract.Attendees.ATTENDEE_STATUS_INVITED)
            }
            resolver.insert(CalendarContract.Attendees.CONTENT_URI, values)
        }
    }

    /** Writes [status] on the guest row of [email] and on the event's own self-status; false when that address is not a guest. */
    fun writeSelfStatus(id: Long, email: String, status: Int): Boolean {
        val row = ContentValues().apply { put(CalendarContract.Attendees.ATTENDEE_STATUS, status) }
        val changed = resolver.update(
            CalendarContract.Attendees.CONTENT_URI, row,
            "${CalendarContract.Attendees.EVENT_ID} = ? AND ${CalendarContract.Attendees.ATTENDEE_EMAIL} = ?", arrayOf(id.toString(), email)
        )
        if (changed < 1) return false
        val own = ContentValues().apply { put(CalendarContract.Events.SELF_ATTENDEE_STATUS, status) }
        resolver.update(eventUri(id), own, null, null)
        return true
    }

    fun writeTimes(id: Long, startMillis: Long, endMillis: Long): Boolean {
        val values = ContentValues().apply {
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
        }
        return resolver.update(eventUri(id), values, null, null) > 0
    }

    private fun writeReminders(id: Long, reminders: List<EventReminder>) {
        for (reminder in reminders) {
            val values = ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, id)
                put(CalendarContract.Reminders.MINUTES, reminder.minutesBefore)
                put(CalendarContract.Reminders.METHOD, CalendarRows.reminderMethod(reminder.method))
            }
            resolver.insert(CalendarContract.Reminders.CONTENT_URI, values)
        }
    }
}
