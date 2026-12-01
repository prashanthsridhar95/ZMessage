package com.zyke.message.domain.calendar

import com.zyke.message.domain.suite.SuiteLink
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanOverlayTest {
    private val due = LocalDate.of(2026, 12, 15)
    private val entries = listOf(
        CalendarEntry(CalendarKind.BILL, "HDFC card", "Bill due", due, BigDecimal("12400"), messageId = 5),
        CalendarEntry(CalendarKind.REGULAR, "Netflix", "Subscription", due, BigDecimal("649")),
        CalendarEntry(CalendarKind.EVENT, "My own event", "", due)
    )

    @Test
    fun onlyMoneyThingsAreShown_andAmountsFollowHideAmounts() {
        val shown = PlanOverlay.items(entries, hideAmounts = false)
        assertEquals(listOf("HDFC card", "Netflix"), shown.map { it.title })
        assertTrue("12,400" in shown[0].subtitle)
        val hidden = PlanOverlay.items(entries, hideAmounts = true)
        assertTrue(hidden.none { item -> item.subtitle.any { it.isDigit() } })
        assertEquals(2, PlanOverlay.byDay(hidden)[due]?.size)
    }

    @Test
    fun addToCalendarIsOnTheDueDayAndNeverCarriesTheAmount() {
        val item = PlanOverlay.items(entries, hideAmounts = false).first()
        val link = PlanOverlay.addToCalendar(item, ZoneId.of("UTC"))
        assertEquals("HDFC card bill due", link.title)
        assertEquals(LocalDate.of(2026, 12, 15).atTime(9, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli(), link.startMillis)
        assertFalse(link.note.orEmpty().any { it.isDigit() })
    }

    @Test
    fun aCardBillSheetLinksToTheDueDayWithoutAnAmount() {
        val link = PlanOverlay.billDueLink("HDFC card", due, ZoneId.of("UTC"))
        assertEquals("HDFC card bill due", link.title)
        assertEquals(due.atTime(9, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli(), link.startMillis)
        assertFalse(link.note.orEmpty().any { it.isDigit() })
    }

    @Test
    fun theMoneyCalendarSourceReadsAnEmptySnapshotWithoutFailing() = runBlocking {
        val empty = PlanAheadSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), com.zyke.message.domain.plan.MoneyPlan(), emptyList())
        val source = MessagesPlanAhead({ empty }, { Instant.parse("2026-12-01T00:00:00Z") }, { ZoneId.of("UTC") })
        assertTrue(source.entries(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 10)).none { it.kind == CalendarKind.BILL })
        assertTrue(NoPlanAheadSource.entries(due, due.plusDays(1)).isEmpty())
    }
}

class CalendarIntentsTest {
    private val now = Instant.parse("2026-12-01T00:00:00Z")
    private val zone = ZoneId.of("UTC")
    private fun link(action: String?, data: String? = null, begin: Long? = null, title: String? = null, desc: String? = null, place: String? = null) =
        CalendarIntents.linkFor(CalendarIntents.Request(action, data, begin, title, desc, place), now, zone)

    @Test
    fun viewOpensAnEventOrADay() {
        assertEquals(SuiteLink.Event(42), link(CalendarIntents.ACTION_VIEW, "content://com.android.calendar/events/42"))
        assertEquals(SuiteLink.Event(42), link(CalendarIntents.ACTION_EDIT, "content://com.android.calendar/events/42?x=1"))
        val day = link(CalendarIntents.ACTION_VIEW, "content://com.android.calendar/time/${now.toEpochMilli()}")
        assertEquals(SuiteLink.Day(LocalDate.of(2026, 12, 1)), day)
    }

    @Test
    fun badInputIsDroppedNotTrusted() {
        assertNull(link(CalendarIntents.ACTION_VIEW, "content://com.android.calendar/events/abc"))
        assertNull(link(CalendarIntents.ACTION_VIEW, "content://com.android.calendar/events/-1"))
        assertNull(link(CalendarIntents.ACTION_VIEW, "content://evil/events/1"))
        assertNull(link(CalendarIntents.ACTION_VIEW, "content://com.android.calendar/time/${Long.MAX_VALUE}"))
        assertNull(link("android.intent.action.SEND"))
        assertNull(link(CalendarIntents.ACTION_VIEW, null))
    }

    @Test
    fun insertBecomesANewEventWithBoundedText() {
        val result = link(CalendarIntents.ACTION_INSERT, begin = 0L, title = "x".repeat(500), desc = "notes", place = "Cafe") as SuiteLink.NewEvent
        assertNull(result.startMillis)
        assertEquals(200, result.title?.length)
        assertEquals("notes\nLocation: Cafe", result.note)
    }
}

class EventDraftFactoryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 12, 1, 14, 20)
    private val settings = CalendarSettings()

    @Test
    fun aNewEventStartsAtTheNextFullHourWithTheDefaultReminder() {
        val draft = EventDraftFactory.blank(now.toLocalDate(), now, zone, 7, settings)
        assertEquals(now.withMinute(0).plusHours(1).atZone(zone).toInstant().toEpochMilli(), draft.startMillis)
        assertEquals(draft.startMillis + 3_600_000L, draft.endMillis)
        assertEquals(listOf(EventReminder(30)), draft.reminders)
        val later = EventDraftFactory.blank(now.toLocalDate().plusDays(2), now, zone, 7, settings.copy(defaultReminderMinutes = null))
        assertEquals(LocalTime.of(9, 0), Instant.ofEpochMilli(later.startMillis).atZone(zone).toLocalTime())
        assertTrue(later.reminders.isEmpty())
    }

    @Test
    fun quickAddAndLinksFillTheDraft() {
        val base = EventDraftFactory.blank(now.toLocalDate(), now, zone, 7, settings)
        val lunch = EventDraftFactory.fromQuickAdd(QuickAdd.parse("Lunch tomorrow 1pm", now.toLocalDate()), base, now.toLocalDate(), now)
        assertEquals("Lunch", lunch.title)
        assertEquals(LocalDateTime.of(2026, 12, 2, 13, 0).atZone(zone).toInstant().toEpochMilli(), lunch.startMillis)
        val rent = EventDraftFactory.fromQuickAdd(QuickAdd.parse("Rent 5 dec every month", now.toLocalDate()), base, now.toLocalDate(), now)
        assertTrue(rent.allDay)
        assertEquals("UTC", rent.zone)
        assertEquals("FREQ=MONTHLY;BYMONTHDAY=5", rent.repeatRule)
        val fromLink = EventDraftFactory.fromLink(SuiteLink.NewEvent(1_800_000_000_000L, "Pay bill", "note"), now, zone, 7, settings)
        assertEquals("Pay bill", fromLink.title)
        assertEquals(1_800_000_000_000L, fromLink.startMillis)
    }

    @Test
    fun allDayRoundTripsAndAnEventBecomesADraft() {
        val base = EventDraftFactory.blank(now.toLocalDate(), now, zone, 7, settings)
        val first = LocalDate.of(2026, 12, 9)
        val allDay = EventDraftFactory.withAllDay(base, true, first, first.plusDays(1), zone)
        assertEquals(first to first.plusDays(1), EventDraftFactory.allDayDates(allDay))
        assertFalse(EventDraftFactory.withAllDay(allDay, false, first, first, zone).allDay)
        val event = DeviceEvent(3, 7, "X", 1, 2, repeatRule = "FREQ=DAILY")
        assertEquals(3L, EventDraftFactory.fromEvent(event).id)
        assertEquals("FREQ=DAILY", EventDraftFactory.fromEvent(event).repeatRule)
    }
}

class DemoCalendarRepositoryTest {
    private val today = LocalDate.of(2026, 12, 1)
    private val zone = ZoneId.of("UTC")
    private val repo = DemoCalendarRepository({ today }, { zone })
    private val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
    private val to = from + 7 * 86_400_000L

    @Test
    fun everythingIsLabelledDemoAndTheHolidaysAreReadOnly() = runBlocking {
        val calendars = repo.calendars()
        assertTrue(calendars.all { it.name.startsWith("Demo") })
        assertTrue(calendars.any { !it.writable })
        val events = repo.events(from, to)
        assertTrue(events.isNotEmpty() && events.all { it.title.startsWith("Demo") })
        assertNotNull(repo.get(events.first().id))
    }

    @Test
    fun writesWorkInMemory() = runBlocking {
        val draft = EventDraft(calendarId = DemoCalendarRepository.DEMO_PERSONAL, title = "Mine", startMillis = from + 1000, endMillis = from + 5000)
        val saved = repo.create(draft) as EventSaveResult.Saved
        assertTrue(repo.events(from, to).any { it.id == saved.id })
        assertTrue(repo.delete(saved.id, EventScope.ALL, 0))
        assertFalse(repo.events(from, to).any { it.id == saved.id })
        assertEquals(EventSaveResult.Invalid(EventDraftProblem.NO_TITLE), repo.create(draft.copy(title = " ")))
        assertEquals(EventSaveResult.Invalid(EventDraftProblem.NO_CALENDAR), repo.create(draft.copy(calendarId = DemoCalendarRepository.DEMO_HOLIDAYS)))
    }
}
