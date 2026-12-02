package com.zyke.message.domain.calendar

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** One line of the home-screen agenda widget: when, and what. */
data class WidgetRow(val time: String, val title: String)

/** Which events the home-screen widget lists and how it words their times. Pure. */
object WidgetAgenda {
    const val DEFAULT_ROWS = 4

    /**
     * The next [max] events: what is on now or still to come today, then the days after. All-day events of today come first, with "All day".
     * A time on a later day carries the weekday ("Thu 10:00").
     */
    fun rows(
        events: List<DeviceEvent>, now: Instant, zone: ZoneId, max: Int = DEFAULT_ROWS, h24: Boolean = false,
        locale: Locale = Locale.getDefault()
    ): List<WidgetRow> {
        val today = now.atZone(zone).toLocalDate()
        val nowMillis = now.toEpochMilli()
        val upcoming = events.filter { event ->
            if (event.allDay) event.endDate(zone) >= today else event.endMillis > nowMillis
        }
        val ordered = upcoming.sortedWith(
            compareBy<DeviceEvent>({ day(it, today, zone) }, { !it.allDay }, { it.startMillis }, { it.title.lowercase() })
        )
        return ordered.take(max).map { event ->
            val date = day(event, today, zone)
            val clock = EventFormat.clock(event.startMillis, zone, locale, h24)
            val time = when {
                event.allDay -> if (date == today) "All day" else weekday(date, locale) + " all day"
                date == today -> clock
                else -> weekday(date, locale) + " " + clock
            }
            WidgetRow(time, event.title.ifBlank { "(No title)" })
        }
    }

    /** The day an event is listed under: today when it started earlier and is still going. */
    private fun day(event: DeviceEvent, today: java.time.LocalDate, zone: ZoneId): java.time.LocalDate =
        maxOf(event.startDate(zone), today)

    private fun weekday(date: java.time.LocalDate, locale: Locale): String = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

    /** The date line over the rows: "Wed 2 Dec". */
    fun heading(now: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("EEE d MMM", locale).format(now.atZone(zone))
}
