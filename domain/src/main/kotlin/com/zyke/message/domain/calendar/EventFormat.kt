package com.zyke.message.domain.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The words of the event screens, made from values so they are tested and read the same everywhere. */
object EventFormat {
    /** The reminder choices the editor offers, in minutes before. */
    val reminderChoices: List<Int> = listOf(0, 5, 10, 15, 30, 60, 120, 1440, 2880, 10_080)
    private const val MINUTES_PER_HOUR = 60
    private const val MINUTES_PER_DAY = 1440
    private const val MINUTES_PER_WEEK = 10_080

    /** "At time of event", "10 minutes before", "1 hour before", "2 days before", "1 week before". */
    fun reminder(minutesBefore: Int): String = when {
        minutesBefore == 0 -> "At time of event"
        minutesBefore % MINUTES_PER_WEEK == 0 -> unit(minutesBefore / MINUTES_PER_WEEK, "week")
        minutesBefore % MINUTES_PER_DAY == 0 -> unit(minutesBefore / MINUTES_PER_DAY, "day")
        minutesBefore % MINUTES_PER_HOUR == 0 -> unit(minutesBefore / MINUTES_PER_HOUR, "hour")
        else -> unit(minutesBefore, "minute")
    }

    private fun unit(n: Int, name: String): String = "$n $name${if (n == 1) "" else "s"} before"

    /** "No guests", "3 guests: 2 yes, 1 no reply". */
    fun guests(attendees: List<EventAttendee>): String {
        if (attendees.isEmpty()) return "No guests"
        val yes = attendees.count { it.status == AttendeeStatus.ACCEPTED }
        val no = attendees.count { it.status == AttendeeStatus.DECLINED }
        val maybe = attendees.count { it.status == AttendeeStatus.TENTATIVE }
        val waiting = attendees.size - yes - no - maybe
        val parts = listOfNotNull(
            "$yes yes".takeIf { yes > 0 }, "$no no".takeIf { no > 0 },
            "$maybe maybe".takeIf { maybe > 0 }, "$waiting no reply".takeIf { waiting > 0 }
        )
        return "${attendees.size} guest${if (attendees.size == 1) "" else "s"}: ${parts.joinToString(", ")}"
    }

    /** "Wed 9 Dec", with the year when it is not the year of [today]. */
    fun dayLabel(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val pattern = if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy"
        return DateTimeFormatter.ofPattern(pattern, locale).format(date)
    }

    /** "1:00 PM". */
    fun clock(millis: Long, zone: ZoneId, locale: Locale = Locale.getDefault(), h24: Boolean = false): String =
        DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", locale).format(Instant.ofEpochMilli(millis).atZone(zone))

    /** The time of a timed event in one line: "1:00 - 2:00 PM", "11:00 PM - 1:00 AM", "1:00 PM". All-day is "All day". */
    fun timeRange(event: DeviceEvent, viewerZone: ZoneId, locale: Locale = Locale.getDefault(), h24: Boolean = false): String {
        if (event.allDay) return "All day"
        val start = clock(event.startMillis, viewerZone, locale, h24)
        if (event.endMillis == event.startMillis) return start
        val end = clock(event.endMillis, viewerZone, locale, h24)
        if (h24) return "$start - $end"
        val startPeriod = start.substringAfterLast(' ')
        return if (startPeriod == end.substringAfterLast(' ') && event.startDate(viewerZone) == event.endDate(viewerZone)) {
            "${start.substringBeforeLast(' ')} - $end"
        } else {
            "$start - $end"
        }
    }

    /** The whole "when" of the detail page: "Wed 9 Dec, 1:00 - 2:00 PM", "Wed 9 Dec - Fri 11 Dec, all day". */
    fun whenLine(
        event: DeviceEvent, viewerZone: ZoneId, today: LocalDate, locale: Locale = Locale.getDefault(), h24: Boolean = false
    ): String {
        val first = event.startDate(viewerZone)
        val last = event.endDate(viewerZone)
        if (event.allDay) {
            return if (first == last) "${dayLabel(first, today, locale)}, all day"
            else "${dayLabel(first, today, locale)} - ${dayLabel(last, today, locale)}, all day"
        }
        if (first == last) return "${dayLabel(first, today, locale)}, ${timeRange(event, viewerZone, locale, h24)}"
        return "${dayLabel(first, today, locale)}, ${clock(event.startMillis, viewerZone, locale, h24)} - " +
            "${dayLabel(last, today, locale)}, ${clock(event.endMillis, viewerZone, locale, h24)}"
    }

    /** "UTC+05:30" for [zone] at [atMillis]. */
    fun offsetLabel(zone: ZoneId, atMillis: Long): String {
        val offset = zone.rules.getOffset(Instant.ofEpochMilli(atMillis))
        return if (offset == ZoneOffset.UTC) "UTC" else "UTC$offset"
    }

    /**
     * What to say about the zone of an event on the detail page, or null when there is nothing to say: the event was made in another zone,
     * so its times are shown in the viewer's (the phone's) zone. All-day events have no zone.
     */
    fun zoneNote(event: DeviceEvent, viewerZone: ZoneId, locale: Locale = Locale.getDefault()): String? {
        if (event.allDay) return null
        val own = runCatching { ZoneId.of(event.zone) }.getOrNull() ?: return null
        val ownOffset = own.rules.getOffset(Instant.ofEpochMilli(event.startMillis))
        val viewerOffset = viewerZone.rules.getOffset(Instant.ofEpochMilli(event.startMillis))
        if (ownOffset == viewerOffset) return null
        val name = own.getDisplayName(TextStyle.FULL, locale)
        val ownLabel = offsetLabel(own, event.startMillis)
        return "Set in $name ($ownLabel). Shown in your time zone (${offsetLabel(viewerZone, event.startMillis)})."
    }

    /** The line under the date fields of the editor. */
    fun editorZoneNote(allDay: Boolean, zone: ZoneId, atMillis: Long, locale: Locale = Locale.getDefault()): String =
        if (allDay) "An all-day event has no time zone: it stays on the same date everywhere."
        else "Times are in ${zone.getDisplayName(TextStyle.FULL, locale)} (${offsetLabel(zone, atMillis)}), this phone's time zone."
}
