package com.zyke.message.presentation.calendar

import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.CalendarSettings
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventDraftFactory
import com.zyke.message.domain.calendar.EventDrafts
import com.zyke.message.domain.calendar.Conferencing
import com.zyke.message.domain.calendar.EventLinks
import com.zyke.message.domain.calendar.TimeGridMath
import com.zyke.message.domain.suite.SuiteLink
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The pure steps of [CalendarViewModel]: what the event page holds, which form a tap opens, and how a settings choice changes the settings. */
object CalendarSteps {
    /** The event page for [event]; [series] is the whole event once the provider has been asked for it. */
    fun detail(event: DeviceEvent, series: DeviceEvent?, calendar: CalendarInfo?): CalendarContract.Detail {
        val numbers = EventLinks.phoneNumbers(event.title, event.description, event.location).map { number ->
            CalendarContract.NumberAction(number, EventLinks.callLink(number) != null, EventLinks.whatsAppLink(number, null) != null)
        }
        val birthday = EventLinks.isBirthday(event, calendar?.name)
        return CalendarContract.Detail(
            event = event, series = series, calendar = calendar, numbers = numbers, birthday = birthday,
            birthdayName = if (birthday) EventLinks.birthdayName(event.title) else "", loaded = series != null,
            conference = Conferencing.find(event.location, event.description),
            selfEmail = calendar?.accountName?.takeIf { it.contains('@') }
        )
    }

    /** The occurrence [event] with what only the event row knows (reminders, guests, the repeat rule). */
    fun withDetails(event: DeviceEvent, full: DeviceEvent): DeviceEvent = event.copy(
        reminders = full.reminders, attendees = full.attendees, location = full.location ?: event.location,
        description = full.description ?: event.description, repeatRule = full.repeatRule ?: event.repeatRule
    )

    /** The form to change the event of [open]: the whole event, not just the occurrence that was tapped. */
    fun editForm(open: CalendarContract.Detail, zone: ZoneId): EditorState {
        val source = open.series ?: open.event
        return EditorState.from(EventDraftFactory.fromEvent(source), zone, open.event.startMillis, source.repeats)
    }

    /** A blank form for [day] in the default calendar. */
    fun newForm(state: CalendarContract.State, day: LocalDate, now: LocalDateTime): EditorState {
        val draft = EventDraftFactory.blank(day, now, state.zone, defaultCalendar(state), state.settings)
        return EditorState.from(draft, state.zone)
    }

    /** [form] set to the block the person dragged out on [day]: [startMinute] to [endMinute] after midnight. */
    fun rangeForm(form: EditorState, day: LocalDate, startMinute: Int, endMinute: Int): EditorState {
        val start = LocalTime.of(startMinute / MINUTES_PER_HOUR, startMinute % MINUTES_PER_HOUR)
        val end = if (endMinute >= TimeGridMath.MINUTES_PER_DAY) LocalTime.of(LAST_HOUR, LAST_MINUTE)
        else LocalTime.of(endMinute / MINUTES_PER_HOUR, endMinute % MINUTES_PER_HOUR)
        return form.copy(allDay = false, startDate = day, startTime = start, endDate = day, endTime = end, dirty = true)
    }

    private const val MINUTES_PER_HOUR = 60
    private const val LAST_HOUR = 23
    private const val LAST_MINUTE = 59

    /** A form filled from a link another app (or a bill's "Add to calendar") sent. */
    fun linkForm(state: CalendarContract.State, link: SuiteLink.NewEvent, now: LocalDateTime): EditorState =
        EditorState.from(EventDraftFactory.fromLink(link, now, state.zone, defaultCalendar(state), state.settings), state.zone)

    private fun defaultCalendar(state: CalendarContract.State): Long =
        EventDrafts.defaultCalendar(state.calendars, state.settings.defaultCalendarId)?.id ?: EditorState.NO_CALENDAR

    /** [settings] after [intent], when it is a settings choice. */
    fun choose(settings: CalendarSettings, intent: CalendarContract.Intent): CalendarSettings = when (intent) {
        is CalendarContract.Intent.CalendarToggled -> {
            val hidden = settings.hiddenCalendarIds
            settings.copy(hiddenCalendarIds = if (intent.id in hidden) hidden - intent.id else hidden + intent.id)
        }
        CalendarContract.Intent.BillsToggled -> settings.copy(showBills = !settings.showBills)
        CalendarContract.Intent.TripsToggled -> settings.copy(showTrips = !settings.showTrips)
        CalendarContract.Intent.RenewalsToggled -> settings.copy(showRenewals = !settings.showRenewals)
        is CalendarContract.Intent.DensityChosen -> settings.copy(density = intent.density)
        is CalendarContract.Intent.ClockChosen -> settings.copy(clock = intent.clock)
        is CalendarContract.Intent.DefaultViewChosen -> settings.copy(view = intent.view)
        is CalendarContract.Intent.DefaultDurationChosen -> settings.copy(defaultDurationMinutes = intent.minutes)
        is CalendarContract.Intent.HourHeightChanged ->
            settings.copy(hourHeightDp = intent.dp.coerceIn(TimeGridMath.MIN_HOUR_DP, TimeGridMath.MAX_HOUR_DP))
        is CalendarContract.Intent.DefaultCalendarChosen -> settings.copy(defaultCalendarId = intent.id)
        is CalendarContract.Intent.WeekStartChosen -> settings.copy(weekStart = intent.choice)
        is CalendarContract.Intent.DefaultReminderChosen -> settings.copy(defaultReminderMinutes = intent.minutes)
        is CalendarContract.Intent.WeekNumbersToggled -> settings.copy(showWeekNumbers = intent.on)
        is CalendarContract.Intent.DeclinedToggled -> settings.copy(showDeclined = intent.on)
        else -> settings
    }
}
