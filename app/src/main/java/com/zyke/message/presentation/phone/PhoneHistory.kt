package com.zyke.message.presentation.phone

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.phone.recording.RecordingLinks
import com.zyke.message.presentation.phone.recording.HistoryRecordingContract
import com.zyke.message.presentation.phone.recording.HistoryRecordingStrip
import com.zyke.message.presentation.phone.recording.RecordingsActivity
import com.zyke.message.presentation.phone.recording.rememberHistoryRecordings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.R
import com.zyke.message.domain.phone.CallFilter
import com.zyke.message.domain.phone.DayLabel
import com.zyke.message.domain.phone.RecentDay
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.LoadingState
import com.zyke.message.presentation.motion.EnterGate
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
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

private fun subtitleOf(recents: Recents, readable: Boolean): String = when {
    !readable -> "Allow the call log to see them"
    !recents.loaded -> "Loading your calls"
    recents.total == 0 -> "No calls yet"
    else -> {
        val calls = recents.total
        (if (calls == 1) "1 call" else "$calls calls") + if (recents.missed > 0) ", ${recents.missed} missed" else ""
    }
}

private fun dayTitle(day: RecentDay): String = when (day.label) {
    DayLabel.TODAY -> "Today"
    DayLabel.YESTERDAY -> "Yesterday"
    DayLabel.DATE -> dateText(day.date)
}

private fun CallFilter.label(): String = when (this) {
    CallFilter.ALL -> "All"
    CallFilter.MISSED -> "Missed"
    CallFilter.OUTGOING -> "Outgoing"
    CallFilter.INCOMING -> "Incoming"
}

/**
 * The History tab: the call log grouped by day (a tray per day, entering once), a sticky row of filter chips (All, Missed, Outgoing, Incoming),
 * a search field and Clear in the title bar's actions. A row opens in place to its actions (Call, WhatsApp, Message, Save, Info, Delete) and
 * swipes to call or message. The call log's permission explanation takes the page when it may not be read yet.
 */
