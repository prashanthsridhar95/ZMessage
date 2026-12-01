package com.zyke.message.data.calendar

import android.database.Cursor
import android.provider.CalendarContract
import com.zyke.message.domain.calendar.AttendeeStatus
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventAttendee
import com.zyke.message.domain.calendar.EventDuration
import com.zyke.message.domain.calendar.EventReminder
import com.zyke.message.domain.calendar.ReminderMethod

/** The columns read from the calendar provider and how a row becomes a domain value. Only conversion, no decisions. */
internal object CalendarRows {
    val calendarColumns = arrayOf(
        CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME,
        CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.Calendars.CALENDAR_COLOR, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        CalendarContract.Calendars.VISIBLE, CalendarContract.Calendars.OWNER_ACCOUNT
    )

    fun calendar(c: Cursor): CalendarInfo {
        val account = c.getString(2).orEmpty()
        return CalendarInfo(
            id = c.getLong(0), name = c.getString(1).orEmpty().ifBlank { account }, accountName = account, accountType = c.getString(3).orEmpty(),
            colorArgb = c.getInt(4), writable = c.getInt(5) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
            visible = c.getInt(6) != 0, primary = account.isNotEmpty() && account == c.getString(7)
        )
    }

    /** What an occurrence needs: its event id, calendar, text, times and the event's own colour and answer. */
    val instanceColumns = arrayOf(
        CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.CALENDAR_ID, CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
        CalendarContract.Instances.EVENT_TIMEZONE, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.DESCRIPTION,
        CalendarContract.Instances.RRULE, CalendarContract.Instances.EVENT_COLOR, CalendarContract.Instances.SELF_ATTENDEE_STATUS,
        CalendarContract.Instances.ORGANIZER
    )

    fun instance(c: Cursor): DeviceEvent {
        val begin = c.getLong(3)
        return DeviceEvent(
            id = c.getLong(0), calendarId = c.getLong(1), title = c.getString(2).orEmpty(), startMillis = begin,
            endMillis = maxOf(c.getLong(4), begin), allDay = c.getInt(5) != 0, zone = c.getString(6) ?: "UTC",
            location = c.getString(7)?.takeIf { it.isNotBlank() }, description = c.getString(8)?.takeIf { it.isNotBlank() },
            repeatRule = c.getString(9)?.takeIf { it.isNotBlank() }, colorArgb = if (c.isNull(10)) null else c.getInt(10),
            declined = c.getInt(11) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED, organizer = c.getString(12)
        )
    }

    /** The event row itself (a series' first occurrence), read for the detail page and for editing. */
    val eventColumns = arrayOf(
        CalendarContract.Events._ID, CalendarContract.Events.CALENDAR_ID, CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART,
        CalendarContract.Events.DTEND, CalendarContract.Events.DURATION, CalendarContract.Events.ALL_DAY, CalendarContract.Events.EVENT_TIMEZONE,
        CalendarContract.Events.EVENT_LOCATION, CalendarContract.Events.DESCRIPTION, CalendarContract.Events.RRULE,
        CalendarContract.Events.EVENT_COLOR, CalendarContract.Events.SELF_ATTENDEE_STATUS, CalendarContract.Events.ORGANIZER
    )

    fun event(c: Cursor): DeviceEvent {
        val start = c.getLong(3)
        val end = if (c.isNull(4)) start + (EventDuration.parse(c.getString(5)) ?: 0L) else c.getLong(4)
        return DeviceEvent(
            id = c.getLong(0), calendarId = c.getLong(1), title = c.getString(2).orEmpty(), startMillis = start, endMillis = maxOf(end, start),
            allDay = c.getInt(6) != 0, zone = c.getString(7) ?: "UTC", location = c.getString(8)?.takeIf { it.isNotBlank() },
            description = c.getString(9)?.takeIf { it.isNotBlank() }, repeatRule = c.getString(10)?.takeIf { it.isNotBlank() },
            colorArgb = if (c.isNull(11)) null else c.getInt(11),
            declined = c.getInt(12) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED, organizer = c.getString(13)
        )
    }

    val reminderColumns = arrayOf(CalendarContract.Reminders.MINUTES, CalendarContract.Reminders.METHOD)

    fun reminder(c: Cursor): EventReminder {
        val minutes = c.getInt(0)
        val method = when (c.getInt(1)) {
            CalendarContract.Reminders.METHOD_EMAIL -> ReminderMethod.EMAIL
            CalendarContract.Reminders.METHOD_SMS -> ReminderMethod.SMS
            CalendarContract.Reminders.METHOD_ALERT -> ReminderMethod.ALERT
            else -> ReminderMethod.DEFAULT
        }
        // "Use the default" is stored as -1 minutes; it is shown as the calendar's own default, which we cannot see, so it is left out.
        return EventReminder(if (minutes < 0) 0 else minutes, method)
    }

    fun reminderMethod(method: ReminderMethod): Int = when (method) {
        ReminderMethod.EMAIL -> CalendarContract.Reminders.METHOD_EMAIL
        ReminderMethod.SMS -> CalendarContract.Reminders.METHOD_SMS
        ReminderMethod.ALERT -> CalendarContract.Reminders.METHOD_ALERT
        ReminderMethod.DEFAULT -> CalendarContract.Reminders.METHOD_DEFAULT
    }

    val attendeeColumns = arrayOf(
        CalendarContract.Attendees.ATTENDEE_NAME, CalendarContract.Attendees.ATTENDEE_EMAIL, CalendarContract.Attendees.ATTENDEE_STATUS,
        CalendarContract.Attendees.ATTENDEE_RELATIONSHIP
    )

    fun attendee(c: Cursor): EventAttendee? {
        val email = c.getString(1)?.takeIf { it.isNotBlank() } ?: return null
        val status = when (c.getInt(2)) {
            CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED -> AttendeeStatus.ACCEPTED
            CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED -> AttendeeStatus.DECLINED
            CalendarContract.Attendees.ATTENDEE_STATUS_TENTATIVE -> AttendeeStatus.TENTATIVE
            CalendarContract.Attendees.ATTENDEE_STATUS_INVITED -> AttendeeStatus.INVITED
            else -> AttendeeStatus.NONE
        }
        return EventAttendee(
            c.getString(0)?.takeIf { it.isNotBlank() }, email, status, c.getInt(3) == CalendarContract.Attendees.RELATIONSHIP_ORGANIZER
        )
    }
}

/** Every remaining row of this cursor, converted. */
internal fun <T> Cursor.mapRows(transform: (Cursor) -> T): List<T> {
    val rows = ArrayList<T>()
    while (moveToNext()) rows += transform(this)
    return rows
}
