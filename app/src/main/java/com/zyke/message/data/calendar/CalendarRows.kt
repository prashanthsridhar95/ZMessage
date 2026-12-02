package com.zyke.message.data.calendar

import android.database.Cursor
import android.provider.CalendarContract.Attendees as Att
import android.provider.CalendarContract.Calendars as Cals
import android.provider.CalendarContract.Events as Evt
import android.provider.CalendarContract.Instances as Inst
import android.provider.CalendarContract.Reminders as Rem
import com.zyke.message.domain.calendar.AttendeeStatus
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventAttendee
import com.zyke.message.domain.calendar.EventAvailability
import com.zyke.message.domain.calendar.EventVisibility
import com.zyke.message.domain.calendar.EventDuration
import com.zyke.message.domain.calendar.EventReminder
import com.zyke.message.domain.calendar.ReminderMethod

/** The columns read from the calendar provider and how a row becomes a domain value. Only conversion, no decisions. Columns are read by name. */
internal object CalendarRows {

    val calendarColumns = arrayOf(
        Cals._ID, Cals.CALENDAR_DISPLAY_NAME, Cals.ACCOUNT_NAME, Cals.ACCOUNT_TYPE,
        Cals.CALENDAR_COLOR, Cals.CALENDAR_ACCESS_LEVEL, Cals.VISIBLE, Cals.OWNER_ACCOUNT
    )

    fun calendar(c: Cursor): CalendarInfo {
        val account = c.text(Cals.ACCOUNT_NAME).orEmpty()
        return CalendarInfo(
            id = c.long(Cals._ID), name = c.text(Cals.CALENDAR_DISPLAY_NAME).orEmpty().ifBlank { account },
            accountName = account, accountType = c.text(Cals.ACCOUNT_TYPE).orEmpty(), colorArgb = c.int(Cals.CALENDAR_COLOR),
            writable = c.int(Cals.CALENDAR_ACCESS_LEVEL) >= Cals.CAL_ACCESS_CONTRIBUTOR,
            visible = c.int(Cals.VISIBLE) != 0, primary = account.isNotEmpty() && account == c.text(Cals.OWNER_ACCOUNT)
        )
    }

    /** What an occurrence needs: its event id, calendar, text, times and the event's own colour and answer. */
    val instanceColumns = arrayOf(
        Inst.EVENT_ID, Inst.CALENDAR_ID, Inst.TITLE, Inst.BEGIN, Inst.END,
        Inst.ALL_DAY, Inst.EVENT_TIMEZONE, Inst.EVENT_LOCATION, Inst.DESCRIPTION,
        Inst.RRULE, Inst.EVENT_COLOR, Inst.SELF_ATTENDEE_STATUS, Inst.ORGANIZER, Inst.AVAILABILITY, Inst.ACCESS_LEVEL
    )

    fun instance(c: Cursor): DeviceEvent {
        val begin = c.long(Inst.BEGIN)
        return DeviceEvent(
            id = c.long(Inst.EVENT_ID), calendarId = c.long(Inst.CALENDAR_ID), title = c.text(Inst.TITLE).orEmpty(),
            startMillis = begin, endMillis = maxOf(c.long(Inst.END), begin), allDay = c.int(Inst.ALL_DAY) != 0,
            zone = c.text(Inst.EVENT_TIMEZONE) ?: "UTC", location = c.text(Inst.EVENT_LOCATION)?.takeIf { it.isNotBlank() },
            description = c.text(Inst.DESCRIPTION)?.takeIf { it.isNotBlank() },
            repeatRule = c.text(Inst.RRULE)?.takeIf { it.isNotBlank() },
            colorArgb = if (c.empty(Inst.EVENT_COLOR)) null else c.int(Inst.EVENT_COLOR),
            declined = c.int(Inst.SELF_ATTENDEE_STATUS) == Att.ATTENDEE_STATUS_DECLINED,
            organizer = c.text(Inst.ORGANIZER),
            availability = availability(c.int(Inst.AVAILABILITY)), visibility = visibility(c.int(Inst.ACCESS_LEVEL)),
            selfStatus = status(c.int(Inst.SELF_ATTENDEE_STATUS))
        )
    }

    /** The event row itself (a series' first occurrence), read for the detail page and for editing. */
    val eventColumns = arrayOf(
        Evt._ID, Evt.CALENDAR_ID, Evt.TITLE, Evt.DTSTART, Evt.DTEND, Evt.DURATION,
        Evt.ALL_DAY, Evt.EVENT_TIMEZONE, Evt.EVENT_LOCATION, Evt.DESCRIPTION, Evt.RRULE,
        Evt.EVENT_COLOR, Evt.SELF_ATTENDEE_STATUS, Evt.ORGANIZER, Evt.AVAILABILITY, Evt.ACCESS_LEVEL
    )

