package com.zyke.message.domain.calendar

import java.time.LocalDate
import java.time.ZoneId

/** An event placed on a day's time grid: minutes from midnight, the column it sits in and how many columns share its time. */
data class PlacedEvent(val event: DeviceEvent, val startMinute: Int, val endMinute: Int, val column: Int, val columns: Int)

/** Lays timed events out side by side where they overlap, like every calendar grid does. Pure, so it is tested without a screen. */
object EventLayout {
    const val MINUTES_PER_DAY = 24 * 60

    /** An event shorter than this is drawn this tall so it can still be tapped. */
    const val MIN_VISIBLE_MINUTES = 30

    /** The timed (not all-day) events on [day], placed. An event crossing midnight is cut at the day's edges. */
    fun place(events: List<DeviceEvent>, day: LocalDate, zone: ZoneId): List<PlacedEvent> {
        val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val spans = events.filter { !it.allDay }.mapNotNull { event ->
            val start = ((event.startMillis - dayStart) / MS_PER_MINUTE).coerceIn(0L, MINUTES_PER_DAY.toLong()).toInt()
            val end = ((event.endMillis - dayStart) / MS_PER_MINUTE).coerceIn(0L, MINUTES_PER_DAY.toLong()).toInt()
            if (outside(event, start, end)) null
            else Span(event, start, maxOf(end, minOf(start + MIN_VISIBLE_MINUTES, MINUTES_PER_DAY)))
        }.sortedWith(compareBy<Span>({ it.start }, { -(it.end - it.start) }, { it.event.id }))
        val placed = ArrayList<PlacedEvent>()
        var cluster = ArrayList<Span>()
        var clusterEnd = -1
        for (span in spans) {
            if (cluster.isNotEmpty() && span.start >= clusterEnd) {
                placed += finish(cluster)
                cluster = ArrayList()
                clusterEnd = -1
            }
            cluster += span
            clusterEnd = maxOf(clusterEnd, span.end)
        }
        if (cluster.isNotEmpty()) placed += finish(cluster)
        return placed
    }

    /** Whether the clamped [start] and [end] mean the event is not on the day at all (it ended before the day, or starts after it). */
    private fun outside(event: DeviceEvent, start: Int, end: Int): Boolean {
        val emptyAfterClamp = end == start && event.endMillis != event.startMillis
        return end < start || emptyAfterClamp || start >= MINUTES_PER_DAY
    }

    private class Span(val event: DeviceEvent, val start: Int, val end: Int)

    private fun finish(cluster: List<Span>): List<PlacedEvent> {
        val columnEnds = ArrayList<Int>()
        val assigned = ArrayList<Pair<Span, Int>>()
        for (span in cluster) {
            var column = columnEnds.indexOfFirst { it <= span.start }
            if (column < 0) {
                columnEnds += span.end
                column = columnEnds.size - 1
            } else {
                columnEnds[column] = span.end
            }
            assigned += span to column
        }
        val columns = columnEnds.size
        return assigned.map { (span, column) -> PlacedEvent(span.event, span.start, span.end, column, columns) }
    }

    /** The events drawn in the all-day row of [day]: all-day ones. */
    fun allDay(events: List<DeviceEvent>): List<DeviceEvent> = events.filter { it.allDay }

    private const val MS_PER_MINUTE = 60_000L
}
