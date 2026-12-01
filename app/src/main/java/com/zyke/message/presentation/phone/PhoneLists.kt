package com.zyke.message.presentation.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.DayLabel
import com.zyke.message.domain.phone.RecentDay
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.LoadingState
import com.zyke.message.presentation.common.SearchField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.phone.PhoneContract.Frequent
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.theme.Spacing

private val ListPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)

/** A tab's title with its actions at the end. */
@Composable
private fun TabHeader(title: String, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).heading(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            maxLines = 1)
        actions()
    }
}

@Composable
private fun DemoChip() {
    Caption("Demo data: made-up calls and people, nothing from your phone",
        Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs), maxLines = 2)
}

/** The Recents tab: the call log grouped by day, searchable, with the permission explanation when the log may not be read yet. */
@Composable
internal fun RecentsTab(state: State, onIntent: (Intent) -> Unit) {
    val recents = state.recents
    var searching by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Recents") {
            if (state.access.canReadLog && (!recents.empty || recents.query.isNotEmpty())) {
                AppButton(
                    if (searching) "Done" else "Search",
                    {
                        if (searching) onIntent(Intent.RecentsQuery(""))
                        searching = !searching
                    },
                    style = ButtonStyle.TEXT, size = ButtonSize.COMPACT
                )
            }
            if (state.access.canReadLog && !recents.empty && recents.query.isEmpty()) {
                AppButton("Clear", { onIntent(Intent.AskClear) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            }
        }
        if (state.demo) DemoChip()
        if (searching) {
            SearchField(
                recents.query, { onIntent(Intent.RecentsQuery(it)) }, Modifier.fillMaxWidth().padding(horizontal = Spacing.lg,
                    vertical = Spacing.xs),
                placeholder = "Search calls by name or number"
            )
        }
        when {
            !state.access.canReadLog -> CallLogGate(state, onIntent)
            !recents.loaded -> LoadingState(description = "Loading your calls")
            recents.empty -> Box(Modifier.fillMaxSize().padding(Spacing.lg),
                contentAlignment = Alignment.TopCenter) { RecentsEmpty(recents.query) }
            else -> RecentsList(state, onIntent)
        }
    }
}

@Composable
private fun RecentsEmpty(query: String) {
    if (query.isNotEmpty()) {
        EmptyState("Nothing matches", "Try a name, or part of a number.", icon = R.drawable.ic_search_24)
    } else {
        EmptyState("No calls yet", "Calls you make and get will appear here, newest first.", icon = R.drawable.ic_history_24)
    }
}

@Composable
private fun RecentsList(state: State, onIntent: (Intent) -> Unit) {
    val recents = state.recents
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding) {
        recents.days.forEach { day ->
            item(key = "day-${day.date}") { PhoneSectionLabel(dayTitle(day)) }
            items(day.groups, key = { it.key }) { group ->
                val contact = SuiteLinks.numberKey(group.number)?.let { recents.contacts[it] }
                CallRecentRow(group, group.entries.any { it.id in recents.highlighted }, contact, onIntent)
            }
        }
    }
}

private fun dayTitle(day: RecentDay): String = when (day.label) {
    DayLabel.TODAY -> "Today"
    DayLabel.YESTERDAY -> "Yesterday"
    DayLabel.DATE -> dateText(day.date)
}

/** The Favourites tab: starred contacts, then the numbers called most. One tap calls. */
@Composable
internal fun FavouritesTab(state: State, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TabHeader("Favourites") {}
        if (state.demo) DemoChip()
        if (state.favourites.isEmpty() && state.frequent.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(Spacing.lg), contentAlignment = Alignment.TopCenter) {
                EmptyState(
                    "No favourites yet",
                    "Star people in Zyke Contacts. The numbers you call most appear here on their own.",
                    icon = R.drawable.ic_star_24,
                    actionLabel = if (state.contactsReady) "Open Zyke Contacts" else null,
                    onAction = if (state.contactsReady) ({ onIntent(Intent.OpenContactsApp) }) else null
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding) {
                if (state.favourites.isNotEmpty()) item(key = "h-fav") { PhoneSectionLabel("Starred") }
                items(state.favourites, key = { "f-${it.id}" }) { contact -> PhoneContactRow(contact, onIntent) }
                if (state.frequent.isNotEmpty()) item(key = "h-freq") { PhoneSectionLabel("Frequent") }
                items(state.frequent, key = { "q-${it.number}" }) { row -> FrequentRow(row, onIntent) }
            }
        }
    }
}

