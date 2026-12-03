package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Calendar screens keep the suite language (docs/SUITE_DESIGN.md, section 10): pebbles, trays, suite buttons and one way to resize and create. */
class SuiteCalendarPolicyTest {
    private val calendar = Sources.presentation("calendar")

    @Test
    fun theAgendaIsADateColumnBesideTintedCards() {
        val agenda = calendar.body("fun AgendaDayBlock")
        assertTrue("a date column and a tinted card per event", "DatePebble(" in agenda && "AgendaCard(" in agenda)
        assertFalse("no tray around the cards", "colors.tray" in agenda)
        assertTrue("an empty list is the shared empty state", "SuiteEmptyState(" in calendar.body("fun AgendaView"))
    }

    @Test
    fun theMonthPanelHasAHandleThatSnapsAndTheMonthsPageSideways() {
        val month = calendar.body("fun MonthView")
        assertTrue("the split is state, moved by the handle and settled by a spring from the funnel", "panelShare" in month && "motion.snappy()" in month)
        assertTrue("the months are a pager with a spring, not a hard cut", "HorizontalPager(" in month && "animateScrollToPage(" in month)
        val handle = calendar.body("fun PanelHandle")
        assertTrue("the handle can be dragged, tapped and used by a screen reader", "detectVerticalDragGestures" in handle && "nearestStop(" in handle)
        assertTrue("a long press on a day makes an event", "onIntent(Intent.NewEventTapped(date))" in calendar.body("fun DayCell").substringAfter("onLongClick"))
    }

    @Test
    fun theTimeGridsCreateMoveAndStretchByDraggingAndUseTheSuiteColours() {
        val grid = calendar.body("fun Grid")
        assertTrue("a long press and a drag on empty time makes an event in quarter hours", "createByDragging(" in grid && "Intent.NewEventRange(" in Sources.declaring("fun TimeGridView").code)
        assertTrue("two fingers change the hour height", "pinchToZoom(" in grid && "Intent.HourHeightChanged(" in grid)
        assertTrue("a long press moves a block and its bottom edge stretches it", "detectDragGesturesAfterLongPress" in Sources.declaring("fun EventBlock").code && "detectVerticalDragGestures" in calendar.body("fun ResizeHandle"))
        assertTrue("a change is written as one rescheduling intent", "Intent.EventRescheduled(" in calendar.body("fun commitDrag"))
        assertTrue("blocks are a wash of the calendar colour", "WASH_ALPHA" in calendar.body("fun EventBlock"))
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
