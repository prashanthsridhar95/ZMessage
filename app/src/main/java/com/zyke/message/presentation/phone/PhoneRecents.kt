package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.R
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.phone.DayLabel
import com.zyke.message.domain.phone.RecentDay
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.LoadingState
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Recents
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Tab
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/** The Recents filter the chips choose: every call, or only the missed ones. */
private enum class RecentsFilter { ALL, MISSED }

private fun Recents.missedCount(): Int = days.sumOf { day -> day.groups.count { it.latest.type == CallType.MISSED } }

private fun Recents.callCount(): Int = days.sumOf { day -> day.groups.sumOf { it.count } }

private fun Recents.filtered(filter: RecentsFilter): List<RecentDay> =
    if (filter == RecentsFilter.ALL) {
        days
    } else {
        days.mapNotNull { day ->
            day.groups.filter { it.latest.type == CallType.MISSED }.takeIf { it.isNotEmpty() }?.let { day.copy(groups = it) }
        }
    }

private fun subtitleOf(recents: Recents, readable: Boolean): String = when {
    !readable -> "Allow the call log to see them"
    !recents.loaded -> "Loading your calls"
    recents.empty -> "No calls yet"
    else -> {
        val calls = recents.callCount()
        val missed = recents.missedCount()
        (if (calls == 1) "1 call" else "$calls calls") + if (missed > 0) ", $missed missed" else ""
    }
}

private fun dayTitle(day: RecentDay): String = when (day.label) {
    DayLabel.TODAY -> "Today"
    DayLabel.YESTERDAY -> "Yesterday"
    DayLabel.DATE -> dateText(day.date)
}

/**
 * The Recents tab: the call log grouped by day (a tray per day), a sticky All / Missed filter row, a search field and Clear in the title bar's
 * actions. The call log's permission explanation takes the page when it may not be read yet.
 */
@Composable
internal fun RecentsTab(state: State, onIntent: (Intent) -> Unit) {
    val recents = state.recents
    val list = rememberLazyListState()
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(RecentsFilter.ALL) }
    val readable = state.access.canReadLog
    val canSearch = readable && (!recents.empty || recents.query.isNotEmpty())
    PhoneFrame(
        "Recents", subtitleOf(recents, readable), list,
        actions = {
            if (canSearch) {
                SuiteGlyphButton(
                    if (searching) R.drawable.baseline_close_24 else SuiteIcons.Search, if (searching) "Close search" else "Search calls",
                    {
                        if (searching) onIntent(Intent.RecentsQuery(""))
                        searching = !searching
                    }
                )
            }
            if (readable && !recents.empty && recents.query.isEmpty()) {
                SuiteGlyphButton(R.drawable.ic_delete_24, "Clear call history", { onIntent(Intent.AskClear) })
            }
            PhoneMenu(onIntent)
        }
    ) {
        when {
            !readable -> CallLogGate(state, onIntent)
            !recents.loaded -> LoadingState(Modifier.padding(top = suiteTopInset(subtitle = true)), description = "Loading your calls")
            recents.empty && recents.query.isEmpty() -> Box(Modifier.phoneStaticPage(), contentAlignment = Alignment.Center) {
                SuiteEmptyState(
                    "No calls yet", "Calls you make and get will appear here, newest first.", SuiteArt.Calls,
                    actionLabel = "Open the keypad", onAction = { onIntent(Intent.SelectTab(Tab.KEYPAD)) }
                )
            }
            else -> RecentsList(state, list, searching, filter, { filter = it }, onIntent)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentsList(
    state: State,
    list: LazyListState,
    searching: Boolean,
    filter: RecentsFilter,
    onFilter: (RecentsFilter) -> Unit,
    onIntent: (Intent) -> Unit
) {
    val recents = state.recents
    val days = recents.filtered(filter)
    LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(top = phoneListTop(), bottom = suiteBottomInset()),
        verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
    ) {
        item(key = "travel") { Spacer(Modifier.height(phoneTitleTravel())) }
        stickyHeader(key = "filters") {
            Column(
                Modifier.fillMaxWidth().background(SuiteTheme.colors.paper).padding(horizontal = SuiteMetrics.gutter)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SuiteChip("All", filter == RecentsFilter.ALL, { onFilter(RecentsFilter.ALL) })
                    val missed = recents.missedCount()
                    SuiteChip(
                        "Missed", filter == RecentsFilter.MISSED, { onFilter(RecentsFilter.MISSED) }, badge = missed,
                        description = if (missed > 0) "Missed calls, $missed" else "Missed calls"
                    )
                }
                if (searching) {
                    PhoneSearchField(
                        recents.query, { onIntent(Intent.RecentsQuery(it)) }, "Search calls by name or number",
                        Modifier.padding(bottom = Spacing.sm), autoFocus = true
                    )
                }
            }
        }
        if (state.demo) item(key = "demo") { DemoNote(Modifier.padding(horizontal = SuiteMetrics.gutter)) }
        if (days.isEmpty()) item(key = "none") { NothingHere(recents.query, filter) }
        days.forEach { day ->
            item(key = "day-${day.date}") {
                DayTray(dayTitle(day), day.groups) { group ->
                    val contact = SuiteLinks.numberKey(group.number)?.let { recents.contacts[it] }
                    CallRecentRow(group, group.entries.any { it.id in recents.highlighted }, contact, onIntent)
                }
            }
        }
    }
}

@Composable
private fun NothingHere(query: String, filter: RecentsFilter) {
    when {
        query.isNotEmpty() -> SuiteEmptyState("Nothing matches", "Try a name, or part of a number.", SuiteArt.Search)
        filter == RecentsFilter.MISSED ->
            SuiteEmptyState("No missed calls", "Calls you did not get to answer will be listed here.", SuiteArt.Calls)
        else -> SuiteEmptyState("No calls yet", "Calls you make and get will appear here, newest first.", SuiteArt.Calls)
    }
}
