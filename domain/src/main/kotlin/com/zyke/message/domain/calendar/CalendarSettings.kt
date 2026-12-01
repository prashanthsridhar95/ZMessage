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
    val askedWrite: Boolean = false
) {
    companion object {
        const val DEFAULT_REMINDER = 30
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
