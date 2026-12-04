package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.domain.calendar.CalendarPaging
import com.zyke.message.domain.calendar.EventLayout
import com.zyke.message.domain.calendar.PageDirection
import com.zyke.message.domain.calendar.TimeGridMath
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.LocalResponsive
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.rememberTick
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private val GUTTER = 48.dp
private val DatePebble = 36.dp
private const val CLOCK_TICK_MS = 60_000L
private const val MAX_ALL_DAY_SHOWN = 2
private const val WASH_ALPHA = 0.22f
private const val HOURS = 24
private const val MINUTES_PER_HOUR = 60
private const val MORNING_MINUTE = 8 * MINUTES_PER_HOUR
private const val QUARTER = 4f

/**
 * The days of a week, a few days or one day as a time grid: overlapping events side by side, an all-day row that opens, a line at the
 * current time (the grid opens scrolled to it), pinch to change the hour height, long press empty time and drag to make an event (15
 * minute steps, a live ghost), long press an event to move it, drag its bottom edge to stretch it. Each change is written with Undo.
 */
@Composable
internal fun TimeGridView(state: State, days: List<LocalDate>, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val widthDp = LocalResponsive.current.widthDp.toFloat()
    val threshold = with(LocalDensity.current) { CalendarPaging.swipeThreshold(widthDp).dp.toPx() }
    var travelled by remember { mutableFloatStateOf(0f) }
    val label = if (days.size == 1) "day" else "week"
    Column(
        modifier.fillMaxSize()
            .pointerInput(threshold) {
                detectHorizontalDragGestures(
                    onDragStart = { travelled = 0f },
                    onDragEnd = {
                        when (CalendarPaging.swipe(travelled, threshold)) {
                            PageDirection.NEXT -> onIntent(Intent.PagedForward)
                            PageDirection.PREVIOUS -> onIntent(Intent.PagedBack)
                            PageDirection.NONE -> Unit
                        }
                    },
                    onHorizontalDrag = { _, amount -> travelled += amount }
                )
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Next $label") { onIntent(Intent.PagedForward); true },
                    CustomAccessibilityAction("Previous $label") { onIntent(Intent.PagedBack); true }
                )
            }
    ) {
        DayHeadings(state, days, onIntent)
        AllDayRow(state, days, onIntent)
        Grid(state, days, onIntent)
    }
}

@Composable
private fun DayHeadings(state: State, days: List<LocalDate>, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    Row(Modifier.fillMaxWidth().padding(end = Spacing.sm)) {
        Box(Modifier.width(GUTTER))
        days.forEach { date ->
            val isToday = date == state.today
            val spoken = daySpoken(date, state.today, state.byDay[date].orEmpty().size, state.overlayByDay[date].orEmpty().size)
            Column(
                Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Show this day") {
                    onIntent(Intent.DayTapped(date))
                    if (days.size > 1) onIntent(Intent.ViewChosen(ViewMode.DAY))
                }.padding(vertical = Spacing.xs).semantics { contentDescription = spoken },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(), Modifier.clearAndSetSemantics { },
                    style = SuiteType.overline, color = if (isToday) colors.accentInk else colors.muted, maxLines = 1
                )
                Box(
                    Modifier.size(DatePebble).clip(CircleShape).background(if (isToday) colors.accent else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        date.dayOfMonth.toString(), Modifier.clearAndSetSemantics { }, style = SuiteType.title,
                        fontWeight = FontWeight.Bold, color = if (isToday) colors.onAccent else colors.ink
                    )
                }
            }
        }
    }
    SuiteLedger()
}

