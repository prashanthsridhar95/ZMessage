package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.CalendarGrid
import com.zyke.message.domain.calendar.CalendarPaging
import com.zyke.message.domain.calendar.PageDirection
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.LocalResponsive
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.theme.tonalFill
import java.time.LocalDate
import java.time.YearMonth

/** The month: a grid with a few colour dots under each day, and the chosen day's events listed under it. Swipe sideways to turn the page. */
@Composable
internal fun MonthView(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val month = YearMonth.from(state.anchor)
    val weeks = remember(month, state.firstDay) { CalendarGrid.monthWeeks(month, state.firstDay) }
    val dayEvents = state.byDay[state.selected].orEmpty()
    val dayBills = state.overlayByDay[state.selected].orEmpty()
    LazyColumn(modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.lg,
        vertical = Spacing.sm)) {
        item(key = "grid") { MonthGrid(state, weeks, month, onIntent) }
        item(key = "heading") { DayHeading(state.selected, state.today, dayEvents.size + dayBills.size) }
        if (dayEvents.isEmpty() && dayBills.isEmpty()) {
            item(key = "empty") {
                Text(
                    if (state.loading) "Loading" else "Nothing planned. Tap + to add an event.", Modifier.padding(vertical = Spacing.md),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary
                )
            }
        }
        items(dayEvents, key = { "e-${it.id}-${it.startMillis}" }) { event ->
            EventRow(event, calendarColor(state.colorOf(event)), state.zone, { onIntent(Intent.EventTapped(event)) },
                Modifier.padding(bottom = Spacing.sm))
        }
        items(dayBills, key = { it.id }) { item -> OverlayRow(item, { onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) },
            Modifier.padding(bottom = Spacing.sm)) }
        item(key = "end") { Box(Modifier.height(88.dp)) }
    }
}

@Composable
private fun MonthGrid(state: State, weeks: List<List<LocalDate>>, month: YearMonth, onIntent: (Intent) -> Unit) {
    val widthDp = LocalResponsive.current.widthDp.toFloat()
    val threshold = with(LocalDensity.current) { CalendarPaging.swipeThreshold(widthDp).dp.toPx() }
    var travelled by remember { mutableFloatStateOf(0f) }
    val pageForward = { onIntent(Intent.PagedForward) }
    val pageBack = { onIntent(Intent.PagedBack) }
    Column(
        Modifier.fillMaxWidth()
            .pointerInput(threshold) {
                detectHorizontalDragGestures(
                    onDragStart = { travelled = 0f },
                    onDragEnd = {
                        when (CalendarPaging.swipe(travelled, threshold)) {
                            PageDirection.NEXT -> pageForward()
                            PageDirection.PREVIOUS -> pageBack()
                            PageDirection.NONE -> Unit
                        }
                    },
                    onHorizontalDrag = { _, amount -> travelled += amount }
                )
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Next month") { pageForward(); true },
                    CustomAccessibilityAction("Previous month") { pageBack(); true }
                )
            }
    ) {
        Row(Modifier.fillMaxWidth()) {
            if (state.settings.showWeekNumbers) Box(Modifier.width(WEEK_NUMBER_WIDTH))
            CalendarGrid.weekdayLetters(state.firstDay).forEach { letter ->
                Text(
                    letter, Modifier.weight(1f).clearAndSetSemantics { }, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary
                )
            }
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                if (state.settings.showWeekNumbers) {
                    Text(
                        CalendarGrid.weekNumber(week.first().plusDays(3)).toString(),
                        Modifier.width(WEEK_NUMBER_WIDTH).height(CELL_HEIGHT).padding(top = 14.dp).clearAndSetSemantics { },
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                    )
                }
                week.forEach { date -> DayCell(state, date, month, Modifier.weight(1f), onIntent) }
            }
        }
    }
}

@Composable
private fun DayCell(state: State, date: LocalDate, month: YearMonth, modifier: Modifier, onIntent: (Intent) -> Unit) {
    val events = state.byDay[date].orEmpty()
    val bills = state.overlayByDay[date].orEmpty()
    val isToday = date == state.today
    val isSelected = date == state.selected
    val inMonth = YearMonth.from(date) == month
    val colors = (events.map { state.colorOf(it) }.distinct().map { calendarColor(it) } +
        if (bills.isNotEmpty()) listOf(MaterialTheme.colorScheme.tertiary) else emptyList())
    val plan = CalendarPaging.dots(colors.size)
    val description = daySpoken(date, state.today, events.size, bills.size)
    Column(
        modifier.height(CELL_HEIGHT).padding(2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(if (isSelected) tonalFill(Tonal.Raised) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = "Show this day") { onIntent(Intent.DayTapped(date)) }
            .semantics { contentDescription = description; selected = isSelected; role = Role.Button },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.padding(top = 4.dp).size(28.dp).clip(CircleShape)
                .background(if (isToday) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                date.dayOfMonth.toString(), Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isToday -> MaterialTheme.colorScheme.onPrimary
                    inMonth -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                }
            )
        }
        Row(Modifier.padding(top = 3.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically) {
            colors.take(plan.shown).forEach { Box(Modifier.size(5.dp).clip(CircleShape).background(it)) }
            if (plan.more) Text("+", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

private val CELL_HEIGHT = 50.dp
private val WEEK_NUMBER_WIDTH = 24.dp
