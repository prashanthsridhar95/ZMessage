package com.zyke.message.domain.calendar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the person chose in Zyke Calendar's own settings, and the small remembered things of the screens. Stored on the phone only. */
data class CalendarSettings(
    /** The calendar new events go to; null means the Google account's main one. */
    val defaultCalendarId: Long? = null,
    val weekStart: WeekStartChoice = WeekStartChoice.SYSTEM,
    /** The reminder a new event starts with, in minutes before; null for none. */
    val defaultReminderMinutes: Int? = DEFAULT_REMINDER,
    val showWeekNumbers: Boolean = false,
    val showDeclined: Boolean = false,
    val view: ViewMode = ViewMode.MONTH,
    /** Calendars hidden in Zyke Calendar only; the phone's own calendar apps are not touched. */
    val hiddenCalendarIds: Set<Long> = emptySet(),
    /** The "Bills and payments" layer from Zyke Message's plan ahead. */
    val showBills: Boolean = false,
    /** Whether the system's permission dialog has been shown already (to tell "not yet asked" from "asked, said no, do not ask again"). */
    val askedRead: Boolean = false,
    val askedWrite: Boolean = false,
    /** Flights and trains of Zyke Message, drawn read only. */
    val showTrips: Boolean = false,
    /** Subscriptions, EMIs and rent of Zyke Message's plan, drawn read only. */
    val showRenewals: Boolean = false,
    val density: CalendarDensity = CalendarDensity.COMFORTABLE,
    val clock: ClockChoice = ClockChoice.SYSTEM,
    /** How long a new event lasts when only its start is known. */
    val defaultDurationMinutes: Int = EventDraftFactory.DEFAULT_MINUTES,
    /** The height of an hour in the week and day grid, as pinched. */
    val hourHeightDp: Float = TimeGridMath.DEFAULT_HOUR_DP
) {
    companion object {
        const val DEFAULT_REMINDER = 30
        val durationChoices: List<Int> = listOf(15, 30, 45, 60, 90, 120)
    }
}

/** How tight the views are drawn: comfortable (the default) or compact (smaller chips and rows, more on a screen). */
enum class CalendarDensity(val label: String) { COMFORTABLE("Comfortable"), COMPACT("Compact") }

/** Whether times are written with am and pm, on a 24-hour clock, or as the phone does. */
enum class ClockChoice(val label: String) {
    SYSTEM("Phone's setting"), H12("12-hour"), H24("24-hour");

    /** Whether times are written on a 24-hour clock, given what the phone's own setting says ([systemIs24]). */
    fun is24(systemIs24: Boolean): Boolean = when (this) {
        SYSTEM -> systemIs24
        H12 -> false
        H24 -> true
    }
}

/** Reads and changes [CalendarSettings]. Implemented in `data/calendar`; [InMemoryCalendarPreferences] in tests. */
interface CalendarPreferences {
    val settings: StateFlow<CalendarSettings>
    fun update(change: (CalendarSettings) -> CalendarSettings)
}

object NoCalendarPreferences : CalendarPreferences {
    override val settings: StateFlow<CalendarSettings> = MutableStateFlow(CalendarSettings())
    override fun update(change: (CalendarSettings) -> CalendarSettings) = Unit
}

class InMemoryCalendarPreferences(initial: CalendarSettings = CalendarSettings()) : CalendarPreferences {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<CalendarSettings> = state.asStateFlow()
    override fun update(change: (CalendarSettings) -> CalendarSettings) = state.update(change)
}
