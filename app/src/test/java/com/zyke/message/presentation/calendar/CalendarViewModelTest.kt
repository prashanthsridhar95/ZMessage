package com.zyke.message.presentation.calendar

import com.zyke.message.domain.calendar.CalendarEntry
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.CalendarKind
import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventDraft
import com.zyke.message.domain.calendar.EventSaveResult
import com.zyke.message.domain.calendar.EventScope
import com.zyke.message.domain.calendar.InMemoryCalendarPreferences
import com.zyke.message.domain.calendar.PlanAheadSource
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.calendar.CalendarContract.Effect
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val personal = CalendarInfo(1, "Personal", "me@gmail.com", CalendarInfo.GOOGLE_TYPE, 0xFF4285F4.toInt(), writable = true, primary = true)
    private val holidays = CalendarInfo(2, "Holidays", "Subscribed", "subscribed", 0xFFDB4437.toInt(), writable = false)

    private fun at(day: Int, hour: Int) = LocalDate.of(2026, 12, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private class FakeCalendar(var calendars: List<CalendarInfo>, initial: List<DeviceEvent>) : CalendarRepository {
        val events = MutableStateFlow(initial)
        val created = mutableListOf<EventDraft>()
        val deleted = mutableListOf<Triple<Long, EventScope, Long>>()
        override suspend fun calendars() = calendars
        override fun observeEvents(fromMillis: Long, toMillis: Long): Flow<List<DeviceEvent>> =
            events.map { list -> list.filter { it.endMillis >= fromMillis && it.startMillis < toMillis } }
        override suspend fun events(fromMillis: Long, toMillis: Long) = events.value
        override suspend fun get(id: Long) = events.value.firstOrNull { it.id == id }
        override suspend fun create(draft: EventDraft): EventSaveResult { created += draft; return EventSaveResult.Saved(100L + created.size) }
        override suspend fun update(draft: EventDraft): EventSaveResult = EventSaveResult.Saved(draft.id ?: 0)
        override suspend fun delete(id: Long): Boolean { deleted += Triple(id, EventScope.ALL, 0L); events.value = events.value.filter { it.id != id }; return true }
        override suspend fun delete(id: Long, scope: EventScope, instanceStartMillis: Long): Boolean {
            deleted += Triple(id, scope, instanceStartMillis); return true
        }
        override suspend fun setVisible(calendarId: Long, visible: Boolean) = true
        override suspend fun search(query: String, fromMillis: Long, toMillis: Long) = events.value.filter { it.title.contains(query, ignoreCase = true) }
    }

    private class FakePlan(val entries: List<CalendarEntry>) : PlanAheadSource {
        override suspend fun entries(from: LocalDate, toExclusive: LocalDate) = entries.filter { it.date >= from && it.date < toExclusive }
    }

    private lateinit var calendar: FakeCalendar
    private val prefs = InMemoryCalendarPreferences()
    private val hide = MutableStateFlow(false)
    private var plan: PlanAheadSource = FakePlan(emptyList())

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        calendar = FakeCalendar(
            listOf(personal, holidays),
            listOf(
                DeviceEvent(10, 1, "Lunch with Asha", at(9, 13), at(9, 14), zone = "UTC", location = "Cafe Zoe", description = "Call +91 98765 43210"),
                DeviceEvent(11, 2, "Holiday", at(25, 0), at(25, 0) + 86_400_000L, allDay = true, zone = "UTC"),
                DeviceEvent(12, 1, "Weekly sync", at(2, 10), at(2, 11), zone = "UTC", repeatRule = "FREQ=WEEKLY;BYDAY=WE")
            )
        )
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(demo: Boolean = false) = CalendarViewModel(calendar, prefs, plan, hide, { SuiteLink.Contact(com.zyke.message.domain.suite.ContactRef.Id(7)) }, demo, { now }, { zone })

    private fun TestScope.opened(): CalendarViewModel {
        val model = vm()
        model.onIntent(Intent.PermissionsChecked(PermissionState.GRANTED, PermissionState.GRANTED))
        advanceUntilIdle()
        return model
    }

    @Test fun withoutThePermissionNothingIsReadAndTheExplanationIsShown() = runTest {
        val model = vm()
        model.onIntent(Intent.PermissionsChecked(PermissionState.DENIED, PermissionState.DENIED))
        advanceUntilIdle()
        assertFalse(model.state.value.granted)
        assertTrue(model.state.value.permissionChecked)
        assertTrue(model.state.value.rawEvents.isEmpty())
    }

    @Test fun readAccessLoadsTheCalendarsAndTheEventsOfTheVisibleMonth() = runTest {
        val model = opened()
        val state = model.state.value
        assertEquals(2, state.calendars.size)
        assertEquals(3, state.events.size)
        assertEquals(listOf("Lunch with Asha"), state.byDay.getValue(LocalDate.of(2026, 12, 9)).map { it.title })
        assertEquals(LocalDate.of(2026, 12, 1), state.today)
    }

    @Test fun allowingReadMarksItAskedAndAsksTheSystem() = runTest {
        val model = vm()
        model.onIntent(Intent.ReadAllowed)
        advanceUntilIdle()
        assertTrue(prefs.settings.value.askedRead)
        assertEquals(Effect.RequestPermissions(listOf(SuitePermission.READ_CALENDAR)), model.effects.first())
    }

    @Test fun pagingMovesTheMonthAndTodayComesBack() = runTest {
        val model = opened()
        model.onIntent(Intent.PagedForward)
        advanceUntilIdle()
        assertEquals(LocalDate.of(2027, 1, 1), model.state.value.anchor)
        model.onIntent(Intent.ViewChosen(ViewMode.WEEK))
        model.onIntent(Intent.PagedBack)
        advanceUntilIdle()
        assertEquals(ViewMode.WEEK, prefs.settings.value.view)
        model.onIntent(Intent.TodayTapped)
        assertEquals(model.state.value.today, model.state.value.selected)
    }

    @Test fun hidingACalendarAndDeclinedEventsFilterWhatIsShown() = runTest {
        val model = opened()
        model.onIntent(Intent.CalendarToggled(2))
        advanceUntilIdle()
        assertEquals(setOf(2L), prefs.settings.value.hiddenCalendarIds)
        assertEquals(listOf(10L, 12L), model.state.value.events.map { it.id }.sorted())
        model.onIntent(Intent.CalendarToggled(2))
        advanceUntilIdle()
        assertEquals(3, model.state.value.events.size)
    }

    @Test fun anEventPageHasNumbersAndTheWholeEventOnceRead() = runTest {
        val model = opened()
        model.onIntent(Intent.EventTapped(calendar.events.value.first { it.id == 10L }))
        advanceUntilIdle()
        val detail = model.state.value.detail!!
        assertTrue(detail.loaded)
        assertEquals(listOf("+919876543210"), detail.numbers.map { it.number })
        assertEquals("Personal", detail.calendar?.name)
        assertFalse(detail.birthday)
    }

    @Test fun aNewEventIsSavedInTheDefaultCalendarWithTheDefaultReminder() = runTest {
        val model = opened()
        model.onIntent(Intent.NewEventTapped(LocalDate.of(2026, 12, 9)))
        advanceUntilIdle()
        val form = model.state.value.editor!!
        assertEquals(1L, form.calendarId)
        assertEquals(listOf(30), form.reminders)
        model.onIntent(Intent.SaveTapped)
        advanceUntilIdle()
        assertEquals("a title is needed", com.zyke.message.domain.calendar.EventDraftProblem.NO_TITLE, model.state.value.editor!!.problem)
        model.onIntent(Intent.Edit(EditorIntent.TitleChanged("Dentist")))
        model.onIntent(Intent.SaveTapped)
        advanceUntilIdle()
        assertEquals(listOf("Dentist"), calendar.created.map { it.title })
        assertNull(model.state.value.editor)
    }

    @Test fun savingWithoutWriteAccessExplainsFirstAndSavesOnceAllowed() = runTest {
        val model = vm()
        model.onIntent(Intent.PermissionsChecked(PermissionState.GRANTED, PermissionState.DENIED))
        advanceUntilIdle()
        model.onIntent(Intent.NewEventTapped(LocalDate.of(2026, 12, 9)))
        model.onIntent(Intent.Edit(EditorIntent.TitleChanged("Dentist")))
        model.onIntent(Intent.SaveTapped)
        advanceUntilIdle()
        assertEquals(Sheet.WriteExplain, model.state.value.sheet)
        assertTrue(calendar.created.isEmpty())
        model.onIntent(Intent.WriteAllowed)
        model.onIntent(Intent.PermissionsChecked(PermissionState.GRANTED, PermissionState.GRANTED))
        advanceUntilIdle()
        assertTrue(prefs.settings.value.askedWrite)
        assertEquals(listOf("Dentist"), calendar.created.map { it.title })
    }

    @Test fun deletingASimpleEventCanBeUndone() = runTest {
        val model = opened()
        model.onIntent(Intent.EventTapped(calendar.events.value.first { it.id == 10L }))
        advanceUntilIdle()
        model.onIntent(Intent.DeleteTapped)
        assertTrue(model.state.value.detail!!.askDelete)
        model.onIntent(Intent.DeleteConfirmed)
        advanceUntilIdle()
        assertNull(model.state.value.detail)
        assertEquals(listOf(10L), calendar.deleted.map { it.first })
        model.onIntent(Intent.UndoTapped)
        advanceUntilIdle()
        assertEquals(listOf("Lunch with Asha"), calendar.created.map { it.title })
        assertNull("the restored copy is a new event", calendar.created.single().id)
    }

    @Test fun aRepeatingEventAsksWhichOnesAndPassesTheChoiceAndTheOccurrence() = runTest {
        val model = opened()
        model.onIntent(Intent.EventTapped(calendar.events.value.first { it.id == 12L }))
        advanceUntilIdle()
        model.onIntent(Intent.DeleteTapped)
        assertTrue(model.state.value.detail!!.askScope)
        model.onIntent(Intent.DeleteScopeChosen(EventScope.FOLLOWING))
        advanceUntilIdle()
        assertEquals(listOf(Triple(12L, EventScope.FOLLOWING, at(2, 10))), calendar.deleted)
    }

    @Test fun searchFindsEventsAfterTwoLetters() = runTest {
        val model = opened()
        model.onIntent(Intent.SheetOpened(Sheet.Search))
        model.onIntent(Intent.SearchChanged("l"))
        advanceUntilIdle()
        assertTrue(model.state.value.search.results.isEmpty())
        model.onIntent(Intent.SearchChanged("lunch"))
        advanceUntilIdle()
        assertEquals(listOf(10L), model.state.value.search.results.map { it.id })
        model.onIntent(Intent.SheetClosed)
        assertEquals("", model.state.value.search.query)
    }

    @Test fun theBillsLayerIsOffUntilSwitchedOn_andHidesAmountsWhenAsked() = runTest {
        plan = FakePlan(listOf(CalendarEntry(CalendarKind.BILL, "HDFC card", "Bill due", LocalDate.of(2026, 12, 15), BigDecimal("12400"))))
        val model = opened()
        assertTrue(model.state.value.overlayByDay.isEmpty())
        model.onIntent(Intent.BillsToggled)
        advanceUntilIdle()
        val shown = model.state.value.overlayByDay.getValue(LocalDate.of(2026, 12, 15)).single()
        assertTrue("12,400" in shown.subtitle)
        hide.value = true
        advanceUntilIdle()
        assertFalse(model.state.value.overlayByDay.getValue(LocalDate.of(2026, 12, 15)).single().subtitle.any { it.isDigit() })
    }

    @Test fun aLinkWaitsForPermissionThenOpensTheEditorPrefilled() = runTest {
        val model = vm()
        model.onIntent(Intent.LinkReceived(SuiteLink.NewEvent(at(15, 9), "HDFC card bill due", "Added from Zyke Message")))
        advanceUntilIdle()
        assertNull(model.state.value.editor)
        model.onIntent(Intent.PermissionsChecked(PermissionState.GRANTED, PermissionState.GRANTED))
        advanceUntilIdle()
        val form = model.state.value.editor
        assertNotNull(form)
        assertEquals("HDFC card bill due", form!!.title)
        assertEquals(LocalDate.of(2026, 12, 15), form.startDate)
    }

    @Test fun anEventLinkOpensItsPageAndADayLinkTheDayView() = runTest {
        val model = opened()
        model.onIntent(Intent.LinkReceived(SuiteLink.Event(10)))
        advanceUntilIdle()
        assertEquals(10L, model.state.value.detail?.event?.id)
        model.onIntent(Intent.LinkReceived(SuiteLink.Day(LocalDate.of(2026, 12, 20))))
        advanceUntilIdle()
        assertEquals(ViewMode.DAY, model.state.value.view)
        assertEquals(LocalDate.of(2026, 12, 20), model.state.value.selected)
    }
}
