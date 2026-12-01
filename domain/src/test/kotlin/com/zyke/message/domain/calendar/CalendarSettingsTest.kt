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
