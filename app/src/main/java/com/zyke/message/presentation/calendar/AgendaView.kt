package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.AgendaBuilder
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val LOAD_MORE_BEFORE_END = 4

/** A list of days from the chosen day on, each with its events; more days are read as the end comes near, so it never runs out. */
@Composable
internal fun AgendaView(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val days = remember(state.byDay, state.range, state.today) { AgendaBuilder.build(state.byDay, state.range, state.today) }
    val list = rememberLazyListState()
    LaunchedEffect(list, days.size) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { it >= list.layoutInfo.totalItemsCount - LOAD_MORE_BEFORE_END }
            .collect { onIntent(Intent.AgendaReachedEnd) }
    }
    if (days.isEmpty()) {
        Box(modifier.fillMaxSize().padding(Spacing.xl)) {
            Text(
                if (state.loading) "Loading" else "Nothing planned in the next ${state.agendaDays} days.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary
            )
        }
        return
    }
    LazyColumn(modifier.fillMaxSize(), list, contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        days.forEach { day ->
            val bills = state.overlayByDay[day.date].orEmpty()
            item(key = "h-${day.date}") { DayHeading(day.date, state.today, day.events.size + bills.size) }
            if (day.events.isEmpty() && bills.isEmpty()) {
                item(key = "n-${day.date}") {
                    Text("Nothing planned", Modifier.padding(bottom = Spacing.sm), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary)
                }
            }
            items(day.events, key = { "e-${day.date}-${it.id}-${it.startMillis}" }) { event ->
                EventRow(event, calendarColor(state.colorOf(event)), state.zone, { onIntent(Intent.EventTapped(event)) },
                    Modifier.padding(bottom = Spacing.sm))
            }
            items(bills, key = { "b-${day.date}-${it.id}" }) { item ->
                OverlayRow(item, { onIntent(Intent.SheetOpened(CalendarContract.Sheet.Plan(item))) }, Modifier.padding(bottom = Spacing.sm))
            }
        }
        item(key = "end") { Box(Modifier.fillMaxWidth().height(88.dp)) }
    }
}
