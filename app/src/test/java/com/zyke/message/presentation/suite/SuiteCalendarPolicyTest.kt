package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Calendar screens keep the suite language (docs/SUITE_DESIGN.md, section 10): pebbles, trays, suite buttons and one way to resize and create. */
class SuiteCalendarPolicyTest {
    private val calendar = Sources.presentation("calendar")

    @Test
    fun theAgendaIsADatePebbleBesideATrayPerDay() {
        val agenda = calendar.body("fun AgendaDayBlock")
        assertTrue("a pebble and a tray per day", "DatePebble(" in agenda && "background(colors.tray)" in agenda)
        assertTrue("an empty list is the shared empty state", "SuiteEmptyState(" in calendar.body("fun AgendaView"))
    }

    @Test
    fun theMonthPanelHasAHandleAndThePageFadesThroughTheFunnel() {
        val month = calendar.body("fun MonthView")
        assertTrue("the split is state, moved by the handle", "panelShare" in month && "CrossfadeContent(" in month)
        assertTrue("the handle can be dragged, tapped and used by a screen reader", "detectVerticalDragGestures" in calendar.body("fun PanelHandle"))
    }

    @Test
    fun theTimeGridsCreateByLongPressAndUseTheSuiteColours() {
        val grid = calendar.body("fun Grid")
        assertTrue("a long press on a slot makes an event at that hour", "onLongPress" in grid && "Intent.NewEventAt(" in grid)
        assertTrue("blocks are a wash of the calendar colour", "WASH_ALPHA" in calendar.body("fun PlacedBlock"))
        assertFalse("no Material colours in the grid", "MaterialTheme.colorScheme" in Sources.declaring("fun TimeGridView").code)
    }

    @Test
    fun theFormTheDetailAndTheSheetsUseTraysAndTheSuiteButtons() {
        assertTrue("the form is trays with a pinned suite Save", "TrayFields(" in calendar.body("fun EventEditorPage") && "SuiteActionButton(" in calendar.body("fun EventEditorPage"))
        assertTrue("the detail has trays and a bold pair", "SuiteTray(" in calendar.body("fun InfoCard") && "SuiteActionPair(" in calendar.body("fun EventDetailPage"))
        assertTrue("calendars are grouped per account with switches", "SuiteTray(" in calendar.body("fun CalendarsSheet") && "Switch(" in calendar.body("fun CalendarRow"))
    }

    @Test
    fun theFloatingButtonCollapsesWhileTheListScrolls() {
        val screen = Sources.declaring("fun CalendarScreen").code
        assertTrue("collapses on scroll", "nestedScroll(" in screen && "expanded = fabExpanded" in screen)
    }
}
