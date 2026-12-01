package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.theme.Spacing
import java.time.Instant

/** Finds events by title, place, notes or guest, from a year back to two years ahead. */
@Composable
internal fun CalendarSearchPage(state: State, onIntent: (Intent) -> Unit) {
    val search = state.search
    AppPage(title = "Search", onBack = { onIntent(Intent.SheetClosed) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FormField("Search events", search.query, { onIntent(Intent.SearchChanged(it)) }, placeholder = "Title, place or guest",
                autoFocus = true)
            when {
                search.query.trim().length < 2 -> Hint("Type at least two letters.")
                search.searching -> Hint("Searching")
                search.results.isEmpty() -> Hint("No events match \"${search.query.trim()}\".")
                else -> search.results.forEach { event ->
                    val day = Instant.ofEpochMilli(event.startMillis).atZone(state.zone).toLocalDate()
                    EventRow(
                        event, calendarColor(state.colorOf(event)), state.zone, { onIntent(Intent.EventTapped(event)) },
                        dateLine = EventFormat.dayLabel(day, state.today)
                    )
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
}
