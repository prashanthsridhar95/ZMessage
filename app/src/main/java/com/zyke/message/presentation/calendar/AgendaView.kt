@file:OptIn(ExperimentalFoundationApi::class)

package com.zyke.message.presentation.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.stickyHeader
import androidx.compose.foundation.lazy.rememberLazyListState
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.zyke.message.domain.calendar.AgendaBuilder
import com.zyke.message.domain.calendar.AgendaDay
import com.zyke.message.domain.calendar.TripItem
import androidx.compose.ui.semantics.semantics
import java.time.YearMonth
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.AppShapes
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val LOAD_MORE_BEFORE_END = 4
private val PebbleWidth = 56.dp
private val TimeColumn = 56.dp

/** A row of the agenda list: a month header that sticks, or one day with what is on it. */
private sealed interface AgendaRow {
    data class Month(val month: YearMonth) : AgendaRow
    data class Day(val day: AgendaDay) : AgendaRow
}

private fun rowsOf(days: List<AgendaDay>): List<AgendaRow> {
    val rows = ArrayList<AgendaRow>()
    var last: YearMonth? = null
    for (day in days) {
        val month = YearMonth.from(day.date)
        if (month != last) rows += AgendaRow.Month(month)
        last = month
        rows += AgendaRow.Day(day)
    }
    return rows
}

/**
 * A list of days that never runs out in either direction: more days are read as either end comes near, the month's name sticks to the top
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
        contentPadding = PaddingValues(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        rows.forEach { row ->
            when (row) {
                is AgendaRow.Month -> stickyHeader(key = "m-${row.month}") { AgendaMonthHeader(row.month) }
                is AgendaRow.Day -> item(key = "d-${row.day.date}") {
                    val date = row.day.date
                    AgendaDayBlock(date, row.day.events, state.overlayByDay[date].orEmpty(), state.tripsByDay[date].orEmpty(), state, onIntent)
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
        label, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = Spacing.sm).semantics { heading() },
        style = SuiteType.title, fontWeight = FontWeight.Bold, color = SuiteTheme.colors.accentInk, maxLines = 1
    )
}

/** One day: its date pebble (today in the accent) beside a tray of its events and bills; today with nothing says so. */
@Composable
private fun AgendaDayBlock(
    date: LocalDate, events: List<DeviceEvent>, bills: List<OverlayItem>, trips: List<TripItem>, state: State, onIntent: (Intent) -> Unit
) {
    val colors = SuiteTheme.colors
    val today = date == state.today
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        DatePebble(date, today)
        Column(Modifier.weight(1f).clip(AppShapes.card).background(colors.tray).padding(vertical = Spacing.xs)) {
            if (events.isEmpty() && bills.isEmpty() && trips.isEmpty()) {
                Text("Nothing planned today", Modifier.padding(Spacing.lg), style = SuiteType.body, color = colors.muted)
            }
            events.forEachIndexed { index, event ->
                if (index > 0) SuiteLedger(Modifier.padding(horizontal = Spacing.lg))
                AgendaEventRow(event, calendarColor(state.colorOf(event)), state.zone) { onIntent(Intent.EventTapped(event)) }
            }
            bills.forEachIndexed { index, item ->
                if (index > 0 || events.isNotEmpty()) SuiteLedger(Modifier.padding(horizontal = Spacing.lg))
                AgendaBillRow(item) { onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) }
            }
            trips.forEachIndexed { index, trip ->
                if (index > 0 || events.isNotEmpty() || bills.isNotEmpty()) SuiteLedger(Modifier.padding(horizontal = Spacing.lg))
                AgendaTripRow(trip) { onIntent(Intent.TripTapped(trip)) }
            }
        }
    }
}

/** The day as a small tile: the number large, the weekday in small capitals; today is filled with the accent. */
@Composable
private fun DatePebble(date: LocalDate, today: Boolean) {
    val colors = SuiteTheme.colors
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    val spoken = EventFormat.dayLabel(date, date)
    Column(
        Modifier.width(PebbleWidth).heightIn(min = PebbleWidth).clip(AppShapes.card)
            .background(if (today) colors.accent else colors.wash).padding(vertical = Spacing.sm)
            .clearAndSetSemantics { heading(); contentDescription = if (today) "$spoken, today" else spoken },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        val ink = if (today) colors.onAccent else colors.ink
        Text(date.dayOfMonth.toString(), style = SuiteType.title, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
        Text(weekday.uppercase(), style = SuiteType.overline, color = if (today) colors.onAccent else colors.muted, maxLines = 1)
    }
}

/** A row of the day's tray: the time (or "All day") in a fixed column, the colour tick, the title and the place. */
@Composable
private fun AgendaEventRow(event: DeviceEvent, color: Color, zone: ZoneId, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.md)
            .tappable(onClick, onClickLabel = "Open ${event.title.ifBlank { "event" }}")
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (event.allDay) "All day" else EventFormat.clock(event.startMillis, zone, h24 = LocalH24.current).replace(" ", "\n"),
            Modifier.width(TimeColumn), style = SuiteType.caption.copy(fontFeatureSettings = "tnum"), color = colors.muted, maxLines = 2
        )
        Box(Modifier.width(Spacing.xs).height(SuiteMetrics.target - Spacing.sm).clip(RoundedCornerShape(2.dp)).background(color))
        Column(Modifier.padding(start = Spacing.md)) {
            Text(event.title.ifBlank { "(No title)" }, style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val place = event.location?.takeIf { it.isNotBlank() }
            if (place != null) Text(place, style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A bill or payment from Zyke Message in the same tray: read only, in the accent, tagged so it is never taken for an event. */
@Composable
private fun AgendaBillRow(item: OverlayItem, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.md).tappable(onClick, onClickLabel = "Open ${item.title}")
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Bill", Modifier.width(TimeColumn), style = SuiteType.caption, color = colors.accentInk, maxLines = 1)
        Box(Modifier.width(Spacing.xs).height(SuiteMetrics.target - Spacing.sm).clip(RoundedCornerShape(2.dp)).background(colors.accent))
        Column(Modifier.padding(start = Spacing.md)) {
            Text(
                item.title + if (item.done) ", paid" else "", style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text("Bills and payments, " + item.subtitle, style = SuiteType.caption, color = colors.muted, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A flight or train of Zyke Message in the same tray: read only, tagged with what it is. */
@Composable
private fun AgendaTripRow(trip: TripItem, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.md).tappable(onClick, onClickLabel = "Open ${trip.title}")
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(trip.mode.label, Modifier.width(TimeColumn), style = SuiteType.caption, color = colors.accentInk, maxLines = 1)
        Box(Modifier.width(Spacing.xs).height(SuiteMetrics.target - Spacing.sm).clip(RoundedCornerShape(2.dp)).background(colors.accent))
        Column(Modifier.padding(start = Spacing.md)) {
            Text(trip.title, style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(trip.subtitle, style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
