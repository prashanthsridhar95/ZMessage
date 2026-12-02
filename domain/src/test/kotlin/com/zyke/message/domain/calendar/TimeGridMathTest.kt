package com.zyke.message.domain.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeGridMathTest {
    private val hourPx = 100f

    @Test
    fun snapsToQuarterHoursInsideTheDay() {
        assertEquals(0, TimeGridMath.snap(6))
        assertEquals(15, TimeGridMath.snap(8))
        assertEquals(60, TimeGridMath.snap(53))
        assertEquals(1440, TimeGridMath.snap(5000))
        assertEquals(0, TimeGridMath.snap(-40))
    }

    @Test
    fun aTouchIsAMinute() {
        assertEquals(90, TimeGridMath.minuteAt(150f, hourPx))
        assertEquals(0, TimeGridMath.minuteAt(-20f, hourPx))
    }

    @Test
    fun draggingDownOrUpMakesTheSameSnappedBlock() {
        val down = TimeGridMath.created(250f, 410f, hourPx)
        val up = TimeGridMath.created(410f, 250f, hourPx)
        assertEquals(down, up)
        assertEquals(150, down.start)
        assertEquals(240, down.end)
    }

    @Test
    fun aBlockIsNeverShorterThanFifteenMinutes() {
        val span = TimeGridMath.created(300f, 301f, hourPx)
        assertEquals(15, span.duration)
        val late = TimeGridMath.created(2400f, 2400f, hourPx)
        assertEquals(1440, late.end)
        assertEquals(1425, late.start)
    }

    @Test
    fun aTapMakesAnHourFromTheSnappedMinute() {
        val span = TimeGridMath.tapped(930f, hourPx)
        assertEquals(555, span.start)
        assertEquals(60, span.duration)
        assertEquals(1440, TimeGridMath.tapped(2390f, hourPx).end)
    }

    @Test
    fun movingKeepsTheLengthAndStaysInTheDay() {
        val span = MinuteSpan(540, 600)
        assertEquals(MinuteSpan(600, 660), TimeGridMath.moved(span, 60))
        assertEquals(MinuteSpan(0, 60), TimeGridMath.moved(span, -900))
        assertEquals(MinuteSpan(1380, 1440), TimeGridMath.moved(span, 5000))
        assertEquals(MinuteSpan(555, 615), TimeGridMath.moved(span, 14))
    }

    @Test
    fun resizingHoldsTheOtherEndAndTheMinimum() {
        val span = MinuteSpan(540, 600)
        assertEquals(MinuteSpan(540, 645), TimeGridMath.endResized(span, 44))
        assertEquals(MinuteSpan(540, 555), TimeGridMath.endResized(span, -300))
        assertEquals(MinuteSpan(480, 600), TimeGridMath.startResized(span, -60))
        assertEquals(MinuteSpan(585, 600), TimeGridMath.startResized(span, 300))
    }

    @Test
    fun aSidewaysDragCrossesWholeDays() {
        assertEquals(0, TimeGridMath.daysShifted(20f, 100f))
        assertEquals(1, TimeGridMath.daysShifted(60f, 100f))
        assertEquals(-2, TimeGridMath.daysShifted(-190f, 100f))
        assertEquals(0, TimeGridMath.daysShifted(500f, 0f))
    }

    @Test
    fun pinchingStaysBetweenTheLimits() {
        assertEquals(TimeGridMath.MAX_HOUR_DP, TimeGridMath.zoomed(100f, 5f), 0.001f)
        assertEquals(TimeGridMath.MIN_HOUR_DP, TimeGridMath.zoomed(50f, 0.1f), 0.001f)
        assertEquals(84f, TimeGridMath.zoomed(56f, 1.5f), 0.001f)
    }

    @Test
    fun openingScrollsToJustBeforeNow() {
        assertEquals(0, TimeGridMath.scrollForNow(30, hourPx, 800f, 2400f))
        assertEquals(750, TimeGridMath.scrollForNow(9 * 60, hourPx, 800f, 2400f))
        assertEquals(1600, TimeGridMath.scrollForNow(23 * 60, hourPx, 800f, 2400f))
    }

    @Test
    fun aBlockShowsAsMuchAsItsHeightAllows() {
        assertEquals(BlockDetail.TITLE, TimeGridMath.detailFor(20f, 16f))
        assertEquals(BlockDetail.TITLE_TIME, TimeGridMath.detailFor(45f, 16f))
        assertEquals(BlockDetail.TITLE_TIME_PLACE, TimeGridMath.detailFor(70f, 16f))
        assertEquals(15, TimeGridMath.drawn(MinuteSpan(60, 62)).duration)
    }
}