    fun event(c: Cursor): DeviceEvent {
        val start = c.long(Evt.DTSTART)
        val end = if (c.empty(Evt.DTEND)) start + (EventDuration.parse(c.text(Evt.DURATION)) ?: 0L) else c.long(Evt.DTEND)
        return DeviceEvent(
            id = c.long(Evt._ID), calendarId = c.long(Evt.CALENDAR_ID), title = c.text(Evt.TITLE).orEmpty(),
            startMillis = start, endMillis = maxOf(end, start), allDay = c.int(Evt.ALL_DAY) != 0,
            zone = c.text(Evt.EVENT_TIMEZONE) ?: "UTC", location = c.text(Evt.EVENT_LOCATION)?.takeIf { it.isNotBlank() },
            description = c.text(Evt.DESCRIPTION)?.takeIf { it.isNotBlank() },
            repeatRule = c.text(Evt.RRULE)?.takeIf { it.isNotBlank() },
            colorArgb = if (c.empty(Evt.EVENT_COLOR)) null else c.int(Evt.EVENT_COLOR),
            declined = c.int(Evt.SELF_ATTENDEE_STATUS) == Att.ATTENDEE_STATUS_DECLINED,
            organizer = c.text(Evt.ORGANIZER),
            availability = availability(c.int(Evt.AVAILABILITY)), visibility = visibility(c.int(Evt.ACCESS_LEVEL)),
            selfStatus = status(c.int(Evt.SELF_ATTENDEE_STATUS))
        )
    }

    fun availability(value: Int): EventAvailability = if (value == Evt.AVAILABILITY_FREE) EventAvailability.FREE else EventAvailability.BUSY

    fun availabilityValue(value: EventAvailability): Int =
        if (value == EventAvailability.FREE) Evt.AVAILABILITY_FREE else Evt.AVAILABILITY_BUSY

    fun visibility(value: Int): EventVisibility = when (value) {
        Evt.ACCESS_PRIVATE -> EventVisibility.PRIVATE
        Evt.ACCESS_PUBLIC -> EventVisibility.PUBLIC
        else -> EventVisibility.DEFAULT
    }

    fun visibilityValue(value: EventVisibility): Int = when (value) {
        EventVisibility.PRIVATE -> Evt.ACCESS_PRIVATE
        EventVisibility.PUBLIC -> Evt.ACCESS_PUBLIC
        EventVisibility.DEFAULT -> Evt.ACCESS_DEFAULT
    }

    fun status(value: Int): AttendeeStatus = when (value) {
        Att.ATTENDEE_STATUS_ACCEPTED -> AttendeeStatus.ACCEPTED
        Att.ATTENDEE_STATUS_DECLINED -> AttendeeStatus.DECLINED
        Att.ATTENDEE_STATUS_TENTATIVE -> AttendeeStatus.TENTATIVE
        Att.ATTENDEE_STATUS_INVITED -> AttendeeStatus.INVITED
        else -> AttendeeStatus.NONE
    }

    fun statusValue(value: AttendeeStatus): Int = when (value) {
        AttendeeStatus.ACCEPTED -> Att.ATTENDEE_STATUS_ACCEPTED
        AttendeeStatus.DECLINED -> Att.ATTENDEE_STATUS_DECLINED
        AttendeeStatus.TENTATIVE -> Att.ATTENDEE_STATUS_TENTATIVE
        AttendeeStatus.INVITED -> Att.ATTENDEE_STATUS_INVITED
        AttendeeStatus.NONE -> Att.ATTENDEE_STATUS_NONE
    }

    val reminderColumns = arrayOf(Rem.MINUTES, Rem.METHOD)

    fun reminder(c: Cursor): EventReminder {
        val minutes = c.int(Rem.MINUTES)
        val method = when (c.int(Rem.METHOD)) {
            Rem.METHOD_EMAIL -> ReminderMethod.EMAIL
            Rem.METHOD_SMS -> ReminderMethod.SMS
            Rem.METHOD_ALERT -> ReminderMethod.ALERT
            else -> ReminderMethod.DEFAULT
        }
        // "Use the default" is stored as -1 minutes; it is shown as the calendar's own default, which we cannot see, so it is left out.
        return EventReminder(if (minutes < 0) 0 else minutes, method)
    }

    fun reminderMethod(method: ReminderMethod): Int = when (method) {
        ReminderMethod.EMAIL -> Rem.METHOD_EMAIL
        ReminderMethod.SMS -> Rem.METHOD_SMS
        ReminderMethod.ALERT -> Rem.METHOD_ALERT
        ReminderMethod.DEFAULT -> Rem.METHOD_DEFAULT
    }

    val attendeeColumns = arrayOf(
        Att.ATTENDEE_NAME, Att.ATTENDEE_EMAIL, Att.ATTENDEE_STATUS, Att.ATTENDEE_RELATIONSHIP
    )

    fun attendee(c: Cursor): EventAttendee? {
        val email = c.text(Att.ATTENDEE_EMAIL)?.takeIf { it.isNotBlank() } ?: return null
        return EventAttendee(
            c.text(Att.ATTENDEE_NAME)?.takeIf { it.isNotBlank() }, email, status(c.int(Att.ATTENDEE_STATUS)),
            c.int(Att.ATTENDEE_RELATIONSHIP) == Att.RELATIONSHIP_ORGANIZER
        )
    }
}

private fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))
private fun Cursor.int(column: String): Int = getInt(getColumnIndexOrThrow(column))
private fun Cursor.text(column: String): String? = getString(getColumnIndexOrThrow(column))
private fun Cursor.empty(column: String): Boolean = isNull(getColumnIndexOrThrow(column))

/** Every remaining row of this cursor, converted. */
internal fun <T> Cursor.mapRows(transform: (Cursor) -> T): List<T> {
    val rows = ArrayList<T>()
    while (moveToNext()) rows += transform(this)
    return rows
}
