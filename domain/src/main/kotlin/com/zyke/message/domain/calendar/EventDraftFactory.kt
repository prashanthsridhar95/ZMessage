package com.zyke.message.domain.calendar

import com.zyke.message.domain.suite.SuiteLink
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Makes the drafts the editor starts from: a new event on a day, from a link, from words, or the event being changed. */
object EventDraftFactory {
    const val DEFAULT_MINUTES = 60
    private const val MS_PER_MINUTE = 60_000L
    private const val MS_PER_DAY = 86_400_000L

    /** The next full hour after [now] on [day] (the start of a new event); a day that is not today starts at 9:00. */
    fun startOn(day: LocalDate, now: LocalDateTime): LocalDateTime =
        if (day == now.toLocalDate()) now.plusHours(1).withMinute(0).withSecond(0).withNano(0).takeIf { it.toLocalDate() == day }
            ?: day.atTime(LocalTime.of(LAST_HOUR, 0))
        else day.atTime(LocalTime.of(DEFAULT_START_HOUR, 0))

    private const val DEFAULT_START_HOUR = 9
    private const val LAST_HOUR = 23

    /** A blank new event on [day]: one hour from the next full hour, the default calendar and the default reminder. */
    fun blank(day: LocalDate, now: LocalDateTime, zone: ZoneId, calendarId: Long, settings: CalendarSettings): EventDraft {
        val start = startOn(day, now).atZone(zone).toInstant().toEpochMilli()
        return EventDraft(
            calendarId = calendarId, title = "", startMillis = start, endMillis = start + settings.defaultDurationMinutes * MS_PER_MINUTE,
            zone = zone.id, reminders = listOfNotNull(settings.defaultReminderMinutes?.let { EventReminder(it) })
        )
    }

    /** A new event from a link another app (or Zyke Message's "Add to calendar") sent. */
    fun fromLink(link: SuiteLink.NewEvent, now: LocalDateTime, zone: ZoneId, calendarId: Long, settings: CalendarSettings): EventDraft {
        val base = blank(now.toLocalDate(), now, zone, calendarId, settings)
        val start = link.startMillis ?: base.startMillis
        return base.copy(
            title = link.title.orEmpty(), description = link.note, startMillis = start, endMillis = start + DEFAULT_MINUTES * MS_PER_MINUTE
        )
    }

    /** A draft from what [QuickAdd] understood; [base] supplies the calendar, zone and reminder. */
    fun fromQuickAdd(result: QuickAddResult, base: EventDraft, today: LocalDate, now: LocalDateTime): EventDraft {
        val zone = ZoneId.of(base.zone)
        val day = result.date ?: today
        val repeat = result.repeat?.let { Recurrence.build(it, result.allDay) }
        val title = result.title
        if (result.allDay) {
            val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            return base.copy(
                title = title, allDay = true, zone = "UTC", startMillis = start, endMillis = start + MS_PER_DAY,
                location = result.location, repeatRule = repeat
            )
        }
        val startTime = result.start ?: startOn(day, now).toLocalTime()
        val startMillis = day.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
        val end = result.end?.let { day.atTime(it).atZone(zone).toInstant().toEpochMilli() }?.takeIf { it > startMillis }
        val endMillis = end ?: (startMillis + (result.durationMinutes ?: DEFAULT_MINUTES) * MS_PER_MINUTE)
        return base.copy(title = title, startMillis = startMillis, endMillis = endMillis, location = result.location, repeatRule = repeat)
    }

    /** The event as a draft, to change it or to put it back after an undo. */
    fun fromEvent(event: DeviceEvent): EventDraft = EventDraft(
        id = event.id, calendarId = event.calendarId, title = event.title, startMillis = event.startMillis, endMillis = event.endMillis,
        allDay = event.allDay, zone = event.zone, location = event.location, description = event.description,
        reminders = event.reminders, repeatRule = event.repeatRule, availability = event.availability, visibility = event.visibility,
        colorArgb = event.colorArgb
    )

    /** An all-day draft's days: the first day and the last (the stored end is the start of the day after). */
    fun allDayDates(draft: EventDraft): Pair<LocalDate, LocalDate> {
        val first = java.time.Instant.ofEpochMilli(draft.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val last = java.time.Instant.ofEpochMilli(maxOf(draft.endMillis - 1, draft.startMillis)).atZone(ZoneOffset.UTC).toLocalDate()
        return first to last
    }

    /** [draft] switched to all-day over the days [first]..[last], or back to a timed event on [first] at 9:00 for an hour. */
    fun withAllDay(draft: EventDraft, allDay: Boolean, first: LocalDate, last: LocalDate, zone: ZoneId): EventDraft =
        if (allDay) {
            val start = first.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val end = last.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            draft.copy(allDay = true, zone = "UTC", startMillis = start, endMillis = end)
        } else {
            val start = first.atTime(DEFAULT_START_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
            draft.copy(allDay = false, zone = zone.id, startMillis = start, endMillis = start + DEFAULT_MINUTES * MS_PER_MINUTE)
        }
}
