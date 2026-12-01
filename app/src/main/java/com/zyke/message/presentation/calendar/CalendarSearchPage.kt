package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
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
                search.query.trim().length < 2 -> SuiteEmptyState("Search your calendar", "Type at least two letters.", SuiteArt.Search)
                search.searching -> Hint("Searching")
                search.results.isEmpty() ->
                    SuiteEmptyState("No events found", "Nothing matches \"${search.query.trim()}\".", SuiteArt.Search)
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
    Text(text, style = SuiteType.body, color = SuiteTheme.colors.muted)
}
