package com.zyke.message.presentation.calendar

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.MinuteSpan
import java.time.LocalDate
import java.time.ZoneId

/** What a finger is doing on the grid: making a new block, moving one, or stretching its end. */
internal enum class DragKind { CREATE, MOVE, RESIZE }

/** The block under a drag: for [event] (null while creating), on day number [dayIndex] of the grid, over [span]. */
internal class GridDrag(val event: DeviceEvent?, val dayIndex: Int, val span: MinuteSpan, val kind: DragKind)

private const val MS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val NEARLY_ONE = 0.001f

/** The minutes of [event] on [day] from midnight, or null when it is not a plain event inside that one day (all-day, multi-day). */
internal fun spanInDay(event: DeviceEvent, day: LocalDate, zone: ZoneId): MinuteSpan? {
    if (event.allDay || event.startDate(zone) != day || event.endDate(zone) != day) return null
    val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val start = ((event.startMillis - dayStart) / MS_PER_MINUTE).toInt().coerceIn(0, MINUTES_PER_DAY)
    val end = ((event.endMillis - dayStart) / MS_PER_MINUTE).toInt().coerceIn(start, MINUTES_PER_DAY)
    return MinuteSpan(start, end)
}

/** The instant [minute] after midnight of [day] (a minute at or past the end of the day is the start of the next one). */
internal fun millisAt(day: LocalDate, minute: Int, zone: ZoneId): Long {
    if (minute >= MINUTES_PER_DAY) return day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return day.atTime(minute / MINUTES_PER_HOUR, minute % MINUTES_PER_HOUR).atZone(zone).toInstant().toEpochMilli()
}

/**
 * Two fingers spread or pinch the hours: it listens in the initial pass so the scroll under it does not also move, and tells the caller the
 * factor of each step. One finger is left alone, so scrolling and the long-press gestures are untouched.
 */
internal fun Modifier.pinchToZoom(onZoom: (Float) -> Unit, onEnd: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pinched = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.size >= 2) {
                val zoom = event.calculateZoom()
                if (kotlin.math.abs(zoom - 1f) > NEARLY_ONE) {
                    pinched = true
                    onZoom(zoom)
                    event.changes.forEach { it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
        if (pinched) onEnd()
    }
}
