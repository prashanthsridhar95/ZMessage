package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.domain.calendar.CalendarPaging
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.EventLayout
import com.zyke.message.domain.calendar.PageDirection
import com.zyke.message.domain.calendar.PlacedEvent
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.LocalResponsive
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

private val HOUR_HEIGHT = 52.dp
private val GUTTER = 44.dp
private val DatePebble = 36.dp
private const val MINUTES_PER_HOUR = 60f
private const val FIRST_VISIBLE_HOUR = 7
private const val CLOCK_TICK_MS = 60_000L
private const val MAX_ALL_DAY_SHOWN = 2
private const val WASH_ALPHA = 0.22f

/** The days of a week, or one day, as a time grid: overlapping events side by side, an all-day row, and a line at the current time. */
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
                    Modifier.size(DatePebble).clip(PebbleShape).background(if (isToday) colors.accent else Color.Transparent),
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

/** Whole-day events and the money layer, above the hours. */
@Composable
private fun AllDayRow(state: State, days: List<LocalDate>, onIntent: (Intent) -> Unit) {
    val perDay = days.map { date ->
        state.byDay[date].orEmpty().filter { it.allDay }
    }
    val bills = days.map { state.overlayByDay[it].orEmpty() }
    if (perDay.all { it.isEmpty() } && bills.all { it.isEmpty() }) return
    Row(Modifier.fillMaxWidth().padding(end = Spacing.sm, bottom = Spacing.xs)) {
        Text("All day", Modifier.width(GUTTER).padding(start = 4.dp, top = 4.dp), style = SuiteType.caption,
            color = SuiteTheme.colors.muted, maxLines = 2)
        days.indices.forEach { index ->
            Column(Modifier.weight(1f).padding(horizontal = 1.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                val events = perDay[index]
                events.take(MAX_ALL_DAY_SHOWN).forEach { event ->
                    val color = calendarColor(state.colorOf(event))
                    Text(
                        event.title.ifBlank { "(No title)" },
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = WASH_ALPHA))
                            .clickable(role = Role.Button) { onIntent(Intent.EventTapped(event)) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        style = SuiteType.caption, fontWeight = FontWeight.SemiBold, color = SuiteTheme.colors.ink, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val extra = events.size - MAX_ALL_DAY_SHOWN
                if (extra > 0) Text("+$extra more", style = SuiteType.caption, color = SuiteTheme.colors.muted)
                bills[index].take(MAX_ALL_DAY_SHOWN).forEach { item ->
                    Text(
                        item.title,
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(SuiteTheme.colors.washStrong)
                            .clickable(role = Role.Button) { onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        style = SuiteType.caption, color = SuiteTheme.colors.accentInk, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun Grid(state: State, days: List<LocalDate>, onIntent: (Intent) -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val hourPx = with(density) { HOUR_HEIGHT.toPx() }
    var nowMillis by remember { mutableLongStateOf(Instant.now().toEpochMilli()) }
    LaunchedEffect(Unit) {
        scroll.scrollTo((hourPx * FIRST_VISIBLE_HOUR).toInt())
        while (true) {
            delay(CLOCK_TICK_MS)
            nowMillis = Instant.now().toEpochMilli()
        }
    }
    val lineColor = SuiteTheme.colors.hairline
    val nowColor = SuiteTheme.colors.accent
    Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(HOUR_HEIGHT * HOURS).padding(end = Spacing.sm)) {
            val dayWidth = (maxWidth - GUTTER) / days.size
            Box(
                Modifier.fillMaxSize().drawBehind {
                    for (hour in 0..HOURS) {
                        val y = hour * hourPx
                        drawLine(lineColor, Offset(GUTTER.toPx(), y), Offset(size.width, y), strokeWidth = 1f)
                    }
                }
            )
            HourLabels()
            days.forEachIndexed { index, date ->
                val placed = EventLayout.place(state.byDay[date].orEmpty(), date, state.zone)
                Box(
                    Modifier.absoluteOffset(x = GUTTER + dayWidth * index).width(dayWidth).height(HOUR_HEIGHT * HOURS)
                        .pointerInput(date, hourPx) {
                            detectTapGestures(onLongPress = { at ->
                                onIntent(Intent.NewEventAt(date, LocalTime.of((at.y / hourPx).toInt().coerceIn(0, HOURS - 1), 0)))
                            })
                        }
                ) {
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxSize().background(lineColor))
                    placed.forEach { PlacedBlock(state, it, dayWidth, onIntent) }
                    if (date == state.today) NowLine(nowMillis, state, nowColor)
                }
            }
        }
    }
}

private const val HOURS = 24

@Composable
private fun HourLabels() {
    for (hour in 1 until HOURS) {
        val text = java.time.LocalTime.of(hour, 0).format(java.time.format.DateTimeFormatter.ofPattern("h a", Locale.getDefault()))
        Text(
            text, Modifier.absoluteOffset(y = HOUR_HEIGHT * hour - 7.dp).width(GUTTER - 6.dp).clearAndSetSemantics { },
            textAlign = TextAlign.End, style = SuiteType.caption.copy(fontSize = 10.sp),
                color = SuiteTheme.colors.muted, maxLines = 1
        )
    }
}

@Composable
private fun NowLine(nowMillis: Long, state: State, color: Color) {
    val minutes = Instant.ofEpochMilli(nowMillis).atZone(state.zone).let { it.hour * 60 + it.minute }
    val y = HOUR_HEIGHT * (minutes / MINUTES_PER_HOUR)
    Box(Modifier.absoluteOffset(y = y).fillMaxWidth().height(2.dp).background(color).clearAndSetSemantics { })
    Box(Modifier.absoluteOffset(x = (-4).dp, y = y - 3.dp).size(8.dp).clip(CircleShape).background(color).clearAndSetSemantics { })
}

@Composable
private fun PlacedBlock(state: State, placed: PlacedEvent, dayWidth: androidx.compose.ui.unit.Dp, onIntent: (Intent) -> Unit) {
    val event = placed.event
    val color = calendarColor(state.colorOf(event))
    val width = dayWidth / placed.columns
    val top = HOUR_HEIGHT * (placed.startMinute / MINUTES_PER_HOUR)
    val height = HOUR_HEIGHT * ((placed.endMinute - placed.startMinute) / MINUTES_PER_HOUR)
    val long = placed.endMinute - placed.startMinute >= MINUTES_PER_HOUR
    Row(
        Modifier.absoluteOffset(x = width * placed.column, y = top).width(width - 2.dp).height(height - 2.dp)
            .clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = WASH_ALPHA))
            .clickable(role = Role.Button, onClickLabel = "Open ${event.title.ifBlank { "event" }}") { onIntent(Intent.EventTapped(event)) }
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(color))
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                event.title.ifBlank { "(No title)" }, style = SuiteType.caption, fontWeight = FontWeight.SemiBold,
                color = SuiteTheme.colors.ink, maxLines = if (long) 3 else 1, overflow = TextOverflow.Ellipsis
            )
            if (long) {
                Text(EventFormat.clock(event.startMillis, state.zone), style = SuiteType.caption.copy(fontSize = 10.sp),
                    color = SuiteTheme.colors.muted, maxLines = 1)
            }
        }
    }
}
