package com.zyke.message.presentation.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.zyke.message.domain.calendar.CalendarGrid
import com.zyke.message.domain.calendar.CalendarPreferences
import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventDraftFactory
import com.zyke.message.domain.calendar.EventDrafts
import com.zyke.message.domain.calendar.EventLinks
import com.zyke.message.domain.calendar.EventSaveResult
import com.zyke.message.domain.calendar.EventScope
import com.zyke.message.domain.calendar.NoCalendarPreferences
import com.zyke.message.domain.calendar.NoCalendarRepository
import com.zyke.message.domain.calendar.NoPlanAheadSource
import com.zyke.message.domain.calendar.NoTripsPlanSource
import com.zyke.message.domain.calendar.TripsPlanSource
import com.zyke.message.domain.calendar.PlanAheadSource
import com.zyke.message.domain.calendar.PlanOverlay
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.calendar.CalendarContract.Effect
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Zyke Calendar's one screen model: the permission state, the calendars, the events of what is on screen (read again when the provider
 * changes), the views, the layers, the event page, the form and the deletes. It holds no Android type: the phone's calendars arrive as a
 * [CalendarRepository], the settings as [CalendarPreferences] and the money layer as a [PlanAheadSource].
 */
class CalendarViewModel(
    private val calendar: CalendarRepository = NoCalendarRepository,
    private val prefs: CalendarPreferences = NoCalendarPreferences,
    private val planAhead: PlanAheadSource = NoPlanAheadSource,
    hideAmounts: Flow<Boolean> = flowOf(false),
    private val findContact: suspend (String) -> SuiteLink.Contact? = { null },
    private val demo: Boolean = false,
    private val clock: () -> Instant = { Instant.now() },
    private val zoneOf: () -> ZoneId = { ZoneId.systemDefault() },
    private val tripsPlan: TripsPlanSource = NoTripsPlanSource
) : MviViewModel<State, Intent, Effect>(initial(prefs, demo, clock, zoneOf)) {
    private var eventsJob: Job? = null
    private var overlayJob: Job? = null
    private var searchJob: Job? = null
    private var loadedRange: com.zyke.message.domain.calendar.DayRange? = null
    private var overlayKey: Triple<com.zyke.message.domain.calendar.DayRange, Boolean, Boolean>? = null
    private var pendingWrite: (() -> Unit)? = null
    private var pendingLink: SuiteLink? = null
    private var tripsJob: Job? = null
    private var tripsKey: com.zyke.message.domain.calendar.DayRange? = null
    private val actions = CalendarEventActions(
        calendar, viewModelScope, { currentState() }, { change -> reduce { change(this) } }, { effect -> emitEffect(effect) },
        { action -> requireWrite(action) }, clock
    )

    init {
        viewModelScope.launch {
            prefs.settings.collect { settings ->
                reduce { CalendarContract.rebuilt(copy(settings = settings)) }
                reload()
                loadOverlay()
                loadTrips()
            }
        }
        viewModelScope.launch {
            hideAmounts.collect { hidden ->
                reduce { copy(hideAmounts = hidden) }
                loadOverlay(force = true)
            }
        }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.PermissionsChecked, Intent.ReadAllowed, Intent.WriteAllowed, Intent.ClosedWriteExplain, Intent.AppSettingsTapped ->
                permissions(intent)
            is Intent.ViewChosen, Intent.PagedForward, Intent.PagedBack, Intent.TodayTapped, is Intent.DayTapped,
            Intent.AgendaReachedEnd, Intent.AgendaReachedStart, is Intent.Refreshed, is Intent.MonthSettled -> navigate(intent)
            is Intent.EventTapped, Intent.DetailClosed, Intent.EditTapped, is Intent.NewEventTapped, is Intent.NewEventAt,
            is Intent.NewEventRange,
            is Intent.Edit, Intent.SaveTapped, Intent.EditorClosed -> editing(intent)
            Intent.DeleteTapped, Intent.DeleteConfirmed, is Intent.DeleteScopeChosen, Intent.DeleteDismissed,
                Intent.UndoTapped -> deleting(intent)
            is Intent.CalendarToggled, Intent.BillsToggled, is Intent.DefaultCalendarChosen, is Intent.WeekStartChosen,
            is Intent.DefaultReminderChosen, is Intent.WeekNumbersToggled, is Intent.DeclinedToggled, Intent.TripsToggled,
            Intent.RenewalsToggled, is Intent.DensityChosen, is Intent.ClockChosen, is Intent.DefaultViewChosen,
            is Intent.DefaultDurationChosen, is Intent.HourHeightChanged -> choices(intent)
            is Intent.EventRescheduled, is Intent.RsvpChosen, is Intent.ReminderAddedToEvent, is Intent.ReminderRemovedFromEvent,
            Intent.JoinTapped, Intent.LocationCopied, Intent.ShareTapped, Intent.DuplicateTapped -> eventActions(intent)
            else -> other(intent)
        }
    }

    // Permissions

    private fun permissions(intent: Intent) {
        when (intent) {
            is Intent.PermissionsChecked -> permissionsChecked(intent)
            Intent.ReadAllowed -> {
                prefs.update { it.copy(askedRead = true) }
                emitEffect(Effect.RequestPermissions(listOf(SuitePermission.READ_CALENDAR)))
            }
            Intent.AppSettingsTapped -> emitEffect(Effect.OpenAppSettings)
            Intent.WriteAllowed -> {
                prefs.update { it.copy(askedWrite = true) }
                reduce { copy(sheet = null) }
                emitEffect(Effect.RequestPermissions(listOf(SuitePermission.WRITE_CALENDAR)))
            }
            else -> {
                pendingWrite = null
                reduce { copy(sheet = null) }
            }
        }
    }

    private fun permissionsChecked(intent: Intent.PermissionsChecked) {
        val wasGranted = currentState().granted
        reduce { copy(permission = intent.read, writePermission = intent.write, permissionChecked = true) }
        if (intent.read == PermissionState.GRANTED && !wasGranted) {
            viewModelScope.launch { loadCalendars() }
            reload()
            loadOverlay()
            pendingLink?.let { link -> pendingLink = null; openLink(link) }
        }
        val pending = pendingWrite
        if (pending != null && intent.write == PermissionState.GRANTED) {
            pendingWrite = null
            pending()
        } else if (pending != null && intent.write == PermissionState.PERMANENTLY_DENIED) {
            pendingWrite = null
        }
    }

    private fun requireWrite(action: () -> Unit) {
        when (currentState().writePermission) {
            PermissionState.GRANTED -> action()
            PermissionState.PERMANENTLY_DENIED -> {
                emitEffect(Effect.Say("Allow Calendar in the phone's settings to save changes"))
                emitEffect(Effect.OpenAppSettings)
            }
            else -> {
                pendingWrite = action
                reduce { copy(sheet = Sheet.WriteExplain) }
            }
        }
    }

    // Loading

    private suspend fun loadCalendars() {
        val calendars = calendar.calendars()
        reduce { copy(calendars = calendars) }
    }

    /** Reads the events of what is on screen, and again whenever the provider says something changed. */
    private fun reload() {
        val state = currentState()
        reduce { CalendarContract.rebuilt(this) }
        if (!state.granted) return
        val range = state.range
        if (range == loadedRange && eventsJob?.isActive == true) return
        loadedRange = range
        eventsJob?.cancel()
        eventsJob = viewModelScope.launch {
            val from = range.startMillis(state.zone) - DAY_MS
            val to = range.endMillis(state.zone) + DAY_MS
            calendar.observeEvents(from, to).collect { list -> reduce { CalendarContract.rebuilt(copy(rawEvents = list,
                loading = false)) } }
        }
    }

    private fun loadOverlay(force: Boolean = false) {
        val state = currentState()
        if (!state.settings.showBills) {
            overlayJob?.cancel()
            overlayKey = null
            if (state.overlay.isNotEmpty()) reduce { copy(overlay = emptyList()) }
            return
        }
        val key = Triple(state.range, true, state.hideAmounts)
        if (!force && key == overlayKey) return
        overlayKey = key
        overlayJob?.cancel()
        overlayJob = viewModelScope.launch {
            val entries = runCatching { planAhead.entries(state.range.start, state.range.endExclusive) }.getOrDefault(emptyList())
            val items = PlanOverlay.items(entries, state.hideAmounts)
            reduce { copy(overlay = items) }
        }
    }

    // Moving around

    private fun navigate(intent: Intent) {
        when (intent) {
            is Intent.ViewChosen -> {
                prefs.update { it.copy(view = intent.view) }
                reduce { copy(view = intent.view, anchor = selected) }
            }
            Intent.PagedForward, Intent.PagedBack -> reduce {
                val next = CalendarGrid.step(view, anchor, forward = intent == Intent.PagedForward)
                copy(anchor = next, selected = next)
            }
            Intent.TodayTapped -> reduce { copy(anchor = today, selected = today) }
            is Intent.MonthSettled -> reduce {
                if (YearMonth.from(anchor) == intent.month) this
                else {
                    val day = selected.dayOfMonth.coerceAtMost(intent.month.lengthOfMonth())
                    copy(anchor = intent.month.atDay(day), selected = intent.month.atDay(day))
                }
            }
            is Intent.DayTapped -> reduce {
                val sameMonth = YearMonth.from(intent.date) == YearMonth.from(anchor)
                copy(selected = intent.date, anchor = if (view == ViewMode.MONTH && !sameMonth) intent.date else anchor)
            }
            Intent.AgendaReachedEnd -> reduce { copy(agendaDays = agendaDays + CalendarGrid.AGENDA_CHUNK_DAYS) }
            Intent.AgendaReachedStart -> reduce { copy(agendaPast = agendaPast + CalendarGrid.AGENDA_CHUNK_DAYS) }
            is Intent.Refreshed -> reduce { copy(today = intent.today, zone = zoneOf()) }
            else -> Unit
        }
        reload()
        loadOverlay()
        loadTrips()
    }

    private fun eventActions(intent: Intent) {
        when (intent) {
            is Intent.EventRescheduled -> actions.reschedule(intent.event, intent.startMillis, intent.endMillis)
            is Intent.RsvpChosen -> actions.answer(intent.status)
            is Intent.ReminderAddedToEvent -> actions.reminder(intent.minutes, add = true)
            is Intent.ReminderRemovedFromEvent -> actions.reminder(intent.minutes, add = false)
            Intent.JoinTapped -> actions.join()
            Intent.LocationCopied -> actions.copyLocation()
            Intent.ShareTapped -> actions.share()
            else -> actions.duplicate()
        }
    }

    private fun loadTrips() {
        val state = currentState()
        if (!state.settings.showTrips) {
            tripsJob?.cancel()
            tripsKey = null
            if (state.trips.isNotEmpty()) reduce { copy(trips = emptyList()) }
            return
        }
        val range = state.range
        if (range == tripsKey) return
        tripsKey = range
        tripsJob?.cancel()
        tripsJob = viewModelScope.launch {
            val found = runCatching { tripsPlan.trips(range.start, range.endExclusive) }.getOrDefault(emptyList())
            reduce { copy(trips = found) }
        }
    }

    // Opening, editing and saving

    private fun editing(intent: Intent) {
        when (intent) {
            is Intent.EventTapped -> openDetail(intent.event)
            Intent.DetailClosed -> reduce { copy(detail = null) }
            Intent.EditTapped -> reduce { copy(editor = detail?.let { CalendarSteps.editForm(it, zone) } ?: editor) }
            is Intent.NewEventTapped -> reduce { copy(editor = CalendarSteps.newForm(this, intent.day, LocalDateTime.ofInstant(clock(),
                zone))) }
            is Intent.NewEventAt -> reduce {
                val now = LocalDateTime.ofInstant(clock(), zone)
                val form = CalendarSteps.newForm(this, intent.day, now)
                copy(editor = EditorReducer.reduce(form, EditorIntent.StartTimeChanged(intent.time), today, now))
            }
            is Intent.NewEventRange -> reduce {
                val now = LocalDateTime.ofInstant(clock(), zone)
                copy(editor = CalendarSteps.rangeForm(CalendarSteps.newForm(this, intent.day, now), intent.day, intent.startMinute, intent.endMinute))
            }
            is Intent.Edit -> reduce {
                val form = editor ?: return@reduce this
                copy(editor = EditorReducer.reduce(form, intent.change, today, LocalDateTime.ofInstant(clock(), zone)))
            }
            Intent.SaveTapped -> save()
            else -> reduce { copy(editor = null) }
        }
    }

    private fun openDetail(event: DeviceEvent) {
        reduce { copy(detail = CalendarSteps.detail(event, series = null, calendar = calendarOf(event))) }
        viewModelScope.launch {
            val full = calendar.get(event.id)
            reduce {
                val open = detail
                if (open == null || open.event.id != event.id) this
                else if (full == null) copy(detail = open.copy(loaded = true))
                else copy(detail = CalendarSteps.detail(CalendarSteps.withDetails(event, full), full, calendarOf(event)))
            }
        }
    }

    private fun save() {
        val state = currentState()
        val form = state.editor ?: return
        if (form.saving) return
        val draft = form.toDraft()
        val problem = EventDrafts.problem(draft, state.writable)
        if (problem != null) {
            reduce { copy(editor = form.copy(problem = problem)) }
            return
        }
        requireWrite {
            reduce { copy(editor = editor?.copy(saving = true)) }
            viewModelScope.launch {
                val result = if (draft.id == null) calendar.create(draft) else calendar.update(draft)
                when (result) {
                    is EventSaveResult.Saved -> {
                        reduce { copy(editor = null, detail = null) }
                        emitEffect(Effect.Say("Saved"))
                    }
                    is EventSaveResult.Invalid -> reduce { copy(editor = editor?.copy(saving = false, problem = result.problem)) }
                    EventSaveResult.Failed -> reduce { copy(editor = editor?.copy(saving = false, failed = true)) }
                }
            }
        }
    }

    // Deleting

    private fun deleting(intent: Intent) {
        when (intent) {
            Intent.DeleteTapped -> reduce {
                val open = detail ?: return@reduce this
                copy(detail = if (open.event.repeats) open.copy(askScope = true) else open.copy(askDelete = true))
            }
            Intent.DeleteConfirmed -> delete(null)
            is Intent.DeleteScopeChosen -> delete(intent.scope)
            Intent.DeleteDismissed -> reduce { copy(detail = detail?.copy(askDelete = false, askScope = false)) }
            else -> undoDelete()
        }
    }

    /** [scope] null is a single event (with an Undo); otherwise the choice for a series. */
    private fun delete(scope: EventScope?) {
        val open = currentState().detail ?: return
        reduce { copy(detail = open.copy(askDelete = false, askScope = false)) }
        requireWrite {
            viewModelScope.launch {
                val done = if (scope == null) calendar.delete(open.event.id) else calendar.delete(open.event.id, scope,
                    open.event.startMillis)
                if (!done) {
                    emitEffect(Effect.Say("Could not delete the event"))
                } else {
                    reduce { copy(detail = null) }
                    if (scope == null) {
                        actions.deleted(open.series ?: open.event)
                        emitEffect(Effect.ShowUndo("Deleted ${open.event.title.ifBlank { "event" }}"))
                    } else {
                        emitEffect(Effect.Say(if (scope == EventScope.ALL) "Deleted all events" else "Deleted"))
                    }
                }
            }
        }
    }

    private fun undoDelete() = actions.undoLast()

    // Settings and layers

    private fun choices(intent: Intent) = prefs.update { CalendarSteps.choose(it, intent) }

    // Sheets, search, links

    private fun other(intent: Intent) {
        when (intent) {
            is Intent.SheetOpened -> reduce { copy(sheet = intent.sheet) }
            is Intent.TripTapped -> reduce { copy(sheet = Sheet.Trip(intent.item)) }
            Intent.SheetClosed -> reduce { copy(sheet = null, search = CalendarContract.SearchState()) }
            is Intent.SearchChanged -> search(intent.query)
            is Intent.PlanItemAdded -> {
                reduce { copy(sheet = null) }
                openLink(PlanOverlay.addToCalendar(intent.item, currentState().zone))
            }
            is Intent.LinkReceived -> {
                val link = intent.link
                if (link != null && currentState().granted) openLink(link)
                if (link != null && !currentState().granted) pendingLink = link
            }
            else -> actions(intent)
        }
    }

    private fun actions(intent: Intent) {
        val detail = currentState().detail
        when (intent) {
            is Intent.NumberCalled -> EventLinks.callLink(intent.number)?.let { emitEffect(Effect.Open(it)) }
            is Intent.NumberWhatsApped -> EventLinks.whatsAppLink(intent.number, null)?.let { emitEffect(Effect.Open(it)) }
            Intent.ContactOpened -> detail?.let { open ->
                viewModelScope.launch {
                    val link = findContact(open.birthdayName)
                    emitEffect(if (link != null) Effect.Open(link) else Effect.OpenApp(SuiteApps.CONTACTS))
                }
            }
            Intent.MapOpened -> EventLinks.mapQuery(detail?.event?.location)?.let { emitEffect(Effect.OpenMap(it)) }
            Intent.AddAccountTapped -> emitEffect(Effect.OpenAccountSettings)
            else -> emitEffect(Effect.OpenApp(SuiteApps.MESSAGES))
        }
    }

    private fun search(query: String) {
        reduce { copy(search = search.copy(query = query, searching = query.trim().length >= MIN_QUERY,
            results = if (query.isBlank()) emptyList() else search.results)) }
        searchJob?.cancel()
        if (query.trim().length < MIN_QUERY) return
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val state = currentState()
            val from = state.today.minusDays(SEARCH_BACK_DAYS).atStartOfDay(state.zone).toInstant().toEpochMilli()
            val to = state.today.plusDays(SEARCH_FORWARD_DAYS).atStartOfDay(state.zone).toInstant().toEpochMilli()
            val found = calendar.search(query.trim(), from, to).sortedBy { it.startMillis }
            reduce { copy(search = search.copy(results = found, searching = false)) }
        }
    }

    private fun openLink(link: SuiteLink) {
        when (link) {
            is SuiteLink.Event -> viewModelScope.launch {
                if (currentState().calendars.isEmpty()) loadCalendars()
                calendar.get(link.id)?.let { openDetail(it) } ?: emitEffect(Effect.Say("That event is no longer on this phone"))
            }
            is SuiteLink.NewEvent -> viewModelScope.launch {
                if (currentState().calendars.isEmpty()) loadCalendars()
                reduce { copy(editor = CalendarSteps.linkForm(this, link, LocalDateTime.ofInstant(clock(), zone))) }
            }
            is SuiteLink.Day -> {
                prefs.update { it.copy(view = ViewMode.DAY) }
                reduce { copy(view = ViewMode.DAY, anchor = link.date, selected = link.date) }
                reload()
            }
            else -> Unit
        }
    }

    class Factory(
        private val calendar: CalendarRepository,
        private val prefs: CalendarPreferences,
        private val planAhead: PlanAheadSource,
        private val hideAmounts: Flow<Boolean>,
        private val findContact: suspend (String) -> SuiteLink.Contact?,
        private val demo: Boolean,
        private val tripsPlan: TripsPlanSource = NoTripsPlanSource
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CalendarViewModel(calendar, prefs, planAhead, hideAmounts, findContact, demo, tripsPlan = tripsPlan) as T
    }

    private companion object {
        const val DAY_MS = 86_400_000L
        const val MIN_QUERY = 2
        const val SEARCH_DEBOUNCE_MS = 250L
        const val SEARCH_BACK_DAYS = 366L
        const val SEARCH_FORWARD_DAYS = 732L

        fun initial(prefs: CalendarPreferences, demo: Boolean, clock: () -> Instant, zoneOf: () -> ZoneId): State {
            val zone = zoneOf()
            val today = LocalDate.ofInstant(clock(), zone)
            val settings = prefs.settings.value
            return State(today = today, zone = zone, demo = demo, settings = settings, view = settings.view)
        }
    }
}
