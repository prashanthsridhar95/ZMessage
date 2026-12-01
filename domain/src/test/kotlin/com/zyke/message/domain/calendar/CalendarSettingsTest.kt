package com.zyke.message.domain.calendar

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarSettingsTest {
    @Test
    fun preferencesAreChangedByTransformingTheValue() {
        val prefs = InMemoryCalendarPreferences()
        assertEquals(CalendarSettings.DEFAULT_REMINDER, prefs.settings.value.defaultReminderMinutes)
        prefs.update { it.copy(showBills = true, hiddenCalendarIds = it.hiddenCalendarIds + 7L) }
        assertTrue(prefs.settings.value.showBills)
        assertEquals(setOf(7L), prefs.settings.value.hiddenCalendarIds)
        NoCalendarPreferences.update { it.copy(showBills = true) }
        assertFalse(NoCalendarPreferences.settings.value.showBills)
    }

    @Test
    fun aRepositoryWithoutWritesRefusesEveryScopeButNeverThrows() = runBlocking {
        for (scope in EventScope.entries) assertFalse(NoCalendarRepository.delete(1, scope, 0))
        assertEquals(EventSaveResult.Failed, NoCalendarRepository.update(EventDraft(1, 1, "x", 0, 0), EventScope.THIS, 0))
        assertTrue(NoCalendarRepository.search("x", 0, 1).isEmpty())
    }
}

class EventDurationTest {
    @Test
    fun durationsRoundTrip() {
        assertEquals(3_600_000L, EventDuration.parse("PT1H"))
        assertEquals(3_600_000L, EventDuration.parse("P3600S"))
        assertEquals(86_400_000L, EventDuration.parse("P1D"))
        assertEquals(5_400_000L, EventDuration.parse("PT1H30M"))
        assertEquals(null, EventDuration.parse("soon"))
        assertEquals("P3600S", EventDuration.format(3_600_000L, allDay = false))
        assertEquals("P2D", EventDuration.format(2 * 86_400_000L, allDay = true))
    }

    @Test
    fun aSeriesEndsJustBeforeAnOccurrenceAndKeepsTheRestOfTheRule() {
        val start = java.time.Instant.parse("2026-12-16T10:00:00Z").toEpochMilli()
        assertEquals("FREQ=WEEKLY;BYDAY=WE;BYSETPOS=1;UNTIL=20261216T095959Z", EventDuration.endedBefore("RRULE:FREQ=WEEKLY;BYDAY=WE;COUNT=9;BYSETPOS=1", start, false))
        assertEquals("FREQ=DAILY;UNTIL=20261215", EventDuration.endedBefore("FREQ=DAILY;UNTIL=20270101", java.time.Instant.parse("2026-12-16T00:00:00Z").toEpochMilli(), true))
    }
}
