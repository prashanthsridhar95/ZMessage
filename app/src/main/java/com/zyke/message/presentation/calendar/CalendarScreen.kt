package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.calendar.CalendarGrid
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.PillSwitch
import com.zyke.message.presentation.messages.components.BarIcon
import com.zyke.message.presentation.theme.Spacing

/** The calendar itself: the title and its three buttons, the view switch, the chosen view and the "add" button. */
@Composable
internal fun CalendarScreen(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(state, onIntent)
            PillSwitch(
                ViewMode.entries.map { it.label }, state.view.ordinal, { onIntent(Intent.ViewChosen(ViewMode.entries[it])) },
                Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs)
            )
            if (state.demo) {
                Text(
                    "Demo: these events are made up", Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary
                )
            }
            Box(Modifier.weight(1f)) {
                when (state.view) {
                    ViewMode.MONTH -> MonthView(state, onIntent)
                    ViewMode.WEEK -> TimeGridView(state, CalendarGrid.weekDays(state.anchor, state.firstDay), onIntent)
                    ViewMode.DAY -> TimeGridView(state, listOf(state.anchor), onIntent)
                    ViewMode.AGENDA -> AgendaView(state, onIntent)
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onIntent(Intent.NewEventTapped(state.selected)) },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(Spacing.lg),
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Text("+ Event", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Header(state: State, onIntent: (Intent) -> Unit) {
    val title = CalendarGrid.title(state.view, state.anchor, state.firstDay)
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        TodayButton(state.today.dayOfMonth) { onIntent(Intent.TodayTapped) }
        BarIcon(R.drawable.baseline_search_24, "Search events", false, 0) { onIntent(Intent.SheetOpened(Sheet.Search)) }
        BarIcon(R.drawable.ic_tune_24, "Calendars and layers", false,
            if (state.settings.hiddenCalendarIds.isNotEmpty() || state.settings.showBills) 1 else 0) {
            onIntent(Intent.SheetOpened(Sheet.Calendars))
        }
    }
}

/** Jumps to today: a small calendar glyph with today's date on it. */
@Composable
private fun TodayButton(day: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = "Go to today", onClick = onClick).semantics { contentDescription = "Today" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(26.dp).border(1.5.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(7.dp)).clearAndSetSemantics { },
            contentAlignment = Alignment.Center
        ) {
            Text(day.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary)
        }
    }
}
