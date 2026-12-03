@file:OptIn(ExperimentalFoundationApi::class)

package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import com.zyke.message.presentation.common.AdaptiveSheet
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.zyke.message.domain.calendar.CalendarDensity
import com.zyke.message.domain.calendar.CalendarKind
import com.zyke.message.domain.calendar.MonthCellPlan
import com.zyke.message.presentation.motion.rememberMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.domain.calendar.CalendarGrid
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import com.zyke.message.presentation.motion.rememberHaptics

private val NumberSize = 24.dp
private val NumberArea = 28.dp
private val TickWidth = 3.dp
private val WeekNumberWidth = 24.dp
private const val LINE_SP = 11f
private const val LINE_FACTOR = 1.3f
private const val COMPACT_LINE_SP = 10f
private const val CHIP_ALPHA = 0.3f
private const val MONTH_PAGES = 3600
private val MonthBase: YearMonth = YearMonth.of(1900, 1)

private fun pageOf(month: YearMonth): Int =
    ((month.year - MonthBase.year) * 12 + month.monthValue - MonthBase.monthValue).coerceIn(0, MONTH_PAGES - 1)
private fun monthOf(page: Int): YearMonth = MonthBase.plusMonths(page.toLong())
private const val MAX_DOTS = 3

/**
 * The month, built to use the whole height: the rows share it by weight, so a day is a tall cell with its number and as many event lines as
 * fit (each with its colour as a left tick, then "+N"). Tapping a day opens it in a sheet (its events, bills and an Add); the sheet is dragged
 * down or closed and the month is whole again. Swipe sideways to turn the page ("Next month" / "Previous month" for a screen reader).
 */
@Composable
internal fun MonthView(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val month = YearMonth.from(state.anchor)
    val motion = rememberMotion()
    var dayOpen by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = pageOf(month)) { MONTH_PAGES }
    val shownMonth by rememberUpdatedState(month)
    LaunchedEffect(month) {
        val target = pageOf(month)
        if (pager.currentPage != target) pager.animateScrollToPage(target, animationSpec = motion.gentle())
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            if (monthOf(page) != shownMonth) onIntent(Intent.MonthSettled(monthOf(page)))
        }
    }
    HorizontalPager(pager, modifier.fillMaxSize().padding(bottom = suiteBottomInset()), key = { it }) { page ->
        val shown = monthOf(page)
        val weeks = remember(shown, state.firstDay) { CalendarGrid.monthWeeks(shown, state.firstDay) }
        MonthGrid(state, weeks, shown, onIntent, { dayOpen = true }, Modifier.fillMaxSize())
    }
    if (dayOpen) {
        DaySheet(state, onIntent) { dayOpen = false }
    }
}

@Composable
private fun MonthGrid(
    state: State, weeks: List<List<LocalDate>>, month: YearMonth, onIntent: (Intent) -> Unit, onOpenDay: () -> Unit, modifier: Modifier
) {
    val pageForward = { onIntent(Intent.PagedForward) }
    val pageBack = { onIntent(Intent.PagedBack) }
    Column(
        modifier.fillMaxWidth().padding(horizontal = Spacing.md)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Next month") { pageForward(); true },
                    CustomAccessibilityAction("Previous month") { pageBack(); true }
                )
            }
    ) {
        WeekdayRow(state)
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                if (state.settings.showWeekNumbers) {
                    Text(
                        CalendarGrid.weekNumber(week.first().plusDays(3)).toString(),
                        Modifier.width(WeekNumberWidth).padding(top = Spacing.xs).clearAndSetSemantics { },
                        textAlign = TextAlign.Center, style = SuiteType.overline, color = SuiteTheme.colors.muted
                    )
                }
                week.forEach { date -> DayCell(state, date, month, Modifier.weight(1f).fillMaxHeight(), onIntent, onOpenDay) }
            }
        }
    }
}

@Composable
private fun WeekdayRow(state: State) {
    Row(Modifier.fillMaxWidth().height(NumberArea)) {
        if (state.settings.showWeekNumbers) Box(Modifier.width(WeekNumberWidth))
        CalendarGrid.weekdayLetters(state.firstDay).forEach { letter ->
            Text(
                letter, Modifier.weight(1f).align(Alignment.CenterVertically).clearAndSetSemantics { }, textAlign = TextAlign.Center,
                style = SuiteType.overline, color = SuiteTheme.colors.muted
            )
        }
    }
}

