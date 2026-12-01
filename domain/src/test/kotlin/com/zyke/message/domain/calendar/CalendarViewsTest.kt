package com.zyke.message.domain.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurrenceTest {
    @Test
    fun parsesAndBuildsTheCommonPatterns() {
        val rule = Recurrence.parse("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;UNTIL=20270105")!!
        assertEquals(RepeatFrequency.WEEKLY, rule.frequency)
        assertEquals(2, rule.interval)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), rule.days)
        assertEquals(LocalDate.of(2027, 1, 5), rule.until)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;UNTIL=20270105", Recurrence.build(rule, allDay = true))
        assertTrue(Recurrence.build(rule, allDay = false).endsWith("UNTIL=20270105T235959Z"))
    }

    @Test
    fun anOrdinalWeekdayAndAMonthDay() {
        val nth = Recurrence.parse("RRULE:FREQ=MONTHLY;BYDAY=2TU")!!
        assertEquals(2, nth.nth)
        assertEquals("Monthly on the 2nd Tuesday", Recurrence.summary(nth, Locale.ENGLISH))
        assertEquals("Monthly on the last Friday", Recurrence.summary(Recurrence.parse("FREQ=MONTHLY;BYDAY=-1FR"), Locale.ENGLISH))
        assertEquals("Monthly on the 12th", Recurrence.summary(Recurrence.parse("FREQ=MONTHLY;BYMONTHDAY=12"), Locale.ENGLISH))
    }

    @Test
    fun whatItDoesNotUnderstandIsNullSoItIsKept() {
        assertNull(Recurrence.parse("FREQ=YEARLY;BYMONTH=3;BYSETPOS=1"))
        assertNull(Recurrence.parse("FREQ=HOURLY"))
        assertNull(Recurrence.parse("FREQ=DAILY;COUNT=3;UNTIL=20270101"))
        assertNull(Recurrence.parse(""))
        assertNull(Recurrence.parse(null))
    }

    @Test
    fun summaries() {
        assertEquals("Does not repeat", Recurrence.summary(null))
        assertEquals("Every day", Recurrence.summary(RepeatRule(RepeatFrequency.DAILY), Locale.ENGLISH))
        assertEquals("Every 3 days, 10 times", Recurrence.summary(RepeatRule(RepeatFrequency.DAILY, 3, count = 10), Locale.ENGLISH))
        assertEquals("Every week on Mon, Wed", Recurrence.summary(RepeatRule(RepeatFrequency.WEEKLY, days = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)), Locale.ENGLISH))
        assertEquals("1st", Recurrence.ordinal(1))
        assertEquals("12th", Recurrence.ordinal(12))
        assertEquals("22nd", Recurrence.ordinal(22))
    }

    @Test
    fun presetsAndTheEndOfASeries() {
        val start = LocalDate.of(2026, 12, 9)
        assertTrue(Recurrence.isPreset(Recurrence.presets(start)[2], start))
        assertEquals(false, Recurrence.isPreset(RepeatRule(RepeatFrequency.DAILY, 2), start))
        assertEquals(
            "FREQ=WEEKLY;BYDAY=WE;UNTIL=20261215",
            Recurrence.endedBefore("FREQ=WEEKLY;BYDAY=WE;COUNT=9", LocalDate.of(2026, 12, 16), start, allDay = true)
        )
        assertNull(Recurrence.endedBefore("FREQ=DAILY", start, start, allDay = true))
    }
}

class QuickAddTest {
    private val today = LocalDate.of(2026, 12, 1) // a Tuesday

    @Test
    fun lunchTomorrowAtOne() {
        val r = QuickAdd.parse("Lunch tomorrow 1pm", today)
        assertEquals("Lunch", r.title)
        assertEquals(today.plusDays(1), r.date)
        assertEquals(LocalTime.of(13, 0), r.start)
        assertEquals(false, r.allDay)
    }

