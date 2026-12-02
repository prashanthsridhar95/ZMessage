package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.Spacing

/** How much of the list's height the empty or no-match illustration takes: centred in what the field leaves. */
private const val EMPTY_SHARE = 0.6f

/**
 * The Search tab, the full height of the screen: a pill field pinned under the title and, as you type, trays of contacts, recent calls and
 * the typed number itself to call.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchTab(state: State, onIntent: (Intent) -> Unit) {
    val list = rememberLazyListState()
    val query = state.searchQuery.trim()
    PhoneFrame(
        "Search", "Contacts, recent calls and numbers", list,
        actions = {
            if (state.contactsReady) {
                SuiteGlyphButton(SuiteIcons.People, "Open Zyke Contacts", { onIntent(Intent.OpenContactsApp) })
            }
        }
    ) {
        LazyColumn(
            Modifier.fillMaxSize(), list,
            contentPadding = PaddingValues(top = phoneListTop(), bottom = suiteBottomInset()),
            verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
        ) {
            item(key = "travel") { Spacer(Modifier.height(phoneTitleTravel())) }
            stickyHeader(key = "field") {
                Column(Modifier.fillMaxWidth().background(SuiteTheme.colors.paper).padding(horizontal = SuiteMetrics.gutter)) {
                    PhoneSearchField(
                        state.searchQuery, { onIntent(Intent.SearchQuery(it)) }, "Name or number", Modifier.padding(bottom = Spacing.sm)
                    )
                }
            }
            if (state.demo) item(key = "demo") { DemoNote(Modifier.padding(horizontal = SuiteMetrics.gutter)) }
            if (query.isEmpty()) {
                item(key = "empty") {
                    SuiteEmptyState(
                        "Find someone to call", "Search your contacts and recent calls, or type a number.", SuiteArt.Search,
                        Modifier.fillParentMaxHeight(EMPTY_SHARE)
                    )
                }
            } else {
                results(state, query, onIntent)
            }
        }
    }
}

private fun LazyListScope.results(state: State, query: String, onIntent: (Intent) -> Unit) {
    val number = SuiteLinks.normalizeNumber(query)
    val gutter = Modifier.padding(horizontal = SuiteMetrics.gutter)
    if (state.searchContacts.isNotEmpty()) {
        item(key = "contacts") {
            SuiteTray(gutter, title = "Contacts") { PhoneRowsIn(state.searchContacts) { PhoneContactRow(it, onIntent) } }
        }
    }
    if (state.searchCalls.isNotEmpty()) {
        item(key = "calls") {
            SuiteTray(gutter, title = "Recent calls") {
                PhoneRowsIn(state.searchCalls) { group ->
                    CallRecentRow(group, false, SuiteLinks.numberKey(group.number)?.let { state.recents.contacts[it] }, onIntent)
                }
            }
        }
    }
    if (number != null) {
        item(key = "number") { SuiteTray(gutter, title = "Number") { NumberRow(number, onIntent) } }
    }
    if (number == null && state.searchContacts.isEmpty() && state.searchCalls.isEmpty()) {
        item(key = "none") {
            SuiteEmptyState("Nothing matches", "No contact or call matches \"$query\". Type a whole number to call it.", SuiteArt.Search)
        }
    }
}

/** The typed number as a row: tap calls it, long press opens the actions. */
@Composable
private fun NumberRow(number: String, onIntent: (Intent) -> Unit) {
    val spec = RowSpec("Call $number", "Use this number", "Call $number", null, null, "Call $number", "More actions")
    PhonePersonRow(
        spec, onClick = { onIntent(Intent.Call(number)) }, onLongClick = { onIntent(Intent.Menu(Target(number, null))) },
        trailing = { PhoneCallButton(number) { onIntent(Intent.Call(number)) } }
    )
}
