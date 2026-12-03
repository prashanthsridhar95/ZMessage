@file:OptIn(ExperimentalFoundationApi::class)

package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import com.zyke.message.domain.calendar.CalendarDensity
import com.zyke.message.domain.calendar.CalendarKind
import com.zyke.message.domain.calendar.MonthCellPlan
import com.zyke.message.presentation.motion.rememberMotion
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import com.zyke.message.presentation.motion.rememberHaptics
import androidx.compose.ui.graphics.CompositingStrategy

private val NumberSize = 24.dp
private val NumberArea = 28.dp
private val TickWidth = 3.dp
private val WeekNumberWidth = 24.dp
private const val LINE_SP = 11f
private const val LINE_FACTOR = 1.3f
private const val DEFAULT_PANEL_SHARE = 0.34f
private const val LEAST_PANEL_SHARE = 0.2f
private const val MOST_PANEL_SHARE = 0.78f
private const val STEP_PANEL_SHARE = 0.15f
private const val COMPACT_LINE_SP = 10f
private const val CHIP_ALPHA = 0.3f
private const val MONTH_PAGES = 3600
private const val PARALLAX_DP = 36
private const val STOP_TOLERANCE = 0.01f
private val PanelStops = listOf(LEAST_PANEL_SHARE, DEFAULT_PANEL_SHARE, MOST_PANEL_SHARE)
private val MonthBase: YearMonth = YearMonth.of(1900, 1)

private fun pageOf(month: YearMonth): Int =
    ((month.year - MonthBase.year) * 12 + month.monthValue - MonthBase.monthValue).coerceIn(0, MONTH_PAGES - 1)
private fun monthOf(page: Int): YearMonth = MonthBase.plusMonths(page.toLong())
private fun nearestStop(share: Float): Float = PanelStops.minByOrNull { kotlin.math.abs(it - share) } ?: DEFAULT_PANEL_SHARE
private val HandleWidth = 36.dp
private val HandleHeight = 4.dp
private const val MAX_DOTS = 3

/**
 * The month, built to use the whole height: the grid takes what the panel leaves and its rows share it by weight, so a day is a tall cell with
 * its number and as many event lines as fit (each with its colour as a left tick, then "+N"); under it the agenda panel of the chosen day
 * takes the rest and scrolls. The handle on the panel is dragged (or tapped, or used by a screen reader) to give the panel more or less of the
 * height. Swipe sideways to turn the page, which fades through the motion funnel ("Next month" / "Previous month" for a screen reader).
 */
@Composable
internal fun MonthView(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val month = YearMonth.from(state.anchor)
    val motion = rememberMotion()
    var panelShare by rememberSaveable { mutableFloatStateOf(DEFAULT_PANEL_SHARE) }
    var dragging by remember { mutableStateOf(false) }
    val share by animateFloatAsState(panelShare, if (dragging) motion.tween(0) else motion.snappy(), label = "day-sheet")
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
    val parallax = with(LocalDensity.current) { PARALLAX_DP.dp.toPx() }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val total = constraints.maxHeight.toFloat()
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f - share), key = { it }) { page ->
                val shown = monthOf(page)
                val weeks = remember(shown, state.firstDay) { CalendarGrid.monthWeeks(shown, state.firstDay) }
                MonthGrid(state, weeks, shown, onIntent, Modifier.fillMaxSize())
            }
            val resize = { value: Float -> panelShare = value.coerceIn(LEAST_PANEL_SHARE, MOST_PANEL_SHARE) }
            DayPanel(
                state, onIntent,
                Modifier.weight(share).graphicsLayer {
                    translationX = -pager.currentPageOffsetFraction * parallax
                    alpha = 1f - kotlin.math.abs(pager.currentPageOffsetFraction) * 0.5f
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            ) { PanelHandle(share, total, resize) { dragging = it } }
        }
    }
}