/** A contact as a row: tap calls their main number, long press opens the actions. */
@Composable
internal fun PhoneContactRow(contact: ContactSummary, onIntent: (Intent) -> Unit) {
    val number = contact.primaryNumber
    val spec = RowSpec(
        title = contact.displayName, subtitle = number ?: "No number", spoken = "${contact.displayName}, ${number ?: "no number"}",
        avatarName = contact.displayName, contact = contact, clickLabel = "Call ${contact.displayName}", longClickLabel = "More actions"
    )
    PhonePersonRow(
        spec, onClick = number?.let { n -> { onIntent(Intent.Call(n)) } },
        onLongClick = { if (number != null) onIntent(Intent.Menu(Target(number, contact.displayName,
            contact))) else onIntent(Intent.OpenContact(contact)) }
    )
}

@Composable
private fun FrequentRow(row: Frequent, onIntent: (Intent) -> Unit) {
    val title = row.name ?: row.number
    val spec = RowSpec(
        title = title, subtitle = "${row.count} calls", spoken = "$title, ${row.count} calls", avatarName = row.name, contact = row.contact,
        clickLabel = "Call $title", longClickLabel = "More actions"
    )
    PhonePersonRow(spec, onClick = { onIntent(Intent.Call(row.number)) },
        onLongClick = { onIntent(Intent.Menu(Target(row.number, row.name, row.contact))) })
}

/** The Search tab: contacts and recent calls matching what is typed, and the typed number itself to call. */
@Composable
internal fun SearchTab(state: State, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TabHeader("Search") {
            if (state.contactsReady) AppButton("Contacts", { onIntent(Intent.OpenContactsApp) }, style = ButtonStyle.TEXT,
                size = ButtonSize.COMPACT)
        }
        SearchField(
            state.searchQuery, { onIntent(Intent.SearchQuery(it)) }, Modifier.fillMaxWidth().padding(horizontal = Spacing.lg,
                vertical = Spacing.xs),
            placeholder = "Name or number", autoFocus = false
        )
        val query = state.searchQuery.trim()
        when {
            query.isEmpty() -> Box(Modifier.fillMaxSize().padding(Spacing.lg), contentAlignment = Alignment.TopCenter) {
                EmptyState("Find someone to call", "Search your contacts and recent calls, or type a number.",
                    icon = R.drawable.ic_search_24)
            }
            else -> SearchResults(state, query, onIntent)
        }
    }
}

@Composable
private fun SearchResults(state: State, query: String, onIntent: (Intent) -> Unit) {
    val number = SuiteLinks.normalizeNumber(query)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(0.dp)) {
        if (number != null) {
            item(key = "dial") {
                val spec = RowSpec("Call $number", "Use this number", "Call $number", null, null, "Call $number", "More actions")
                PhonePersonRow(
                    spec, onClick = { onIntent(Intent.Call(number)) }, onLongClick = { onIntent(Intent.Menu(Target(number, null))) }
                )
            }
        }
        if (state.searchContacts.isNotEmpty()) item(key = "h-contacts") { PhoneSectionLabel("Contacts") }
        items(state.searchContacts, key = { "c-${it.id}" }) { contact -> PhoneContactRow(contact, onIntent) }
        if (state.searchCalls.isNotEmpty()) item(key = "h-calls") { PhoneSectionLabel("Recent calls") }
        items(state.searchCalls, key = { "r-${it.key}" }) { group ->
            CallRecentRow(group, false, SuiteLinks.numberKey(group.number)?.let { state.recents.contacts[it] }, onIntent)
        }
        if (number == null && state.searchContacts.isEmpty() && state.searchCalls.isEmpty()) {
            item(key = "none") { Caption("Nothing matches \"$query\".", Modifier.padding(Spacing.lg), maxLines = 2) }
        }
    }
}
