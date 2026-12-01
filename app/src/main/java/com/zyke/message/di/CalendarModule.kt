package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.calendar.CalendarContractRepository
import com.zyke.message.data.calendar.CalendarPreferencesAdapter
import com.zyke.message.domain.calendar.CalendarPreferences
import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.DemoCalendarRepository
import com.zyke.message.domain.calendar.MessagesPlanAhead
import com.zyke.message.domain.calendar.PlanAheadSnapshot
import com.zyke.message.domain.calendar.PlanAheadSource
import kotlinx.coroutines.flow.first

/** Zyke Calendar: the phone's calendars and events, its own settings, and the money layer read from Zyke Message's plan ahead. */
interface CalendarParts {
    /** The phone's calendar provider (READ_CALENDAR, WRITE_CALENDAR); made-up in-memory calendars in Demo mode, which never reads the real one. */
    val deviceCalendar: CalendarRepository

    /** What the person chose in Zyke Calendar (default calendar, week start, ...); in memory only in Demo mode. */
    val calendarPreferences: CalendarPreferences

    /** The "Bills and payments" layer: bills due, auto-debits and regular payments of Zyke Message, read only. */
    val planAhead: PlanAheadSource
}

/** [inbox], [settings] and [money] are asked for only when the money layer is first read. */
internal class CalendarModule(
    private val context: Context,
    private val demo: Boolean,
    private val inbox: () -> InboxParts,
    private val settings: () -> SettingsParts,
    private val money: () -> MoneyParts
) : CalendarParts {
    override val deviceCalendar: CalendarRepository by lazy { if (demo) DemoCalendarRepository() else CalendarContractRepository(context) }

    override val calendarPreferences: CalendarPreferences by lazy { CalendarPreferencesAdapter(context) }

    override val planAhead: PlanAheadSource by lazy {
        MessagesPlanAhead(snapshot = {
            PlanAheadSnapshot(
                messages = inbox().observeMessages().first(),
                reminders = settings().reminders.reminders.value,
                events = settings().calendarEvents.events.value,
                goals = money().goals.goals.value,
                plan = money().moneyPlan.plan.value,
                holdings = money().investments.state.value.holdings
            )
        })
    }
}