@Composable
private fun MonthGrid(state: State, weeks: List<List<LocalDate>>, month: YearMonth, onIntent: (Intent) -> Unit, modifier: Modifier) {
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
                week.forEach { date -> DayCell(state, date, month, Modifier.weight(1f).fillMaxHeight(), onIntent) }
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
private fun DayCell(state: State, date: LocalDate, month: YearMonth, modifier: Modifier, onIntent: (Intent) -> Unit) {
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
                role = Role.Button, onClickLabel = "Show this day",
                onClick = {
                    haptics.tick()
                    onIntent(Intent.DayTapped(date))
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

/** The chosen day under the grid: its name, how many things, an Add button, then its events and bills; empty says so in one calm line. */
@Composable
private fun DayPanel(state: State, onIntent: (Intent) -> Unit, modifier: Modifier, handle: @Composable () -> Unit) {
    val colors = SuiteTheme.colors
    val events = state.byDay[state.selected].orEmpty()
    val bills = state.overlayByDay[state.selected].orEmpty()
    val trips = state.tripsByDay[state.selected].orEmpty()
    val shape = RoundedCornerShape(topStart = Radius.sheet, topEnd = Radius.sheet)
    Column(modifier.fillMaxWidth().clip(shape).background(colors.tray)) {
        handle()
        PanelHeader(state, events.size + bills.size + trips.size, onIntent)
        SuiteLedger(Modifier.padding(horizontal = SuiteMetrics.gutter))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = SuiteMetrics.gutter, end = SuiteMetrics.gutter, bottom = suiteBottomInset())
        ) {
            if (events.isEmpty() && bills.isEmpty() && trips.isEmpty()) item(key = "empty") { PanelEmpty(state.loading) }
            items(events, key = { "e-${it.id}-${it.startMillis}" }) { event ->
                PanelEventRow(event, calendarColor(state.colorOf(event)), state.zone) { onIntent(Intent.EventTapped(event)) }
            }
            items(bills, key = { it.id }) { item ->
                PanelBillRow(item) { onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) }
            }
            items(trips, key = { it.id }) { trip ->
                PanelBillRow(
                    OverlayItem(
                        trip.id, trip.date, trip.title, trip.mode.label + ", " + trip.subtitle, CalendarKind.EVENT, false, null, trip.time
                    )
                ) { onIntent(Intent.TripTapped(trip)) }
            }
        }
    }
}

/** The grip on top of the panel: drag it to resize, and it settles on peek, half or full when let go; a tap steps to the next stop. */
@Composable
private fun PanelHandle(share: Float, total: Float, onShare: (Float) -> Unit, onDragging: (Boolean) -> Unit) {
    val current by rememberUpdatedState(share)
    val haptics = rememberHaptics()
    val next = {
        haptics.tick()
        onShare(PanelStops.firstOrNull { it > current + STOP_TOLERANCE } ?: PanelStops.first())
    }
    Box(
        Modifier.fillMaxWidth().height(Spacing.xl + Spacing.xs)
            .pointerInput(total) {
                detectVerticalDragGestures(
                    onDragStart = { onDragging(true) },
                    onDragEnd = {
                        onDragging(false)
                        haptics.tick()
                        onShare(nearestStop(current))
                    },
                    onDragCancel = {
                        onDragging(false)
                        onShare(nearestStop(current))
                    },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        if (total > 0f) onShare(current - dy / total)
                    }
                )
            }
            .tappable(next, onClickLabel = "Resize the day list")
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Show more of the day") { onShare(current + STEP_PANEL_SHARE); true },
                    CustomAccessibilityAction("Show more of the month") { onShare(current - STEP_PANEL_SHARE); true }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.width(HandleWidth).height(HandleHeight).clip(PebbleShape).background(SuiteTheme.colors.hairline))
    }
}

@Composable
private fun PanelHeader(state: State, count: Int, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val label = EventFormat.dayLabel(state.selected, state.today)
    val things = when (count) {
        0 -> "Nothing planned"
        1 -> "1 thing"
        else -> "$count things"
    }
    Row(
        Modifier.fillMaxWidth().padding(start = SuiteMetrics.gutter, end = Spacing.sm, top = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label, Modifier.heading(), style = SuiteType.headline.copy(fontSize = 18.sp), maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (state.selected == state.today) "Today, $things" else things, style = SuiteType.caption, color = colors.muted,
                maxLines = 1
            )
        }
        SuiteActionButton(
            "Add", { onIntent(Intent.NewEventTapped(state.selected)) }, icon = SuiteIcons.Add, style = SuiteActionStyle.Quiet,
            description = "Add an event on $label"
        )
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
            if (loading) "Loading" else "A free day. Tap Add to plan something.", style = SuiteType.body, color = colors.muted,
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