/** One line of a day cell: the event's title and the colour of its tick. */
private class CellLine(val label: String, val color: Color)

@Composable
private fun DayCell(state: State, date: LocalDate, month: YearMonth, modifier: Modifier, onIntent: (Intent) -> Unit, onOpen: () -> Unit) {
    val colors = SuiteTheme.colors
    val events = state.byDay[date].orEmpty()
    val bills = state.overlayByDay[date].orEmpty()
    val trips = state.tripsByDay[date].orEmpty()
    // Built once per change of this day (42 cells share a month, and most do not change when another day is chosen).
    val lines = remember(events, bills, trips, state.calendars, colors.accent) {
        buildList {
            events.forEach { add(CellLine(it.title.ifBlank { "Event" }, calendarColor(state.colorOf(it)))) }
            bills.forEach { add(CellLine(it.title, colors.accent)) }
            trips.forEach { add(CellLine(it.title, colors.accent)) }
        }
    }
    val lineSp = if (state.settings.density == CalendarDensity.COMPACT) COMPACT_LINE_SP else LINE_SP
    val isToday = date == state.today
    val isSelected = date == state.selected
    val description = remember(date, state.today, events.size, bills.size) { daySpoken(date, state.today, events.size, bills.size) }
    val haptics = rememberHaptics()
    val fill = if (isSelected && !isToday) colors.wash else Color.Transparent
    BoxWithConstraints(
        modifier.background(fill)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(colors.hairline, Offset(0f, size.height), Offset(size.width, size.height), stroke)
                drawLine(colors.hairline, Offset(size.width, 0f), Offset(size.width, size.height), stroke)
            }
            .combinedClickable(
                role = Role.Button, onClickLabel = "Open this day",
                onClick = {
                    haptics.tick()
                    onIntent(Intent.DayTapped(date))
                    onOpen()
                },
                onLongClickLabel = "New event on this day",
                onLongClick = {
                    haptics.longPress()
                    onIntent(Intent.NewEventTapped(date))
                }
            )
            .clearAndSetSemantics {
                contentDescription = description
                selected = isSelected
                role = Role.Button
            }
    ) {
        val lineHeight = with(LocalDensity.current) { (lineSp * LINE_FACTOR).sp.toDp() }
        val room = ((maxHeight - NumberArea) / lineHeight).toInt()
        Column(Modifier.fillMaxSize().padding(horizontal = Spacing.xs / 2, vertical = Spacing.xs / 2)) {
            DayNumber(date, isToday, YearMonth.from(date) == month)
            CellLines(lines, room, lineHeight, lineSp)
        }
    }
}