class ConferencingTest {
    @Test
    fun findsTheCommonServices() {
        assertEquals("Google Meet", Conferencing.find("Join https://meet.google.com/abc-defg-hij.")?.provider)
        assertEquals("https://meet.google.com/abc-defg-hij", Conferencing.find("Join https://meet.google.com/abc-defg-hij.")?.url)
        assertEquals("Zoom", Conferencing.find(null, "https://us02web.zoom.us/j/123456789?pwd=abc")?.provider)
        assertEquals("Microsoft Teams", Conferencing.find("https://teams.microsoft.com/l/meetup-join/19%3a")?.provider)
        assertEquals("Webex", Conferencing.find("https://acme.webex.com/meet/room")?.provider)
    }

    @Test
    fun theFirstLinkInTheTextWinsAndNothingElseIsALink() {
        val both = "https://zoom.us/j/1 or https://meet.google.com/aaa-bbbb-ccc"
        assertEquals("Zoom", Conferencing.find(both)?.provider)
        assertNull(Conferencing.find("Cafe, 12 Main Street", "bring a laptop"))
        assertNull(Conferencing.find())
    }
}

class IcsExportTest {
    private val now = java.time.Instant.parse("2026-12-02T08:00:00Z")

    @Test
    fun aTimedEventWithPlaceNotesRepeatAndReminder() {
        val start = java.time.Instant.parse("2026-12-03T10:00:00Z").toEpochMilli()
        val event = DeviceEvent(
            7, 1, "Lunch, with Asha", start, start + 3_600_000, location = "Cafe; Main St", description = "Line one\nLine two",
            repeatRule = "FREQ=WEEKLY;BYDAY=TH", reminders = listOf(EventReminder(15))
        )
        val text = IcsExport.event(event, now)
        assertTrue(text.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(text.contains("DTSTART:20261203T100000Z\r\n"))
        assertTrue(text.contains("DTEND:20261203T110000Z\r\n"))
        assertTrue(text.contains("SUMMARY:Lunch\\, with Asha\r\n"))
        assertTrue(text.contains("LOCATION:Cafe\\; Main St\r\n"))
        assertTrue(text.contains("DESCRIPTION:Line one\\nLine two\r\n"))
        assertTrue(text.contains("RRULE:FREQ=WEEKLY;BYDAY=TH\r\n"))
        assertTrue(text.contains("TRIGGER:-PT15M\r\n"))
        assertTrue(text.endsWith("END:VCALENDAR\r\n"))
    }

    @Test
    fun anAllDayEventUsesDatesAndLongLinesFold() {
        val start = java.time.Instant.parse("2026-12-25T00:00:00Z").toEpochMilli()
        val event = DeviceEvent(1, 1, "Christmas", start, start + 86_400_000, allDay = true, description = "x".repeat(200))
        val text = IcsExport.event(event, now)
        assertTrue(text.contains("DTSTART;VALUE=DATE:20261225\r\n"))
        assertTrue(text.contains("DTEND;VALUE=DATE:20261226\r\n"))
        assertTrue(text.lines().all { it.length <= 75 })
        assertEquals("Christmas.ics", IcsExport.fileName(event))
        assertEquals("event.ics", IcsExport.fileName(event.copy(title = "!!!")))
    }
}

class MonthCellPlanTest {
    @Test
    fun chipsThatFitAreAllShown() {
        assertEquals(CellChips(2, 0), MonthCellPlan.plan(2, 3))
        assertEquals(CellChips(0, 0), MonthCellPlan.plan(0, 0))
    }

    @Test
    fun theLastLineBecomesPlusMore() {
        assertEquals(CellChips(2, 3), MonthCellPlan.plan(5, 3))
        assertEquals(CellChips(0, 4), MonthCellPlan.plan(4, 1))
        assertEquals(CellChips(0, 2), MonthCellPlan.plan(2, 0))
    }