/** Whole-day events, trips and the money layer above the hours; "+N more" opens the row to show them all. */
@Composable
private fun AllDayRow(state: State, days: List<LocalDate>, onIntent: (Intent) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val perDay = days.map { date -> state.byDay[date].orEmpty().filter { it.allDay } }
    val bills = days.map { state.overlayByDay[it].orEmpty() }
    val trips = days.map { state.tripsByDay[it].orEmpty() }
    if (perDay.all { it.isEmpty() } && bills.all { it.isEmpty() } && trips.all { it.isEmpty() }) return
    val limit = if (open) Int.MAX_VALUE else MAX_ALL_DAY_SHOWN
    Row(Modifier.fillMaxWidth().padding(end = Spacing.sm, bottom = Spacing.xs)) {
        Text(
            "All day", Modifier.width(GUTTER).padding(start = 4.dp, top = 4.dp), style = SuiteType.caption,
            color = SuiteTheme.colors.muted, maxLines = 2
        )
        days.indices.forEach { index ->
            Column(Modifier.weight(1f).padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val events = perDay[index]
                events.take(limit).forEach { event ->
                    val color = calendarColor(state.colorOf(event))
                    AllDayChip(event.title.ifBlank { "(No title)" }, color) { onIntent(Intent.EventTapped(event)) }
                }
                bills[index].take(limit).forEach { item ->
                    PlanChip(item.title) { onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) }
                }
                trips[index].take(limit).forEach { trip -> PlanChip(trip.title) { onIntent(Intent.TripTapped(trip)) } }
                val extra = events.size + bills[index].size + trips[index].size -
                    (events.take(limit).size + bills[index].take(limit).size + trips[index].take(limit).size)
                if (extra > 0) {
                    Text(
                        "+$extra more", Modifier.clickable(role = Role.Button, onClickLabel = "Show all") { open = true }.padding(2.dp),
                        style = SuiteType.caption, color = SuiteTheme.colors.accentInk
                    )
                }
            }
        }
    }
}

@Composable
private fun AllDayChip(title: String, color: Color, onClick: () -> Unit) {
    Text(
        title,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = WASH_ALPHA))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 3.dp),
        style = SuiteType.caption, fontWeight = FontWeight.SemiBold, color = SuiteTheme.colors.ink, maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun PlanChip(title: String, onClick: () -> Unit) {
    Text(
        title,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(SuiteTheme.colors.washStrong)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 3.dp),
        style = SuiteType.caption, color = SuiteTheme.colors.accentInk, maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun Grid(state: State, days: List<LocalDate>, onIntent: (Intent) -> Unit) {
    val scroll = rememberScrollState()
    val tick = rememberTick()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    var hourDp by remember { mutableFloatStateOf(state.settings.hourHeightDp) }
    val hourPx = with(density) { hourDp.dp.toPx() }
    var nowMillis by remember { mutableLongStateOf(Instant.now().toEpochMilli()) }
    var drag by remember { mutableStateOf<GridDrag?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MS)
            nowMillis = Instant.now().toEpochMilli()
        }
    }
    val lineColor = SuiteTheme.colors.hairline
    val nowColor = SuiteTheme.colors.accent
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportPx = with(density) { maxHeight.toPx() }
        val firstDay = days.first()
        LaunchedEffect(firstDay, days.size) {
            snapshotFlow { scroll.maxValue }.first { it > 0 }
            val minute = if (state.today in days) nowMinute(nowMillis, state) else MORNING_MINUTE
            scroll.scrollTo(TimeGridMath.scrollForNow(minute, hourPx, viewportPx, hourPx * HOURS))
        }
        Box(
            Modifier.fillMaxSize().pinchToZoom(
                onZoom = { factor ->
                    val centre = (scroll.value + viewportPx / 2) / hourPx
                    hourDp = TimeGridMath.zoomed(hourDp, factor)
                    val after = with(density) { hourDp.dp.toPx() }
                    scroll.dispatchRawDelta(centre * after - viewportPx / 2 - scroll.value)
                },
                onEnd = { onIntent(Intent.HourHeightChanged(hourDp)) }
            ).verticalScroll(scroll)
        ) {
            // The hours end clear of the floating bottom bar: the grid scrolls under it, and its last hour can scroll above it.
            BoxWithConstraints(
                Modifier.padding(bottom = suiteBottomInset()).fillMaxWidth().height(hourDp.dp * HOURS).padding(end = Spacing.sm)
            ) {
                val dayWidth = (maxWidth - GUTTER) / days.size
                val dayWidthPx = with(density) { dayWidth.toPx() }
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        for (hour in 0..HOURS) {
                            val y = hour * hourPx
                            drawLine(lineColor, Offset(GUTTER.toPx(), y), Offset(size.width, y), strokeWidth = 1f)
                        }
                    }
                )
                HourLabels(hourDp, LocalH24.current)
                val commit = { d: GridDrag ->
                    haptics.confirm()
                    commitDrag(state, days, d, onIntent)
                    drag = null
                }
                days.forEachIndexed { index, date ->
                    val placed = remember(state.byDay[date], date, state.zone) {
                        EventLayout.place(state.byDay[date].orEmpty(), date, state.zone)
                    }
                    val dragging = BlockDragging(index, days.size, dayWidthPx, hourPx, drag, { drag = it }, commit, tick)
                    Box(
                        Modifier.absoluteOffset(x = GUTTER + dayWidth * index).width(dayWidth).height(hourDp.dp * HOURS)
                            .createByDragging(date, index, hourPx, tick, { drag = it }, { d ->
                                haptics.confirm()
                                onCreate(date, d, onIntent)
                                drag = null
                            })
                    ) {
                        if (index > 0) Box(Modifier.width(1.dp).fillMaxSize().background(lineColor))
                        placed.forEach { EventBlock(state, it, date, dayWidth, hourDp, dragging, onIntent) }
                        drag?.takeIf { it.dayIndex == index }?.let { GhostBlock(it, ghostColor(state, it), dayWidth, hourDp) }
                        if (date == state.today) NowLine(nowMinute(nowMillis, state), hourDp, nowColor)
                    }
                }
            }
        }
    }
}