    @Test
    fun aRangeADurationAndAPlace() {
        val range = QuickAdd.parse("Team sync fri 10-11am", today)
        assertEquals(LocalDate.of(2026, 12, 4), range.date)
        assertEquals(LocalTime.of(10, 0), range.start)
        assertEquals(LocalTime.of(11, 0), range.end)
        val long = QuickAdd.parse("Dentist 4:30pm for 45 min @ Clinic", today)
        assertEquals("Dentist", long.title)
        assertEquals(45, long.durationMinutes)
        assertEquals("Clinic", long.location)
    }

    @Test
    fun datesAreDayFirstAndNeverInThePast() {
        assertEquals(LocalDate.of(2026, 12, 12), QuickAdd.parse("Call mum 12/12 6pm", today).date)
        assertEquals(LocalDate.of(2027, 1, 3), QuickAdd.parse("Rent 3 jan", today).date)
        assertEquals(LocalDate.of(2026, 12, 25), QuickAdd.parse("Party dec 25th 8pm", today).date)
    }

    @Test
    fun aDayWithoutATimeIsAllDay_andRepeatsAreRead() {
        val rent = QuickAdd.parse("Rent 1 jan every month", today)
        assertTrue(rent.allDay)
        assertEquals(RepeatFrequency.MONTHLY, rent.repeat?.frequency)
        assertEquals(1, rent.repeat?.monthDay)
        val gym = QuickAdd.parse("Gym every mon 7am", today)
        assertEquals(setOf(DayOfWeek.MONDAY), gym.repeat?.days)
        assertEquals(LocalTime.of(7, 0), gym.start)
    }

    @Test
    fun plainTextIsJustATitle() {
        val r = QuickAdd.parse("Buy milk", today)
        assertEquals("Buy milk", r.title)
        assertEquals(false, r.understood)
        assertEquals(LocalTime.NOON, QuickAdd.parse("Lunch noon", today).start)
    }
}

class EventLayoutAndDaysTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 12, 9)
    private val base = day.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun event(id: Long, fromMinute: Int, toMinute: Int, allDay: Boolean = false) =
        DeviceEvent(id, 1, "e$id", base + fromMinute * 60_000L, base + toMinute * 60_000L, allDay = allDay)

    @Test
    fun overlappingEventsShareColumns_andSeparateOnesDoNot() {
        val placed = EventLayout.place(listOf(event(1, 600, 660), event(2, 630, 720), event(3, 900, 960)), day, zone).associateBy { it.event.id }
        assertEquals(2, placed.getValue(1).columns)
        assertEquals(0, placed.getValue(1).column)
        assertEquals(1, placed.getValue(2).column)
        assertEquals(1, placed.getValue(3).columns)
    }

    @Test
    fun aShortEventIsDrawnTallEnoughAndAllDayIsLeftOut() {
        val placed = EventLayout.place(listOf(event(1, 600, 605), event(2, 0, 1440, allDay = true)), day, zone)
        assertEquals(1, placed.size)
        assertEquals(630, placed[0].endMinute)
        assertEquals(listOf(2L), EventLayout.allDay(listOf(event(1, 600, 605), event(2, 0, 1440, allDay = true))).map { it.id })
    }

    @Test
    fun aMultiDayEventIsOnEveryDay_andDeclinedOrHiddenAreFiltered() {
        val long = DeviceEvent(1, 1, "Trip", base, base + 3 * 86_400_000L - 1, allDay = true)
        val range = DayRange(day, day.plusDays(7))
        val index = DayIndex.build(listOf(long), range, zone)
        assertEquals(setOf(day, day.plusDays(1), day.plusDays(2)), index.keys)
        val events = listOf(long, long.copy(id = 2, calendarId = 2), long.copy(id = 3, declined = true))
        assertEquals(listOf(1L), CalendarFilter.visible(events, setOf(2L), showDeclined = false).map { it.id })
        assertEquals(listOf(1L, 3L), CalendarFilter.visible(events, setOf(2L), showDeclined = true).map { it.id })
        val agenda = AgendaBuilder.build(index, range, today = day.plusDays(5))
        assertEquals(listOf(day, day.plusDays(1), day.plusDays(2), day.plusDays(5)), agenda.map { it.date })
        assertTrue(agenda.last().isToday)
    }
}

