package com.zyke.message.presentation.phone

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTray

/**
 * What Home's search field finds, in place of the page below it: trays of contacts, recent calls and the typed number itself to call. Nothing
 * found says so and still offers a whole number to call.
 */
internal fun LazyListScope.searchResults(state: State, query: String, onIntent: (Intent) -> Unit) {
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