private fun nowMinute(nowMillis: Long, state: State): Int =
    Instant.ofEpochMilli(nowMillis).atZone(state.zone).let { it.hour * MINUTES_PER_HOUR + it.minute }

@Composable
private fun ghostColor(state: State, drag: GridDrag): Color =
    drag.event?.let { calendarColor(state.colorOf(it)) } ?: SuiteTheme.colors.accent

private fun commitDrag(state: State, days: List<LocalDate>, drag: GridDrag, onIntent: (Intent) -> Unit) {
    val event = drag.event ?: return
    val day = days[drag.dayIndex]
    onIntent(
        Intent.EventRescheduled(event, millisAt(day, drag.span.start, state.zone), millisAt(day, drag.span.end, state.zone))
    )
}

private fun onCreate(day: LocalDate, drag: GridDrag, onIntent: (Intent) -> Unit) {
    onIntent(Intent.NewEventRange(day, drag.span.start, drag.span.end))
}

/** Long press on empty time, then drag: the block grows from where the finger went down, in 15 minute steps. */
private fun Modifier.createByDragging(
    day: LocalDate, index: Int, hourPx: Float, tick: () -> Unit, onDrag: (GridDrag?) -> Unit, onDone: (GridDrag) -> Unit
): Modifier = pointerInput(day, hourPx) {
    var anchor = 0f
    var last = 0f
    var latest: GridDrag? = null
    detectDragGesturesAfterLongPress(
        onDragStart = { at ->
            anchor = at.y
            last = at.y
            tick()
            latest = GridDrag(null, index, TimeGridMath.tapped(at.y, hourPx), DragKind.CREATE).also(onDrag)
        },
        onDrag = { change, amount ->
            change.consume()
            last += amount.y
            val tiny = abs(last - anchor) < hourPx / QUARTER
            val span = if (tiny) TimeGridMath.tapped(anchor, hourPx) else TimeGridMath.created(anchor, last, hourPx)
            val next = GridDrag(null, index, span, DragKind.CREATE)
            if (next.span != latest?.span) tick()
            latest = next.also(onDrag)
        },
        onDragEnd = { latest?.let(onDone) },
        onDragCancel = { onDrag(null) }
    )
}

@Composable
private fun HourLabels(hourDp: Float, h24: Boolean) {
    for (hour in 1 until HOURS) {
        val pattern = if (h24) "HH:mm" else "h a"
        val text = java.time.LocalTime.of(hour, 0).format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
        Text(
            text, Modifier.absoluteOffset(y = (hourDp * hour).dp - 7.dp).width(GUTTER - 6.dp).clearAndSetSemantics { },
            textAlign = TextAlign.End, style = SuiteType.caption.copy(fontSize = 10.sp), color = SuiteTheme.colors.muted, maxLines = 1
        )
    }
}