@Composable
private fun DayNumber(date: LocalDate, isToday: Boolean, inMonth: Boolean) {
    val colors = SuiteTheme.colors
    Box(
        Modifier.padding(start = Spacing.xs / 2, top = 2.dp).size(NumberSize).clip(CircleShape)
            .background(if (isToday) colors.accent else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Text(
            date.dayOfMonth.toString(), style = SuiteType.caption, maxLines = 1,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            color = when {
                isToday -> colors.onAccent
                inMonth -> colors.ink
                else -> colors.muted
            }
        )
    }
}

/** As many tinted chips as [room] allows; when there are more the last place says "+N more". With no room at all, up to three colour dots. */
@Composable
private fun CellLines(lines: List<CellLine>, room: Int, lineHeight: Dp, lineSp: Float) {
    if (lines.isEmpty()) return
    if (room <= 0) {
        Row(Modifier.padding(start = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs / 2)) {
            lines.take(MAX_DOTS).forEach { Box(Modifier.size(TickWidth * 2).clip(PebbleShape).background(it.color)) }
        }
        return
    }
    val plan = MonthCellPlan.plan(lines.size, room)
    lines.take(plan.shown).forEach { line ->
        Row(
            Modifier.fillMaxWidth().height(lineHeight).padding(top = 1.dp).clip(RoundedCornerShape(3.dp))
                .background(line.color.copy(alpha = CHIP_ALPHA)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(TickWidth).fillMaxHeight().background(line.color))
            Text(
                line.label, Modifier.padding(start = 3.dp, end = 2.dp), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                color = SuiteTheme.colors.ink,
                style = SuiteType.caption.copy(fontSize = lineSp.sp, lineHeight = (lineSp * LINE_FACTOR).sp)
            )
        }
    }
    if (plan.more > 0) {
        Text(
            "+${plan.more} more", Modifier.padding(start = Spacing.xs), maxLines = 1, color = SuiteTheme.colors.muted,
            style = SuiteType.caption.copy(fontSize = lineSp.sp, fontWeight = FontWeight.Bold)
        )
    }
}

/**
 * The chosen day, opened from the grid: its name and how many things are on it, the events, bills and trips (tap one to open it), and an Add
 * pinned at the bottom. A free day says so in one calm line. It closes by dragging down, the close button or back.
 */
@Composable
private fun DaySheet(state: State, onIntent: (Intent) -> Unit, onClose: () -> Unit) {
    val events = state.byDay[state.selected].orEmpty()
    val bills = state.overlayByDay[state.selected].orEmpty()
    val trips = state.tripsByDay[state.selected].orEmpty()
    val label = EventFormat.dayLabel(state.selected, state.today)
    val things = when (val count = events.size + bills.size + trips.size) {
        0 -> "Nothing planned"
        1 -> "1 thing"
        else -> "$count things"
    }
    val then = { intent: Intent ->
        onClose()
        onIntent(intent)
    }
    AdaptiveSheet(
        title = label, onDismiss = onClose, autoPage = false,
        subtitle = if (state.selected == state.today) "Today, $things" else things,
        footer = {
            SuiteActionButton(
                "Add event", { then(Intent.NewEventTapped(state.selected)) }, Modifier.fillMaxWidth(), icon = SuiteIcons.Add,
                description = "Add an event on $label"
            )
        }
    ) {
        if (events.isEmpty() && bills.isEmpty() && trips.isEmpty()) PanelEmpty(state.loading)
        events.forEach { event ->
            PanelEventRow(event, calendarColor(state.colorOf(event)), state.zone) { then(Intent.EventTapped(event)) }
        }
        bills.forEach { item -> PanelBillRow(item) { then(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) } }
        trips.forEach { trip ->
            PanelBillRow(
                OverlayItem(
                    trip.id, trip.date, trip.title, trip.mode.label + ", " + trip.subtitle, CalendarKind.EVENT, false, null, trip.time
                )
            ) { then(Intent.TripTapped(trip)) }
        }
    }
}

@Composable
private fun PanelEmpty(loading: Boolean) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Box(Modifier.size(SuiteMetrics.target).clip(PebbleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
            SuiteIcon(SuiteIcons.Month, tint = colors.accentInk)
        }
        Text(
            if (loading) "Loading" else "A free day. Add an event to plan something.", style = SuiteType.body, color = colors.muted,
            maxLines = 2
        )
    }
}

@Composable
private fun PanelEventRow(event: DeviceEvent, color: Color, zone: ZoneId, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.sm)
            .tappable(onClick, onClickLabel = "Open ${event.title.ifBlank { "event" }}").padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(Spacing.xs).height(SuiteMetrics.target - Spacing.sm).clip(RoundedCornerShape(2.dp)).background(color))
        Column(Modifier.padding(start = Spacing.md)) {
            Text(
                event.title.ifBlank { "(No title)" }, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                eventCaption(event, zone, LocalH24.current), style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A line of Zyke Message's plan ahead: read only, in the accent, tagged "Bills and payments" so it is never taken for an event. */
@Composable
private fun PanelBillRow(item: OverlayItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.sm).tappable(onClick, onClickLabel = "Open ${item.title}")
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(Spacing.xs).height(SuiteMetrics.target - Spacing.sm).clip(RoundedCornerShape(2.dp))
                .background(SuiteTheme.colors.accent)
        )
        Column(Modifier.padding(start = Spacing.md)) {
            Text(
                item.title + if (item.done) ", paid" else "", style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Bills and payments, " + item.subtitle, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
