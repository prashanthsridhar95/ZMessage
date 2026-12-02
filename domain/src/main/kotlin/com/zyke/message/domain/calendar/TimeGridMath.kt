package com.zyke.message.domain.calendar

import kotlin.math.roundToInt

/** A span of a day in minutes from midnight: [start] up to [end]. */
data class MinuteSpan(val start: Int, val end: Int) {
    val duration: Int get() = end - start
}

/**
 * The arithmetic behind the week and day grid's touch: where a finger is in minutes, snapping to a quarter hour, creating a block by
 * dragging over empty time, moving a block, stretching its ends, and pinching the hour height. Pure, so it is tested without a screen.
 */
object TimeGridMath {
    const val SNAP_MINUTES = 15
    const val MIN_DURATION = 15
    const val MINUTES_PER_DAY = 24 * 60
    const val MIN_HOUR_DP = 36f
    const val MAX_HOUR_DP = 150f
    const val DEFAULT_HOUR_DP = 56f
    private const val MINUTES_PER_HOUR = 60f
    private const val HOUR_FRACTION_BEFORE_NOW = 1.5f

    /** The minute under a touch at [y] pixels from the top of the grid, not snapped. */
    fun minuteAt(y: Float, hourPx: Float): Int = (y / hourPx * MINUTES_PER_HOUR).roundToInt().coerceIn(0, MINUTES_PER_DAY)

    /** [minutes] rounded to the nearest [step], kept inside the day. */
    fun snap(minutes: Int, step: Int = SNAP_MINUTES): Int = ((minutes.toFloat() / step).roundToInt() * step).coerceIn(0, MINUTES_PER_DAY)

    /** The block made by pressing at [downY] and dragging to [currentY]: either direction, snapped, at least [MIN_DURATION] long. */
    fun created(downY: Float, currentY: Float, hourPx: Float): MinuteSpan {
        val first = snap(minuteAt(minOf(downY, currentY), hourPx))
        val last = snap(minuteAt(maxOf(downY, currentY), hourPx))
        val start = first.coerceAtMost(MINUTES_PER_DAY - MIN_DURATION)
        return MinuteSpan(start, maxOf(last, start + MIN_DURATION).coerceAtMost(MINUTES_PER_DAY))
    }

    /** A tap on empty time: an hour-long block starting at the snapped minute under the finger (the last hour of the day is clamped). */
    fun tapped(y: Float, hourPx: Float, length: Int = EventDraftFactory.DEFAULT_MINUTES): MinuteSpan {
        val start = snap(minuteAt(y, hourPx)).coerceAtMost(MINUTES_PER_DAY - MIN_DURATION)
        return MinuteSpan(start, (start + length).coerceAtMost(MINUTES_PER_DAY))
    }

    /** [span] moved by [deltaMinutes] (snapped), its length kept, held inside the day. */
    fun moved(span: MinuteSpan, deltaMinutes: Int): MinuteSpan {
        val length = span.duration
        val start = snap(span.start + deltaMinutes).coerceIn(0, MINUTES_PER_DAY - length)
        return MinuteSpan(start, start + length)
    }

    /** The end of [span] dragged by [deltaMinutes] (snapped), never closer than [MIN_DURATION] to the start. */
    fun endResized(span: MinuteSpan, deltaMinutes: Int): MinuteSpan =
        MinuteSpan(span.start, snap(span.end + deltaMinutes).coerceIn(span.start + MIN_DURATION, MINUTES_PER_DAY))

    /** The start of [span] dragged by [deltaMinutes] (snapped), never closer than [MIN_DURATION] to the end. */
    fun startResized(span: MinuteSpan, deltaMinutes: Int): MinuteSpan =
        MinuteSpan(snap(span.start + deltaMinutes).coerceIn(0, span.end - MIN_DURATION), span.end)

    /** The whole days a horizontal drag of [dxPx] crosses when each day is [dayWidthPx] wide (rounded to the nearest day). */
    fun daysShifted(dxPx: Float, dayWidthPx: Float): Int = if (dayWidthPx <= 0f) 0 else (dxPx / dayWidthPx).roundToInt()

    /** The hour height after a pinch of [scale] (above 1 spreads), kept between [MIN_HOUR_DP] and [MAX_HOUR_DP]. */
    fun zoomed(hourDp: Float, scale: Float): Float = (hourDp * scale).coerceIn(MIN_HOUR_DP, MAX_HOUR_DP)

    /** The scroll offset, in pixels, that puts the current time a little below the top of a viewport [viewportPx] high. */
    fun scrollForNow(nowMinute: Int, hourPx: Float, viewportPx: Float, contentPx: Float): Int {
        val target = (nowMinute / MINUTES_PER_HOUR - HOUR_FRACTION_BEFORE_NOW) * hourPx
        return target.coerceIn(0f, maxOf(0f, contentPx - viewportPx)).roundToInt()
    }

    /** The span, in the same minutes, a block is drawn over: an event shorter than [MIN_DURATION] is still drawn tall enough to touch. */
    fun drawn(span: MinuteSpan): MinuteSpan = MinuteSpan(span.start, maxOf(span.end, span.start + MIN_DURATION))

    /** How much an event block of [heightDp] can say: the title only, the title and the time, or those and the place. */
    fun detailFor(heightDp: Float, lineDp: Float): BlockDetail = when {
        heightDp >= lineDp * LINES_FOR_PLACE -> BlockDetail.TITLE_TIME_PLACE
        heightDp >= lineDp * LINES_FOR_TIME -> BlockDetail.TITLE_TIME
        else -> BlockDetail.TITLE
    }

    private const val LINES_FOR_TIME = 2.6f
    private const val LINES_FOR_PLACE = 3.6f
}

/** What an event block of the time grid has room to show. */
enum class BlockDetail { TITLE, TITLE_TIME, TITLE_TIME_PLACE }
