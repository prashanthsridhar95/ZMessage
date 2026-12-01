package com.zyke.message.domain.calendar

import java.time.LocalDate
import java.time.ZoneId

/** Which events the views show: hidden calendars and, unless asked for, the ones the person declined. */
object CalendarFilter {
    fun visible(events: List<DeviceEvent>, hiddenCalendars: Set<Long>, showDeclined: Boolean): List<DeviceEvent> =
        events.filter { it.calendarId !in hiddenCalendars && (showDeclined || !it.declined) }
}

/** The events of each day, in the order a day lists them: all-day first, then by start, then by title. */
object DayIndex {
    private val order = compareBy<DeviceEvent>({ !it.allDay }, { it.startMillis }, { it.title.lowercase() }, { it.id })

    /** A multi-day event is on each day it covers inside [range]. */
    fun build(events: List<DeviceEvent>, range: DayRange, zone: ZoneId): Map<LocalDate, List<DeviceEvent>> {
        val byDay = HashMap<LocalDate, MutableList<DeviceEvent>>()
        for (event in events) {
            var day = maxOf(event.startDate(zone), range.start)
            val last = minOf(event.endDate(zone), range.endExclusive.minusDays(1))
            while (!day.isAfter(last)) {
                byDay.getOrPut(day) { ArrayList() } += event
                day = day.plusDays(1)
            }
        }
        return byDay.mapValues { (_, list) -> list.sortedWith(order) }
    }

    /** The distinct calendar colours on a day, in order, for the dots of the month grid. */
    fun dotColors(events: List<DeviceEvent>, colorOf: (DeviceEvent) -> Int): List<Int> = events.map(colorOf).distinct()
}

/** One day of the agenda list. */
data class AgendaDay(val date: LocalDate, val events: List<DeviceEvent>, val isToday: Boolean)

object AgendaBuilder {
    /** The days of [range] that have something on them, plus today when it falls inside (an empty day says so). */
    fun build(index: Map<LocalDate, List<DeviceEvent>>, range: DayRange, today: LocalDate): List<AgendaDay> {
        val days = ArrayList<AgendaDay>()
        var day = range.start
        while (day.isBefore(range.endExclusive)) {
            val events = index[day].orEmpty()
            if (events.isNotEmpty() || day == today) days += AgendaDay(day, events, day == today)
            day = day.plusDays(1)
        }
        return days
    }
}