    @Test
    fun roomFollowsTheCellHeight() {
        assertEquals(0, MonthCellPlan.capacity(20f, 24f, 14f, 2f))
        assertEquals(3, MonthCellPlan.capacity(90f, 26f, 18f, 2f))
        assertEquals("12", MonthCellPlan.weekLabel(12, true))
        assertNull(MonthCellPlan.weekLabel(12, false))
    }
}

class TripItemsTest {
    private val day = java.time.LocalDate.of(2026, 12, 5)

    @Test
    fun flightsAndTrainsInTheWindowBecomeItems() {
        val flight = com.zyke.message.domain.flight.BookedFlight(
            com.zyke.message.domain.flight.Airline("6E", "IndiGo"), "2345", day,
            com.zyke.message.domain.flight.Place("BLR", "Bengaluru"), com.zyke.message.domain.flight.Place("DEL", "Delhi"),
            java.time.LocalTime.of(10, 30), null, null, "2", "14"
        )
        val train = com.zyke.message.domain.train.BookedTrain(
            "12627", "Karnataka Express", day.plusDays(1), com.zyke.message.domain.flight.Place("SBC", "Bengaluru"),
            com.zyke.message.domain.flight.Place("NDLS", "Delhi"), java.time.LocalTime.of(19, 20), null
        )
        val items = TripItems.merged(
            TripItems.flights(listOf(flight), day, day.plusDays(3)), TripItems.trains(listOf(train), day, day.plusDays(3))
        )
        assertEquals(listOf(TripMode.FLIGHT, TripMode.TRAIN), items.map { it.mode })
        assertEquals("6E 2345 BLR to DEL", items[0].title)
        assertEquals("IndiGo, Terminal 2, Gate 14", items[0].subtitle)
        assertEquals(java.time.LocalTime.of(19, 20), items[1].time)
        assertEquals(1, TripItems.byDay(items)[day]?.size)
        assertTrue(TripItems.flights(listOf(flight), day.plusDays(1), day.plusDays(5)).isEmpty())
    }
}

class QuickAddPlaceTest {
    private val today = java.time.LocalDate.of(2026, 12, 2)

    @Test
    fun aCapitalisedPlaceAfterAtIsTheLocation() {
        val result = QuickAdd.parse("Lunch tomorrow 1pm at Cafe Coffee Day", today)
        assertEquals("Lunch", result.title)
        assertEquals("Cafe Coffee Day", result.location)
        assertEquals(today.plusDays(1), result.date)
        assertEquals(java.time.LocalTime.of(13, 0), result.start)
    }

    @Test
    fun lowercaseWordsAfterAtStayInTheTitle() {
        val result = QuickAdd.parse("Look at the plans friday", today)
        assertNull(result.location)
        assertEquals("Look at the plans", result.title)
    }

    @Test
    fun theAtSignStillWins() {
        assertEquals("Home", QuickAdd.parse("Call mum 12/12 6pm @ Home", today).location)
    }
}

class CalendarOverhaulSettingsTest {
    @Test
    fun newChoicesStartQuietAndComfortable() {
        val settings = CalendarSettings()
        assertEquals(false, settings.showTrips)
        assertEquals(false, settings.showRenewals)
        assertEquals(CalendarDensity.COMFORTABLE, settings.density)
        assertEquals(ClockChoice.SYSTEM, settings.clock)
        assertEquals(60, settings.defaultDurationMinutes)
        assertEquals(TimeGridMath.DEFAULT_HOUR_DP, settings.hourHeightDp, 0.001f)
    }

    @Test
    fun theDemoCalendarMovesAnswersAndChangesReminders() = kotlinx.coroutines.runBlocking {
        val demo = DemoCalendarRepository(today = { java.time.LocalDate.of(2026, 12, 2) }, zone = { java.time.ZoneOffset.UTC })
        val from = java.time.LocalDate.of(2026, 12, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val to = from + 5 * 86_400_000L
        val standup = demo.events(from, to).first { it.title.contains("standup") }
        assertTrue(demo.move(standup.id, standup.startMillis + 3_600_000, standup.endMillis + 3_600_000))
        assertEquals(standup.startMillis + 3_600_000, demo.events(from, to).first { it.id == standup.id }.startMillis)
        assertTrue(demo.setSelfStatus(standup.id, DemoCalendarRepository.DEMO_SELF, AttendeeStatus.ACCEPTED))
        assertEquals(AttendeeStatus.ACCEPTED, demo.get(standup.id)?.attendees?.first { it.email == DemoCalendarRepository.DEMO_SELF }?.status)
        assertTrue(demo.setReminders(standup.id, listOf(EventReminder(5), EventReminder(60))))
        assertEquals(2, demo.get(standup.id)?.reminders?.size)
        assertEquals(false, demo.move(standup.id, 10, 5))
    }
}

class LoadRangeTest {
    private val anchor = java.time.LocalDate.of(2026, 12, 9)
    private val monday = java.time.DayOfWeek.MONDAY

