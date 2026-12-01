package com.zyke.message.presentation.calendar

import com.zyke.message.domain.calendar.EventDraft
import com.zyke.message.domain.calendar.RepeatFrequency
import com.zyke.message.domain.calendar.RepeatRule
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorReducerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 1)
    private val now = LocalDateTime.of(2026, 12, 1, 14, 20)
    private val start = LocalDate.of(2026, 12, 9).atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
    private val form = EditorState.from(EventDraft(calendarId = 1, title = "Lunch", startMillis = start, endMillis = start + 3_600_000L, zone = zone.id), zone)

    private fun EditorState.after(vararg changes: EditorIntent) = changes.fold(this) { state, change -> EditorReducer.reduce(state, change, today, now) }

    @Test fun movingTheStartMovesTheEndWithIt() {
        val moved = form.after(EditorIntent.StartTimeChanged(LocalTime.of(15, 30)))
        assertEquals(LocalTime.of(16, 30), moved.endTime)
        val nextDay = form.after(EditorIntent.StartDateChanged(LocalDate.of(2026, 12, 12)))
        assertEquals(LocalDate.of(2026, 12, 12), nextDay.endDate)
        assertTrue(nextDay.dirty)
    }

    @Test fun anEndBeforeTheStartIsPulledUp() {
        val pulled = form.after(EditorIntent.EndTimeChanged(LocalTime.of(9, 0)))
        assertEquals(LocalTime.of(13, 0), pulled.endTime)
    }

    @Test fun allDayIsWholeDaysInUtc_andComesBackTimed() {
        val allDay = form.after(EditorIntent.AllDayChanged(true), EditorIntent.EndDateChanged(LocalDate.of(2026, 12, 11)))
        val draft = allDay.toDraft()
        assertTrue(draft.allDay)
        assertEquals("UTC", draft.zone)
        assertEquals(3 * 86_400_000L, draft.endMillis - draft.startMillis)
        val timed = allDay.after(EditorIntent.AllDayChanged(false))
        assertFalse(timed.toDraft().allDay)
        assertEquals(zone.id, timed.toDraft().zone)
    }

    @Test fun remindersAreSortedUniqueAndLimited() {
        val done = form.after(EditorIntent.ReminderAdded(30), EditorIntent.ReminderAdded(10), EditorIntent.ReminderAdded(30))
        assertEquals(listOf(10, 30), done.reminders)
        val many = (1..9).fold(form) { state, n -> state.after(EditorIntent.ReminderAdded(n * 5)) }
        assertEquals(5, many.reminders.size)
        assertEquals(listOf(10), done.after(EditorIntent.ReminderRemoved(30)).reminders)
    }

    @Test fun aRepeatRuleIsWrittenAndAnUnknownOneIsKeptUntilReplaced() {
        val weekly = form.after(EditorIntent.RepeatChosen(RepeatRule(RepeatFrequency.WEEKLY, days = setOf(java.time.DayOfWeek.WEDNESDAY))))
        assertEquals("FREQ=WEEKLY;BYDAY=WE", weekly.toDraft().repeatRule)
        val kept = EditorState.from(EventDraft(1, 1, "x", start, start, repeatRule = "FREQ=YEARLY;BYMONTH=3;BYSETPOS=1"), zone)
        assertEquals("FREQ=YEARLY;BYMONTH=3;BYSETPOS=1", kept.toDraft().repeatRule)
        assertNull(kept.after(EditorIntent.RepeatChosen(null)).toDraft().repeatRule)
    }

    @Test fun quickAddIsPreviewedThenAppliedToTheForm() {
        val typed = form.after(EditorIntent.QuickAddChanged("Lunch tomorrow 1pm"))
        assertTrue(typed.quickPreview.orEmpty().let { "2 Dec" in it && "1:00" in it })
        assertFalse("typing in quick add alone is not an edit", typed.dirty)
        val applied = typed.after(EditorIntent.QuickAddApplied)
        assertEquals("Lunch", applied.title)
        assertEquals(LocalDate.of(2026, 12, 2), applied.startDate)
        assertEquals(LocalTime.of(13, 0), applied.startTime)
        assertEquals("", applied.quickText)
        assertTrue(applied.dirty)
    }
}