@Composable
internal fun HistoryTab(state: State, onIntent: (Intent) -> Unit) {
    val recents = state.recents
    val list = rememberLazyListState()
    var searching by rememberSaveable { mutableStateOf(false) }
    val readable = state.access.canReadLog
    val canSearch = readable && (recents.total > 0 || recents.query.isNotEmpty())
    PhoneFrame(
        "History", subtitleOf(recents, readable), list,
        actions = {
            if (canSearch) {
                SuiteGlyphButton(
                    if (searching) R.drawable.baseline_close_24 else SuiteIcons.Search, if (searching) "Close search" else "Search calls",
                    {
                        if (searching) onIntent(Intent.HistoryQuery(""))
                        searching = !searching
                    }
                )
            }
            if (readable && recents.total > 0 && recents.query.isEmpty()) {
                SuiteGlyphButton(R.drawable.ic_delete_24, "Clear call history", { onIntent(Intent.AskClear) })
            }
            PhoneMenu(onIntent)
        }
    ) {
        when {
            !readable -> CallLogGate(state, onIntent)
            !recents.loaded -> LoadingState(Modifier.padding(top = suiteTopInset(subtitle = true)), description = "Loading your calls")
            recents.total == 0 && recents.query.isEmpty() -> Box(Modifier.phoneStaticPage(), contentAlignment = Alignment.Center) {
                SuiteEmptyState(
                    "No calls yet", "Your calls show here, newest first.", SuiteArt.Calls,
                    actionLabel = "Open the dialer", onAction = { onIntent(Intent.SelectTab(Tab.DIALER)) }
                )
            }
            else -> HistoryList(state, list, searching, onIntent)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryList(state: State, list: LazyListState, searching: Boolean, onIntent: (Intent) -> Unit) {
    val recents = state.recents
    val gate = rememberSuiteEntrance()
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    val recordings = rememberHistoryRecordings()
    val recorded = recordings?.state?.collectAsStateWithLifecycle()?.value
    LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(top = phoneListTop(), bottom = suiteBottomInset()),
        verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
    ) {
        item(key = "travel") { Spacer(Modifier.height(phoneTitleTravel())) }
        stickyHeader(key = "filters") {
            Column(Modifier.fillMaxWidth().background(SuiteTheme.colors.paper).padding(horizontal = SuiteMetrics.gutter)) {
                FilterChips(recents, onIntent)
                if (searching) {
                    PhoneSearchField(
                        recents.query, { onIntent(Intent.HistoryQuery(it)) }, "Search calls by name or number",
                        Modifier.padding(bottom = Spacing.sm), autoFocus = true
                    )
                }
            }
        }
        if (state.demo) item(key = "demo") { DemoNote(Modifier.padding(horizontal = SuiteMetrics.gutter)) }
        if (recents.days.isEmpty()) item(key = "none") { NothingHere(recents.query, recents.filter) }
        recents.days.forEachIndexed { index, day ->
            item(key = "day-${day.date}") {
                HistoryDay(state, day, index, gate, expanded, recorded, recordings?.let { it::onIntent }, onIntent) { expanded = it }
            }
        }
    }
}

/** The chips: one choice of [CallFilter]; Missed shows how many there are. They scroll sideways rather than squeeze at 320 dp. */
@Composable
private fun FilterChips(recents: Recents, onIntent: (Intent) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CallFilter.entries.forEach { filter ->
            val missed = if (filter == CallFilter.MISSED) recents.missed else 0
            SuiteChip(
                filter.label(), recents.filter == filter, { onIntent(Intent.HistoryFilter(filter)) }, badge = missed,
                description = if (missed > 0) "Missed calls, $missed" else "${filter.label()} calls"
            )
        }
    }
}

@Composable
private fun HistoryDay(
    state: State,
    day: RecentDay,
    index: Int,
    gate: EnterGate,
    expanded: Long?,
    recorded: HistoryRecordingContract.State?,
    onRecording: ((HistoryRecordingContract.Intent) -> Unit)?,
    onIntent: (Intent) -> Unit,
    onExpand: (Long?) -> Unit
) {
    val recents = state.recents
    val context = LocalContext.current
    DayTray(dayTitle(day), day.groups, Modifier.suiteEnter(gate, index)) { group ->
        val contact = SuiteLinks.numberKey(group.number)?.let { recents.contacts[it] }
        val all = recorded?.recordings.orEmpty()
        val recording = remember(group, all) { RecordingLinks.of(group, all) }
        val strip: (@Composable () -> Unit)? = if (recording != null && recorded != null && onRecording != null) {
            {
                HistoryRecordingStrip(recording, recorded, onRecording) {
                    runCatching {
                        context.startActivity(
                            RecordingsActivity.intent(context, group.number).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
        } else {
            null
        }
        HistoryRow(
            group, group.entries.any { it.id in recents.highlighted }, contact, expanded == group.key, state.canCall,
            { onExpand(if (expanded == group.key) null else group.key) }, onIntent, strip
        )
    }
}

@Composable
private fun NothingHere(query: String, filter: CallFilter) {
    when {
        query.isNotEmpty() -> SuiteEmptyState("Nothing matches", "Try a name, or part of a number.", SuiteArt.Search)
        filter == CallFilter.MISSED ->
            SuiteEmptyState("No missed calls", "Missed calls show here.", SuiteArt.Calls)
        filter == CallFilter.OUTGOING -> SuiteEmptyState("No outgoing calls", "Calls you make show here.", SuiteArt.Calls)
        filter == CallFilter.INCOMING -> SuiteEmptyState("No incoming calls", "Calls you answer show here.", SuiteArt.Calls)
        else -> SuiteEmptyState("No calls yet", "Calls you make and get will appear here, newest first.", SuiteArt.Calls)
    }
}
