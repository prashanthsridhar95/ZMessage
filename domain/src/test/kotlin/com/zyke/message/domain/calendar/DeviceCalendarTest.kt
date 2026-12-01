package com.zyke.message.domain.calendar

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DeviceCalendarTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun utcMillis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun istMillis(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(ist).toInstant().toEpochMilli()
    private fun calendar(id: Long, writable: Boolean = true, primary: Boolean = false) =
        CalendarInfo(id, "c$id", "a@gmail.com", "com.google", 0xFF0000, writable, primary = primary)

    @Test fun aTimedEventIsOnTheDaysItCoversInTheViewersZone() {
        val day = LocalDate.of(2026, 3, 9)
        val event = DeviceEvent(1, 1, "Dinner", istMillis(day, 20), istMillis(day, 22))
        assertEquals(day, event.startDate(ist))
        assertTrue(event.occursOn(day, ist))
        assertFalse(event.occursOn(day.plusDays(1), ist))
        assertFalse(event.occursOn(day.minusDays(1), ist))
        assertFalse(event.repeats)
    }

    @Test fun anAllDayEventKeepsItsOwnDateInEveryZoneAndEndsTheDayBefore() {
        val day = LocalDate.of(2026, 3, 9)
        val event = DeviceEvent(2, 1, "Holiday", utcMillis(day), utcMillis(day.plusDays(2)), allDay = true)
        for (zone in listOf(ist, ZoneId.of("America/Los_Angeles"), ZoneId.of("Pacific/Auckland"))) {
            assertEquals(day, event.startDate(zone))
            assertEquals(day.plusDays(1), event.endDate(zone))
            assertTrue(event.occursOn(day.plusDays(1), zone))
            assertFalse(event.occursOn(day.plusDays(2), zone))
        }
    }

    @Test fun anEventThatEndsAtItsStartIsOnOneDay() {
        val day = LocalDate.of(2026, 3, 9)
        val event = DeviceEvent(3, 1, "Ping", istMillis(day, 9), istMillis(day, 9))
        assertTrue(event.occursOn(day, ist))
        val allDayZero = DeviceEvent(4, 1, "Zero", utcMillis(day), utcMillis(day), allDay = true)
        assertEquals(day, allDayZero.endDate(ist))
    }

    @Test fun aRepeatRuleMakesItRepeat() {
        assertTrue(DeviceEvent(1, 1, "Rent", 0, 1, repeatRule = "FREQ=MONTHLY").repeats)
        assertFalse(DeviceEvent(1, 1, "Once", 0, 1, repeatRule = " ").repeats)
    }

    @Test fun anEventCannotEndBeforeItStartsAndAReminderCannotBeNegative() {
        for (build in listOf({ DeviceEvent(1, 1, "x", 10, 5) }, { EventReminder(-1) })) {
            try {
                build()
                fail("expected a refusal")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotEmpty())
            }
        }
    }

    @Test fun aCalendarKnowsItIsGoogles() {
        assertTrue(calendar(1).isGoogle)
        assertFalse(calendar(1).copy(accountType = "com.android.exchange").isGoogle)
    }

    @Test fun aDraftNeedsATitleATimeOrderAndAWritableCalendar() {
        val calendars = listOf(calendar(1), calendar(2, writable = false))
        val ok = EventDraft(calendarId = 1, title = "Dentist", startMillis = 10, endMillis = 20)
        assertNull(EventDrafts.problem(ok, calendars))
        assertEquals(EventDraftProblem.NO_TITLE, EventDrafts.problem(ok.copy(title = "  "), calendars))
        assertEquals(EventDraftProblem.END_BEFORE_START, EventDrafts.problem(ok.copy(endMillis = 5), calendars))
        assertEquals(EventDraftProblem.NO_CALENDAR, EventDrafts.problem(ok.copy(calendarId = 2), calendars))
        assertEquals(EventDraftProblem.NO_CALENDAR, EventDrafts.problem(ok.copy(calendarId = 99), calendars))
        val reminders = List(EventDrafts.MAX_REMINDERS + 1) { EventReminder(it) }
        assertEquals(EventDraftProblem.TOO_MANY_REMINDERS, EventDrafts.problem(ok.copy(reminders = reminders), calendars))
    }

    @Test fun aNewEventGoesToThePreferredThenThePrimaryThenAnyWritableCalendar() {
        val calendars = listOf(calendar(1, writable = false), calendar(2), calendar(3, primary = true), calendar(4))
        assertEquals(4L, EventDrafts.defaultCalendar(calendars, 4)?.id)
        assertEquals(3L, EventDrafts.defaultCalendar(calendars, 1)?.id)
        assertEquals(3L, EventDrafts.defaultCalendar(calendars, null)?.id)
        assertEquals(2L, EventDrafts.defaultCalendar(calendars.filter { it.id != 3L }, null)?.id)
        assertNull(EventDrafts.defaultCalendar(listOf(calendar(1, writable = false)), null))
        assertNull(EventDrafts.defaultCalendar(emptyList(), 1))
    }

    @Test fun theNullRepositoryHasNoCalendarsAndSavesNothing() = runBlocking {
        val repo: CalendarRepository = NoCalendarRepository
        assertTrue(repo.calendars().isEmpty())
        assertTrue(repo.observeEvents(0, 10).first().isEmpty())
        assertTrue(repo.events(0, 10).isEmpty())
        assertNull(repo.get(1))
        val draft = EventDraft(calendarId = 1, title = "x", startMillis = 0, endMillis = 1)
        assertEquals(EventSaveResult.Failed, repo.create(draft))
        assertEquals(EventSaveResult.Failed, repo.update(draft.copy(id = 1)))
        assertFalse(repo.delete(1) || repo.setVisible(1, true))
    }
}