    @Test
    fun theMonthAlsoLoadsTheGridsEitherSide() {
        val one = CalendarGrid.range(ViewMode.MONTH, anchor, monday)
        val wide = CalendarGrid.loadRange(ViewMode.MONTH, anchor, monday)
        assertTrue(wide.start < one.start)
        assertTrue(wide.endExclusive > one.endExclusive)
        assertEquals(CalendarGrid.range(ViewMode.MONTH, java.time.LocalDate.of(2026, 11, 1), monday).start, wide.start)
    }

    @Test
    fun theAgendaReachesBackAndOtherViewsAreUnchanged() {
        assertEquals(anchor.minusDays(10), CalendarGrid.loadRange(ViewMode.AGENDA, anchor, monday, 30, 10).start)
        assertEquals(anchor.plusDays(30), CalendarGrid.loadRange(ViewMode.AGENDA, anchor, monday, 30, 10).endExclusive)
        assertEquals(CalendarGrid.range(ViewMode.WEEK, anchor, monday), CalendarGrid.loadRange(ViewMode.WEEK, anchor, monday))
    }
}

class ClockStyleTest {
    private val start = java.time.Instant.parse("2026-12-03T13:05:00Z").toEpochMilli()
    private val event = DeviceEvent(1, 1, "x", start, start + 5_400_000)
    private val utc = java.time.ZoneOffset.UTC

    @Test
    fun theChoiceDecidesTheClock() {
        assertTrue(ClockChoice.SYSTEM.is24(true))
        assertEquals(false, ClockChoice.SYSTEM.is24(false))
        assertEquals(false, ClockChoice.H12.is24(true))
        assertTrue(ClockChoice.H24.is24(false))
    }

    @Test
    fun timesFollowTheClock() {
        val locale = java.util.Locale.US
        assertEquals("13:05 - 14:35", EventFormat.timeRange(event, utc, locale, h24 = true))
        assertEquals("1:05 - 2:35 PM", EventFormat.timeRange(event, utc, locale))
        assertEquals("13:05", EventFormat.clock(start, utc, locale, true))
    }
}

class WidgetAgendaTest {
    private val zone = java.time.ZoneOffset.UTC
    private val now = java.time.Instant.parse("2026-12-02T09:30:00Z")
    private fun at(day: Int, hour: Int) = java.time.Instant.parse("2026-12-%02dT%02d:00:00Z".format(day, hour)).toEpochMilli()

    @Test
    fun listsWhatIsLeftTodayThenTheNextDays() {
        val events = listOf(
            DeviceEvent(1, 1, "Done", at(2, 8), at(2, 9)),
            DeviceEvent(2, 1, "Standup", at(2, 10), at(2, 11)),
            DeviceEvent(3, 1, "Dentist", at(3, 16), at(3, 17)),
            DeviceEvent(4, 1, "Holiday", at(2, 0), at(3, 0), allDay = true)
        )
        val rows = WidgetAgenda.rows(events, now, zone, max = 4, locale = java.util.Locale.US)
        assertEquals(listOf("Holiday", "Standup", "Dentist"), rows.map { it.title })
        assertEquals(listOf("All day", "10:00 AM", "Thu 4:00 PM"), rows.map { it.time })
    }

    @Test
    fun takesAtMostMaxAndWritesA24HourClockWhenAsked() {
        val events = (10..15).map { DeviceEvent(it.toLong(), 1, "E$it", at(2, it), at(2, it + 1)) }
        val rows = WidgetAgenda.rows(events, now, zone, max = 2, h24 = true, locale = java.util.Locale.US)
        assertEquals(listOf("10:00", "11:00"), rows.map { it.time })
        assertEquals("Wed 2 Dec", WidgetAgenda.heading(now, zone, java.util.Locale.US))
    }
}
