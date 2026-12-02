package com.zyke.message.domain.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * A calendar of the phone's calendar provider (`CalendarContract`), including those of Google accounts. Not to be confused with
 * [CalendarEvent] above, which is something the person put on Zyke Message's own bills-and-plans calendar; the types here are
 * the device's: [DeviceEvent], [CalendarInfo]. Docs: docs/SUITE.md.
 */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val accountType: String,
    /** 0xAARRGGBB as the provider stores it. */
    val colorArgb: Int,
    val writable: Boolean,
    val visible: Boolean = true,
    /** The account's own main calendar. */
    val primary: Boolean = false
) {
    val isGoogle: Boolean get() = accountType == GOOGLE_TYPE

    companion object {
        const val GOOGLE_TYPE = "com.google"
    }
}

enum class ReminderMethod { ALERT, EMAIL, SMS, DEFAULT }

/** A reminder [minutesBefore] the start (0 at the start). */
data class EventReminder(val minutesBefore: Int, val method: ReminderMethod = ReminderMethod.ALERT) {
    init {
        require(minutesBefore >= 0) { "minutes" }
    }
}

enum class AttendeeStatus { NONE, ACCEPTED, DECLINED, TENTATIVE, INVITED }

/** Whether the person shows as busy or free while the event runs. */
enum class EventAvailability { BUSY, FREE }

/** Who else may see the event on a shared calendar. */
enum class EventVisibility(val label: String) { DEFAULT("Calendar default"), PRIVATE("Private"), PUBLIC("Public") }

/** A person on an event, as simple fields: the app shows them and can add an email; it does not send invitations itself. */
data class EventAttendee(
    val name: String?,
    val email: String,
    val status: AttendeeStatus = AttendeeStatus.NONE,
    val organizer: Boolean = false
)

/**
 * One event or one occurrence of a repeating event. Times are epoch milliseconds. An all-day event is stored by the provider as whole
 * days in UTC, so [startMillis] and [endMillis] are UTC midnights and [zone] is `UTC`; use [startDate] and [occursOn] rather than the raw times.
 */
data class DeviceEvent(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    val zone: String = "UTC",
    val location: String? = null,
    val description: String? = null,
    /** The repeat rule as the provider stores it (RFC 5545), or null for a single event. */
    val repeatRule: String? = null,
    val colorArgb: Int? = null,
    val reminders: List<EventReminder> = emptyList(),
    val attendees: List<EventAttendee> = emptyList(),
    /** The person's own answer is "no" (the provider's self attendee status); [CalendarFilter] hides these unless asked. */
    val declined: Boolean = false,
    /** The organiser's address, when the provider knows it. */
    val organizer: String? = null,
    val availability: EventAvailability = EventAvailability.BUSY,
    val visibility: EventVisibility = EventVisibility.DEFAULT,
    /** The person's own answer as the provider holds it (none when they were not invited). */
    val selfStatus: AttendeeStatus = AttendeeStatus.NONE
) {
    init {
        require(endMillis >= startMillis) { "end before start" }
    }

    val repeats: Boolean get() = !repeatRule.isNullOrBlank()

    /** The day the event starts, in the viewer's [viewerZone] (an all-day event keeps its own date whatever the zone). */
    fun startDate(viewerZone: ZoneId): LocalDate = date(startMillis, viewerZone)

    /** The last day the event covers (an all-day event's end is the start of the day after, so one day back). */
    fun endDate(viewerZone: ZoneId): LocalDate {
        val end = if (allDay) endMillis - 1 else endMillis
        return date(maxOf(end, startMillis), viewerZone)
    }

    /** Whether the event is on [day] at all. */
    fun occursOn(day: LocalDate, viewerZone: ZoneId): Boolean = day >= startDate(viewerZone) && day <= endDate(viewerZone)

    private fun date(millis: Long, viewerZone: ZoneId): LocalDate =
        Instant.ofEpochMilli(millis).atZone(if (allDay) ZoneOffset.UTC else viewerZone).toLocalDate()
}

/** What the event editor collects. [id] null creates. */
data class EventDraft(
    val id: Long? = null,
    val calendarId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    val zone: String = "UTC",
    val location: String? = null,
    val description: String? = null,
    val reminders: List<EventReminder> = emptyList(),
    /** The repeat rule (RFC 5545, see [Recurrence]), or null for a single event. */
    val repeatRule: String? = null,
    val availability: EventAvailability = EventAvailability.BUSY,
    val visibility: EventVisibility = EventVisibility.DEFAULT,
    /** Email addresses to invite; only added to a new event (the provider's sync adapter sends the invitations). */
    val guests: List<String> = emptyList(),
    /** The event's own colour, or null for its calendar's. */
    val colorArgb: Int? = null
)

/** Why a draft cannot be saved. */
enum class EventDraftProblem { NO_TITLE, END_BEFORE_START, NO_CALENDAR, TOO_MANY_REMINDERS }

object EventDrafts {
    const val MAX_REMINDERS = 5

    /** What is wrong with [draft], or null. [calendars] are the writable ones; the draft's calendar must be among them. */
    fun problem(draft: EventDraft, calendars: List<CalendarInfo>): EventDraftProblem? = when {
        draft.title.isBlank() -> EventDraftProblem.NO_TITLE
        draft.endMillis < draft.startMillis -> EventDraftProblem.END_BEFORE_START
        calendars.none { it.id == draft.calendarId && it.writable } -> EventDraftProblem.NO_CALENDAR
        draft.reminders.size > MAX_REMINDERS -> EventDraftProblem.TOO_MANY_REMINDERS
        else -> null
    }

    /** The calendar a new event goes to: the [preferredId] if writable, else the first writable primary one, else the first writable. */
    fun defaultCalendar(calendars: List<CalendarInfo>, preferredId: Long?): CalendarInfo? {
        val writable = calendars.filter { it.writable }
        return writable.firstOrNull { it.id == preferredId } ?: writable.firstOrNull { it.primary } ?: writable.firstOrNull()
    }
}
