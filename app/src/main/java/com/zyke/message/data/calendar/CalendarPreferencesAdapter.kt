package com.zyke.message.data.calendar

import android.content.Context
import android.content.SharedPreferences
import com.zyke.message.domain.calendar.CalendarDensity
import com.zyke.message.domain.calendar.CalendarPreferences
import com.zyke.message.domain.calendar.CalendarSettings
import com.zyke.message.domain.calendar.ClockChoice
import com.zyke.message.domain.calendar.EventDraftFactory
import com.zyke.message.domain.calendar.TimeGridMath
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.domain.calendar.WeekStartChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** [CalendarPreferences] in a private preferences file of the app (never in a backup, never leaves the phone). Holds choices and ids only. */
class CalendarPreferencesAdapter(context: Context) : CalendarPreferences {
    private val prefs: SharedPreferences = (context.applicationContext ?: context).getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    override val settings: StateFlow<CalendarSettings> = state.asStateFlow()

    @Synchronized
    override fun update(change: (CalendarSettings) -> CalendarSettings) {
        val next = change(state.value)
        if (next == state.value) return
        write(next)
        state.value = next
    }

    private fun read(): CalendarSettings = CalendarSettings(
        defaultCalendarId = prefs.getLong(DEFAULT_CALENDAR, NONE).takeIf { it != NONE },
        weekStart = WeekStartChoice.entries.firstOrNull { it.name == prefs.getString(WEEK_START, null) } ?: WeekStartChoice.SYSTEM,
        defaultReminderMinutes = prefs.getInt(DEFAULT_REMINDER, CalendarSettings.DEFAULT_REMINDER).takeIf { it >= 0 },
        showWeekNumbers = prefs.getBoolean(WEEK_NUMBERS, false),
        showDeclined = prefs.getBoolean(DECLINED, false),
        view = ViewMode.entries.firstOrNull { it.name == prefs.getString(VIEW, null) } ?: ViewMode.MONTH,
        hiddenCalendarIds = prefs.getStringSet(HIDDEN, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        showBills = prefs.getBoolean(BILLS, false),
        askedRead = prefs.getBoolean(ASKED_READ, false),
        askedWrite = prefs.getBoolean(ASKED_WRITE, false),
        showTrips = prefs.getBoolean(TRIPS, false),
        showRenewals = prefs.getBoolean(RENEWALS, false),
        density = CalendarDensity.entries.firstOrNull { it.name == prefs.getString(DENSITY, null) } ?: CalendarDensity.COMFORTABLE,
        clock = ClockChoice.entries.firstOrNull { it.name == prefs.getString(CLOCK, null) } ?: ClockChoice.SYSTEM,
        defaultDurationMinutes = prefs.getInt(DURATION, EventDraftFactory.DEFAULT_MINUTES),
        hourHeightDp = prefs.getFloat(HOUR_HEIGHT, TimeGridMath.DEFAULT_HOUR_DP)
            .coerceIn(TimeGridMath.MIN_HOUR_DP, TimeGridMath.MAX_HOUR_DP)
    )

    private fun write(s: CalendarSettings) {
        prefs.edit()
            .putLong(DEFAULT_CALENDAR, s.defaultCalendarId ?: NONE)
            .putString(WEEK_START, s.weekStart.name)
            .putInt(DEFAULT_REMINDER, s.defaultReminderMinutes ?: -1)
            .putBoolean(WEEK_NUMBERS, s.showWeekNumbers)
            .putBoolean(DECLINED, s.showDeclined)
            .putString(VIEW, s.view.name)
            .putStringSet(HIDDEN, s.hiddenCalendarIds.map { it.toString() }.toSet())
            .putBoolean(BILLS, s.showBills)
            .putBoolean(ASKED_READ, s.askedRead)
            .putBoolean(ASKED_WRITE, s.askedWrite)
            .putBoolean(TRIPS, s.showTrips)
            .putBoolean(RENEWALS, s.showRenewals)
            .putString(DENSITY, s.density.name)
            .putString(CLOCK, s.clock.name)
            .putInt(DURATION, s.defaultDurationMinutes)
            .putFloat(HOUR_HEIGHT, s.hourHeightDp)
            .apply()
    }

    private companion object {
        const val FILE = "zyke_calendar"
        const val NONE = -1L
        const val DEFAULT_CALENDAR = "default_calendar"
        const val WEEK_START = "week_start"
        const val DEFAULT_REMINDER = "default_reminder"
        const val WEEK_NUMBERS = "week_numbers"
        const val DECLINED = "show_declined"
        const val VIEW = "view"
        const val HIDDEN = "hidden"
        const val BILLS = "bills"
        const val ASKED_READ = "asked_read"
        const val ASKED_WRITE = "asked_write"
        const val TRIPS = "trips"
        const val RENEWALS = "renewals"
        const val DENSITY = "density"
        const val CLOCK = "clock"
        const val DURATION = "duration"
        const val HOUR_HEIGHT = "hour_height"
    }
}
