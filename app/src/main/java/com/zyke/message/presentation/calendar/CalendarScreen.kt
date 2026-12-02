package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.CalendarGrid
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppBottomBar
import com.zyke.message.presentation.common.BottomBarItem
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteFab
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTabSwap
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.aboveBar
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.Spacing
import java.time.format.TextStyle
import java.util.Locale

private val TodaySize = 32.dp
private const val FAB_SCROLL_SLOP = 2f
private val NotCollapsed: () -> Float = { 0f }

/**
 * The calendar itself, in the suite's language (docs/SUITE_DESIGN.md): the large title (the month, with the year under it) and its three buttons,
 * the chosen view filling the height, the bottom bar (Zyke Message's own) that switches the view and, over the lists, the "Event" button.
 * The month has its own Add in the day panel, so it shows no floating button.
 */
@Composable
internal fun CalendarScreen(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val month = state.view == ViewMode.MONTH
    var fabExpanded by remember { mutableStateOf(true) }
    val scrollWatch = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -FAB_SCROLL_SLOP) fabExpanded = false else if (available.y > FAB_SCROLL_SLOP) fabExpanded = true
                return Offset.Zero
            }
        }
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize()) {
                Header(state, onIntent)
                if (state.demo) {
                    Text(
                        "Demo: these events are made up", Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.xs),
                        style = SuiteType.caption, color = SuiteTheme.colors.accentInk
                    )
                }
                Box(Modifier.weight(1f).nestedScroll(scrollWatch).padding(bottom = if (month) 0.dp else suiteBottomInset())) {
                    SuiteTabSwap(state.view, { it.ordinal }, Modifier.fillMaxSize(), keepAlive = 2) { view ->
                        when (view) {
                            ViewMode.MONTH -> MonthView(state, onIntent)
                            ViewMode.WEEK -> TimeGridView(state, CalendarGrid.weekDays(state.anchor, state.firstDay), onIntent)
                            ViewMode.DAY -> TimeGridView(state, listOf(state.anchor), onIntent)
                            ViewMode.AGENDA -> AgendaView(state, onIntent)
                        }
                    }
                }
            }
            if (!month) {
                SuiteFab(
                    "Event", SuiteIcons.Add, { onIntent(Intent.NewEventTapped(state.selected)) },
                    Modifier.align(Alignment.BottomEnd).aboveBar(), expanded = fabExpanded
                )
            }
        }
        CalendarBar(state, onIntent)
    }
}

/** The view switch: Zyke Message's own bottom bar with the four views. */
@Composable
private fun CalendarBar(state: State, onIntent: (Intent) -> Unit) {
    val items = ViewMode.entries.map { BottomBarItem(it.label, viewIcon(it)) }
    AppBottomBar(items, state.view.ordinal, { onIntent(Intent.ViewChosen(ViewMode.entries[it])) })
}

private fun viewIcon(view: ViewMode): Int = when (view) {
    ViewMode.MONTH -> SuiteIcons.Month
    ViewMode.WEEK -> SuiteIcons.Week
    ViewMode.DAY -> SuiteIcons.Day
    ViewMode.AGENDA -> SuiteIcons.Agenda
}

@Composable
private fun Header(state: State, onIntent: (Intent) -> Unit) {
    val month = state.view == ViewMode.MONTH
    val title = if (month) {
        state.anchor.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
    } else {
        CalendarGrid.title(state.view, state.anchor, state.firstDay)
    }
    val filtered = state.settings.hiddenCalendarIds.isNotEmpty() || state.settings.showBills
    SuiteTopBar(title, NotCollapsed, subtitle = if (month) state.anchor.year.toString() else null) {
        TodayButton(state.today.dayOfMonth) { onIntent(Intent.TodayTapped) }
        SuiteGlyphButton(SuiteIcons.Search, "Search events", { onIntent(Intent.SheetOpened(Sheet.Search)) })
        SuiteGlyphButton(
            SuiteIcons.Tune, if (filtered) "Calendars and layers, some changed" else "Calendars and layers",
            { onIntent(Intent.SheetOpened(Sheet.Calendars)) }, dot = filtered
        )
    }
}

/** Jumps to today: a pebble with today's date on it, in a 48 dp target. */
@Composable
private fun TodayButton(day: Int, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Box(
        Modifier.size(SuiteMetrics.target).clip(CircleShape).tappable(onClick, onClickLabel = "Go to today", tick = true)
            .clearAndSetSemantics { contentDescription = "Today" },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(TodaySize).clip(PebbleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
            Text(day.toString(), style = SuiteType.caption, fontWeight = FontWeight.Bold, color = colors.accentInk, maxLines = 1)
        }
    }
}
