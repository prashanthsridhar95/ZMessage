package com.zyke.message.presentation.calendar

import com.zyke.message.domain.calendar.CalendarFilter
import com.zyke.message.domain.calendar.CalendarGrid
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.CalendarSettings
import com.zyke.message.domain.calendar.DayIndex
import com.zyke.message.domain.calendar.DayRange
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.domain.calendar.WeekStartChoice
import com.zyke.message.domain.calendar.EventScope
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuitePermission
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The calendar screens: what they show ([State]), what the person does ([Intent]) and what must happen once ([Effect]). */
object CalendarContract {
    /** A phone number found in an event and what can be done with it. */
    data class NumberAction(val number: String, val canCall: Boolean, val canWhatsApp: Boolean)

    /** The event page: the occurrence, what the provider says about the whole event, and what its words offer. */
    data class Detail(
        val event: DeviceEvent,
        /** The whole event as the provider holds it (a series' first occurrence), to edit it; null until read. */
        val series: DeviceEvent? = null,
        val calendar: CalendarInfo? = null,
        val numbers: List<NumberAction> = emptyList(),
        val birthday: Boolean = false,
        val birthdayName: String = "",
        val loaded: Boolean = false,
        val askDelete: Boolean = false,
        val askScope: Boolean = false
    )

    /** What the person typed in search and what was found. */
    data class SearchState(val query: String = "", val results: List<DeviceEvent> = emptyList(), val searching: Boolean = false)

    /** A sheet or small page open over the views. */
    sealed interface Sheet {
        data object Calendars : Sheet
        data object Settings : Sheet
        data object Search : Sheet
        data object WriteExplain : Sheet
        data class Plan(val item: OverlayItem) : Sheet
    }

    data class State(
        val today: LocalDate,
        val zone: ZoneId = ZoneId.systemDefault(),
        val demo: Boolean = false,
        /** Reading the calendars: until it is granted the views show the explanation page. */
        val permission: PermissionState = PermissionState.DENIED,
        val permissionChecked: Boolean = false,
        val writePermission: PermissionState = PermissionState.DENIED,
        val settings: CalendarSettings = CalendarSettings(),
        val hideAmounts: Boolean = false,
        val calendars: List<CalendarInfo> = emptyList(),
        val view: ViewMode = ViewMode.MONTH,
        val anchor: LocalDate = today,
        val selected: LocalDate = today,
        val agendaDays: Int = CalendarGrid.AGENDA_CHUNK_DAYS,
        val rawEvents: List<DeviceEvent> = emptyList(),
        val loading: Boolean = true,
        val overlay: List<OverlayItem> = emptyList(),
        val sheet: Sheet? = null,
        val detail: Detail? = null,
        val editor: EditorState? = null,
        val search: SearchState = SearchState(),
        /** [rawEvents] without the hidden calendars and the declined ones, and by day: made by [rebuilt] whenever one of its inputs changes. */
        val events: List<DeviceEvent> = emptyList(),
        val byDay: Map<LocalDate, List<DeviceEvent>> = emptyMap()
    ) {
        val firstDay: DayOfWeek get() = settings.weekStart.resolve()
        val range: DayRange get() = CalendarGrid.range(view, anchor, firstDay, agendaDays)
        val granted: Boolean get() = permission == PermissionState.GRANTED
        val writable: List<CalendarInfo> get() = calendars.filter { it.writable }
        val overlayByDay: Map<LocalDate, List<OverlayItem>>
            get() = if (settings.showBills) overlay.groupBy { it.date } else emptyMap()
        fun colorOf(event: DeviceEvent): Int =
            event.colorArgb ?: calendars.firstOrNull { it.id == event.calendarId }?.colorArgb ?: FALLBACK_COLOR
        fun calendarOf(event: DeviceEvent): CalendarInfo? = calendars.firstOrNull { it.id == event.calendarId }
    }

    sealed interface Intent {
        data class PermissionsChecked(val read: PermissionState, val write: PermissionState) : Intent
        data object ReadAllowed : Intent
        data object AppSettingsTapped : Intent
        data object WriteAllowed : Intent
        data object ClosedWriteExplain : Intent

        data class ViewChosen(val view: ViewMode) : Intent
        data object PagedForward : Intent
        data object PagedBack : Intent
        data object TodayTapped : Intent
        data class DayTapped(val date: LocalDate) : Intent
        data object AgendaReachedEnd : Intent
        data class Refreshed(val today: LocalDate) : Intent

        data class EventTapped(val event: DeviceEvent) : Intent
        data object DetailClosed : Intent
        data object EditTapped : Intent
        data class NewEventTapped(val day: LocalDate) : Intent

        /** A long press on a free slot of the week or day grid: a new event starting at [time] on [day]. */
        data class NewEventAt(val day: LocalDate, val time: LocalTime) : Intent
        data class Edit(val change: EditorIntent) : Intent
        data object SaveTapped : Intent
        data object EditorClosed : Intent
        data object DeleteTapped : Intent
        data object DeleteConfirmed : Intent
        data class DeleteScopeChosen(val scope: EventScope) : Intent
        data object DeleteDismissed : Intent
        data object UndoTapped : Intent

        data class CalendarToggled(val id: Long) : Intent
        data object BillsToggled : Intent
        data class DefaultCalendarChosen(val id: Long?) : Intent
        data class WeekStartChosen(val choice: WeekStartChoice) : Intent
        data class DefaultReminderChosen(val minutes: Int?) : Intent
        data class WeekNumbersToggled(val on: Boolean) : Intent
        data class DeclinedToggled(val on: Boolean) : Intent

        data class SheetOpened(val sheet: Sheet) : Intent
        data object SheetClosed : Intent
        data class SearchChanged(val query: String) : Intent
        data class PlanItemAdded(val item: OverlayItem) : Intent

        data class LinkReceived(val link: SuiteLink?) : Intent
        data class NumberCalled(val number: String) : Intent
        data class NumberWhatsApped(val number: String) : Intent
        data object ContactOpened : Intent
        data object MapOpened : Intent
        data object AddAccountTapped : Intent
        data object MessageAppOpened : Intent
    }

    sealed interface Effect {
        data class RequestPermissions(val permissions: List<SuitePermission>) : Effect
        data object OpenAppSettings : Effect
        data class Say(val message: String) : Effect
        data class ShowUndo(val message: String) : Effect
        data class Open(val link: SuiteLink) : Effect
        data class OpenApp(val app: SuiteApps) : Effect
        data class OpenMap(val query: String) : Effect
        data object OpenAccountSettings : Effect
    }

    /** [state] with the visible events and the days they fall on worked out again. Pure, so it is tested without a screen. */
    fun rebuilt(state: State): State {
        val visible = CalendarFilter.visible(state.rawEvents, state.settings.hiddenCalendarIds, state.settings.showDeclined)
        return state.copy(events = visible, byDay = DayIndex.build(visible, state.range, state.zone))
    }

    const val FALLBACK_COLOR = 0xFF4285F4.toInt()
}