class CalendarGridTest {
    @Test
    fun monthGridsStartOnTheChosenDay() {
        val weeks = CalendarGrid.monthWeeks(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 11, 30), weeks.first().first())
        assertEquals(5, weeks.size)
        assertEquals(LocalDate.of(2027, 1, 3), weeks.last().last())
        assertEquals(LocalDate.of(2026, 11, 29), CalendarGrid.monthWeeks(YearMonth.of(2026, 12), DayOfWeek.SUNDAY).first().first())
        assertEquals(WeekStartChoice.MONDAY.resolve(Locale.US), DayOfWeek.MONDAY)
        assertEquals(DayOfWeek.SUNDAY, WeekStartChoice.SYSTEM.resolve(Locale.US))
    }

    @Test
    fun rangesStepsAndTitles() {
        val anchor = LocalDate.of(2026, 12, 9)
        assertEquals(DayRange(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14)), CalendarGrid.range(ViewMode.WEEK, anchor, DayOfWeek.MONDAY))
        assertEquals(1, CalendarGrid.range(ViewMode.DAY, anchor, DayOfWeek.MONDAY).days)
        assertEquals(LocalDate.of(2027, 1, 9), CalendarGrid.step(ViewMode.MONTH, anchor, true))
        assertEquals("7 - 13 Dec 2026", CalendarGrid.title(ViewMode.WEEK, anchor, DayOfWeek.MONDAY, Locale.ENGLISH))
        assertEquals("December 2026", CalendarGrid.title(ViewMode.MONTH, anchor, DayOfWeek.MONDAY, Locale.ENGLISH))
        assertEquals(50, CalendarGrid.weekNumber(anchor))
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), CalendarGrid.weekdayLetters(DayOfWeek.MONDAY, Locale.ENGLISH))
    }
}

class EventFormatAndLinksTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val start = LocalDate.of(2026, 12, 9).atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
    private val event = DeviceEvent(1, 1, "Lunch", start, start + 3_600_000L, zone = "Asia/Kolkata")

    @Test
    fun timesRemindersAndGuests() {
        assertEquals("1:00 - 2:00 PM", EventFormat.timeRange(event, zone, Locale.ENGLISH))
        assertEquals("Wed 9 Dec, 1:00 - 2:00 PM", EventFormat.whenLine(event, zone, LocalDate.of(2026, 12, 1), Locale.ENGLISH))
        assertEquals("At time of event", EventFormat.reminder(0))
        assertEquals("1 hour before", EventFormat.reminder(60))
        assertEquals("2 days before", EventFormat.reminder(2880))
        assertEquals("1 week before", EventFormat.reminder(10_080))
        assertEquals("No guests", EventFormat.guests(emptyList()))
        val guests = listOf(EventAttendee("A", "a@x.com", AttendeeStatus.ACCEPTED), EventAttendee(null, "b@x.com"))
        assertEquals("2 guests: 1 yes, 1 no reply", EventFormat.guests(guests))
    }

    @Test
    fun theZoneNoteIsHonest() {
        assertNull(EventFormat.zoneNote(event, zone))
        val note = EventFormat.zoneNote(event, ZoneId.of("Europe/London"), Locale.ENGLISH)!!
        assertTrue("UTC+05:30" in note && "Shown in your time zone" in note)
        assertNull(EventFormat.zoneNote(event.copy(allDay = true), ZoneId.of("Europe/London")))
        assertTrue(EventFormat.editorZoneNote(true, zone, start).contains("no time zone"))
    }

    @Test
    fun numbersBirthdaysAndPlaces() {
        assertEquals(listOf("+919876543210"), EventLinks.phoneNumbers("Call +91 98765 43210", "again 98765-43210 or +91 98765 43210").take(1))
        assertTrue(EventLinks.phoneNumbers("Meet on 2026-12-09 or 09/12/2026").isEmpty())
        assertTrue(EventLinks.isBirthday(event.copy(title = "Asha's birthday"), null))
        assertTrue(EventLinks.isBirthday(event, "Birthdays"))
        assertEquals("Asha", EventLinks.birthdayName("Asha's birthday"))
        assertNull(EventLinks.mapQuery("  "))
        assertEquals("Cafe Zoe", EventLinks.mapQuery(" Cafe Zoe "))
    }
}
