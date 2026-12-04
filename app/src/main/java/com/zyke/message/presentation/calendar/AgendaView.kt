@file:OptIn(ExperimentalFoundationApi::class)

package com.zyke.message.presentation.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.AgendaBuilder
import com.zyke.message.domain.calendar.AgendaDay
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.domain.calendar.TripItem
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val LOAD_MORE_BEFORE_END = 4
private val DateColumn = 52.dp
private val DateCircle = 36.dp
private val CardRadius = 10.dp
private val EdgeWidth = 4.dp
private const val CARD_TINT = 0.16f

/** A row of the agenda list: a month header that sticks, or one day with what is on it. */
private sealed interface AgendaRow {
    data class Month(val month: YearMonth) : AgendaRow
    data class Day(val day: AgendaDay) : AgendaRow
}

private fun rowsOf(days: List<AgendaDay>): List<AgendaRow> {
    val rows = ArrayList<AgendaRow>()
    var last: YearMonth? = days.firstOrNull()?.let { YearMonth.from(it.date) }
    for (day in days) {
        val month = YearMonth.from(day.date)
        if (month != last) rows += AgendaRow.Month(month)
        last = month
        rows += AgendaRow.Day(day)
    }
    return rows
}

/**
 * A list of days that never runs out in either direction: more days are read as either end comes near, a later month's name sticks to the top
 * while its days pass, and "Today" (or a day chosen elsewhere) scrolls the list to that day.
 */
@Composable
internal fun AgendaView(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val days = remember(state.byDay, state.range, state.today) { AgendaBuilder.build(state.byDay, state.range, state.today) }
    val rows = remember(days) { rowsOf(days) }
    val list = rememberLazyListState()
    LaunchedEffect(list, rows.size) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { it >= list.layoutInfo.totalItemsCount - LOAD_MORE_BEFORE_END }
            .collect { onIntent(Intent.AgendaReachedEnd) }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex <= 1 && list.isScrollInProgress }
            .distinctUntilChanged()
            .filter { it }
            .collect { onIntent(Intent.AgendaReachedStart) }
    }
    LaunchedEffect(state.anchor, rows.isEmpty()) {
        val target = rows.indexOfFirst { it is AgendaRow.Day && !it.day.date.isBefore(state.anchor) }
        if (target >= 0) list.scrollToItem(target)
    }
    if (days.isEmpty()) {
        SuiteEmptyState(
            if (state.loading) "Loading" else "Nothing planned",
            "No events in the next ${state.agendaDays} days. Add one with the button below.", SuiteArt.Calendar, modifier.fillMaxSize()
        )
        return
    }
    LazyColumn(
        modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(
            start = SuiteMetrics.gutter, end = SuiteMetrics.gutter, top = Spacing.sm,
            bottom = suiteBottomInset() + SuiteMetrics.fabClearance
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        rows.forEach { row ->
            when (row) {
                is AgendaRow.Month -> stickyHeader(key = "m-${row.month}") { AgendaMonthHeader(row.month) }
                is AgendaRow.Day -> item(key = "d-${row.day.date}") {
                    val date = row.day.date
                    val bills = state.overlayByDay[date].orEmpty()
                    AgendaDayBlock(date, row.day.events, bills, state.tripsByDay[date].orEmpty(), state, onIntent)
                }
            }
        }
        item(key = "end") { Box(Modifier.fillMaxWidth().height(SuiteMetrics.fabClearance)) }
    }
}

/** The month's name over its days: it sticks to the top, on the page colour so the days pass under it. */
@Composable
private fun AgendaMonthHeader(month: YearMonth) {
    val label = month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    Text(
        label,
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(top = Spacing.lg, bottom = Spacing.sm)
            .semantics { heading() },
        style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1
    )
}

/**
 * One day, the way a schedule reads best: the weekday and date in a narrow column (today's date in an accent circle), and beside it one
 * card per event, tinted with its calendar's colour. No boxes around boxes; a quiet line under the day keeps the days apart.
 */
@Composable
private fun AgendaDayBlock(
    date: LocalDate, events: List<DeviceEvent>, bills: List<OverlayItem>, trips: List<TripItem>, state: State, onIntent: (Intent) -> Unit
) {
    val today = date == state.today
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
        DatePebble(date, today)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (events.isEmpty() && bills.isEmpty() && trips.isEmpty()) {
                Text(
                    "Nothing planned", Modifier.padding(vertical = Spacing.md), style = SuiteType.body, color = SuiteTheme.colors.muted
                )
            }
            events.forEach { event ->
                AgendaCard(
                    event.title.ifBlank { "(No title)" },
                    EventFormat.timeRange(event, state.zone, h24 = LocalH24.current) +
                        (event.location?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""),
                    calendarColor(state.colorOf(event))
                ) { onIntent(Intent.EventTapped(event)) }
            }
            bills.forEach { item ->
                AgendaCard(item.title + if (item.done) ", paid" else "", "Bill, " + item.subtitle, SuiteTheme.colors.accent) {
                    onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item)))
                }
            }
            trips.forEach { trip ->
                AgendaCard(trip.title, trip.mode.label + ", " + trip.subtitle, SuiteTheme.colors.accent) {
                    onIntent(Intent.TripTapped(trip))
                }
            }
        }
    }
}

/** The date column: the weekday in small capitals over the number; today's number sits in an accent circle. */
@Composable
private fun DatePebble(date: LocalDate, today: Boolean) {
    val colors = SuiteTheme.colors
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    val spoken = EventFormat.dayLabel(date, date)
    Column(
        Modifier.width(DateColumn).padding(top = Spacing.xs)
            .clearAndSetSemantics { heading(); contentDescription = if (today) "$spoken, today" else spoken },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(weekday.uppercase(), style = SuiteType.overline, color = if (today) colors.accentInk else colors.muted, maxLines = 1)
        Box(
            Modifier.size(DateCircle).clip(CircleShape).background(if (today) colors.accent else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                date.dayOfMonth.toString(), style = SuiteType.title, fontWeight = FontWeight.SemiBold,
                color = if (today) colors.onAccent else colors.ink, maxLines = 1
            )
        }
    }
}

/** One thing on the day: a card tinted with its colour, a solid edge, the title and one line of when and where. */
@Composable
private fun AgendaCard(title: String, detail: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(CardRadius)
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.sm).clip(shape)
            .background(color.copy(alpha = CARD_TINT)).tappable(onClick, onClickLabel = "Open $title")
    ) {
        Box(Modifier.width(EdgeWidth).fillMaxHeight().background(color))
        Column(
            Modifier.weight(1f).padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.Center
        ) {
            Text(title, style = SuiteType.body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                detail, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1, softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
