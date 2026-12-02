package com.zyke.message.domain.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.time.temporal.WeekFields
import java.util.Locale

/** The four ways to look at the calendar. */
enum class ViewMode(val label: String) { MONTH("Month"), WEEK("Week"), DAY("Day"), AGENDA("Agenda") }

/** Which day a week starts on: the phone's language decides, or the person chose. */
enum class WeekStartChoice(val label: String) {
    SYSTEM("Phone's default"), MONDAY("Monday"), SUNDAY("Sunday"), SATURDAY("Saturday");

    fun resolve(locale: Locale = Locale.getDefault()): DayOfWeek = when (this) {
        SYSTEM -> WeekFields.of(locale).firstDayOfWeek
        MONDAY -> DayOfWeek.MONDAY
        SUNDAY -> DayOfWeek.SUNDAY
        SATURDAY -> DayOfWeek.SATURDAY
    }
}

/** A half-open run of days: [start] up to, not including, [endExclusive]. */
data class DayRange(val start: LocalDate, val endExclusive: LocalDate) {
    init {
        require(!endExclusive.isBefore(start)) { "range" }
    }

    val days: Int get() = (endExclusive.toEpochDay() - start.toEpochDay()).toInt()

    operator fun contains(day: LocalDate): Boolean = !day.isBefore(start) && day.isBefore(endExclusive)

    fun startMillis(zone: ZoneId): Long = start.atStartOfDay(zone).toInstant().toEpochMilli()
    fun endMillis(zone: ZoneId): Long = endExclusive.atStartOfDay(zone).toInstant().toEpochMilli()
}

/** The arithmetic of the views: which days a week, a month grid or an agenda window covers, and what to call them. */
object CalendarGrid {
    const val AGENDA_CHUNK_DAYS = 30
    private const val DAYS_IN_WEEK = 7

    /** The first day of the week that holds [date]. */
    fun weekStart(date: LocalDate, first: DayOfWeek): LocalDate {
        val back = (date.dayOfWeek.value - first.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
        return date.minusDays(back.toLong())
    }

    fun weekDays(date: LocalDate, first: DayOfWeek): List<LocalDate> {
        val start = weekStart(date, first)
        return (0 until DAYS_IN_WEEK).map { start.plusDays(it.toLong()) }
    }

    /** The weeks a month grid shows, each of seven days, from the week of the 1st to the week of the last day. */
    fun monthWeeks(month: YearMonth, first: DayOfWeek): List<List<LocalDate>> {
        val start = weekStart(month.atDay(1), first)
        val last = month.atEndOfMonth()
        val weeks = ArrayList<List<LocalDate>>()
        var cursor = start
        while (!cursor.isAfter(last)) {
            weeks += (0 until DAYS_IN_WEEK).map { cursor.plusDays(it.toLong()) }
            cursor = cursor.plusDays(DAYS_IN_WEEK.toLong())
        }
        return weeks
    }

    /** The days to read events for while [mode] shows [anchor] (the month grid includes the days of the next and last month it shows). */
    fun range(mode: ViewMode, anchor: LocalDate, first: DayOfWeek, agendaDays: Int = AGENDA_CHUNK_DAYS): DayRange = when (mode) {
        ViewMode.MONTH -> monthWeeks(YearMonth.from(anchor), first).let { DayRange(it.first().first(), it.last().last().plusDays(1)) }
        ViewMode.WEEK -> weekStart(anchor, first).let { DayRange(it, it.plusDays(DAYS_IN_WEEK.toLong())) }
        ViewMode.DAY -> DayRange(anchor, anchor.plusDays(1))
        ViewMode.AGENDA -> DayRange(anchor, anchor.plusDays(agendaDays.toLong()))
    }

    /**
     * The days to read while [mode] shows [anchor]: like [range], but the month also holds the grids of the months either side (so a
     * swipe shows them already filled) and the agenda reaches [agendaPast] days back from the chosen day.
     */
    fun loadRange(mode: ViewMode, anchor: LocalDate, first: DayOfWeek, agendaDays: Int = AGENDA_CHUNK_DAYS, agendaPast: Int = 0): DayRange =
        when (mode) {
            ViewMode.MONTH -> {
                val month = YearMonth.from(anchor)
                val before = range(mode, month.minusMonths(1).atDay(1), first)
                val after = range(mode, month.plusMonths(1).atDay(1), first)
                DayRange(before.start, after.endExclusive)
            }
            ViewMode.AGENDA -> DayRange(anchor.minusDays(agendaPast.toLong()), anchor.plusDays(agendaDays.toLong()))
            else -> range(mode, anchor, first, agendaDays)
        }

    /** The anchor after the person pages one step [forward] (or back) in [mode]. */
    fun step(mode: ViewMode, anchor: LocalDate, forward: Boolean): LocalDate {
        val sign = if (forward) 1L else -1L
        return when (mode) {
            ViewMode.MONTH -> anchor.plusMonths(sign)
            ViewMode.WEEK -> anchor.plusWeeks(sign)
            ViewMode.DAY -> anchor.plusDays(sign)
            ViewMode.AGENDA -> anchor.plusDays(sign * AGENDA_CHUNK_DAYS)
        }
    }

    /** The ISO week number (Monday-based, the one calendars print). */
    fun weekNumber(date: LocalDate): Int = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    /** The single letters over a month grid, starting at [first]. */
    fun weekdayLetters(first: DayOfWeek, locale: Locale = Locale.getDefault()): List<String> =
        (0 until DAYS_IN_WEEK).map { first.plus(it.toLong()).getDisplayName(java.time.format.TextStyle.NARROW, locale) }

    /** The title of the screen: "December 2026", "7 - 13 Dec 2026", "Wed 9 Dec". */
    fun title(mode: ViewMode, anchor: LocalDate, first: DayOfWeek, locale: Locale = Locale.getDefault()): String {
        val month = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", locale)
        return when (mode) {
            ViewMode.MONTH, ViewMode.AGENDA -> month.format(anchor)
            ViewMode.DAY -> java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", locale).format(anchor)
            ViewMode.WEEK -> weekTitle(weekDays(anchor, first), locale)
        }
    }

    private fun weekTitle(days: List<LocalDate>, locale: Locale): String {
        val from = days.first()
        val to = days.last()
        val short = java.time.format.DateTimeFormatter.ofPattern("MMM", locale)
        return when {
            from.month == to.month -> "${from.dayOfMonth} - ${to.dayOfMonth} ${short.format(to)} ${to.year}"
            from.year == to.year -> "${from.dayOfMonth} ${short.format(from)} - ${to.dayOfMonth} ${short.format(to)} ${to.year}"
            else -> "${from.dayOfMonth} ${short.format(from)} ${from.year} - ${to.dayOfMonth} ${short.format(to)} ${to.year}"
        }
    }
}
