package com.zyke.message.presentation.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.AccountKind
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.contacts.ContactsHomeContract.Intent
import com.zyke.message.presentation.contacts.ContactsHomeContract.State
import com.zyke.message.presentation.demo.DemoBanner
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Extra room under the list while the new-contact button floats over it. */

private val StripAvatar = 64.dp
private val StripTile = 76.dp
private const val EMPTY_SHARE = 0.7f

/**
 * The Contacts tab: one lazy list holding the search pill, the account chips, the favourites strip and then either the A to Z people or, while
 * something is typed, the results grouped (favourites first). The sections are computed off the main thread, rows have stable keys and the list is lazy, so a
 * very large address book scrolls as smoothly as a small one. [list] is hoisted so the large title can follow its scroll.
 */
@Composable
internal fun ContactsTab(state: State, onIntent: (Intent) -> Unit, list: LazyListState) {
    val visible = remember(state.contacts, state.filter) { state.visible }
    val computed by produceState<ContactSections?>(null, visible) {
        value = withContext(Dispatchers.Default) { ContactPresentation.sections(visible) }
    }
    val sections = computed
    val results = remember(state.results, state.filter) { state.byFilter(state.results) }
    val split = remember(results) { results.partition { it.starred } }
    val favourites = remember(state.favourites, state.filter) { state.byFilter(state.favourites) }
    val kinds = remember(state.contacts) { state.kinds }
    val searching = state.searching
    val open: (ContactSummary) -> Unit = { onIntent(Intent.ContactTapped(it)) }
    val showFavourites = !searching && favourites.isNotEmpty()
    val head = (if (state.demo) 1 else 0) + 1 + (if (!searching && kinds.isNotEmpty()) 1 else 0) + (if (showFavourites) 1 else 0)
    val gate = rememberSuiteEntrance()
    val call: (ContactSummary) -> Unit = { onIntent(Intent.CallSwiped(it)) }
    val message: (ContactSummary) -> Unit = { onIntent(Intent.MessageSwiped(it)) }
    val bottom = if (searching) Spacing.xxl + navigationBar() else SuiteMetrics.fabClearance
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(), list,
            contentPadding = PaddingValues(
                top = suiteTopInset(subtitle = true), bottom = bottom, start = SuiteMetrics.gutter, end = SuiteMetrics.gutter
            )
        ) {
            if (state.demo) item(key = "demo", contentType = "demo") { DemoBanner(Modifier.padding(bottom = Spacing.md).clip(CircleShape)) }
            item(key = "search", contentType = "search") {
                ContactSearchField(
                    state.query, { onIntent(Intent.QueryChanged(it)) }, Modifier.suiteEnter(gate, 0).padding(bottom = Spacing.md)
                )
            }
            if (!searching && kinds.isNotEmpty()) {
                item(key = "accounts", contentType = "accounts") {
                    AccountSwitcher(kinds, state.filter, Modifier.suiteEnter(gate, 1)) { onIntent(Intent.FilterSelected(it)) }
                }
            }
            if (showFavourites) {
                item(key = "favourites", contentType = "favourites") { FavouritesStrip(favourites, open, Modifier.suiteEnter(gate, 2)) }
            }
            when {
                searching -> searchResults(split.first, split.second, state.query, onIntent)
                !state.loaded -> Unit
                visible.isEmpty() -> item(key = "empty", contentType = "empty") {
                    EmptyContacts(state.filter != null, { onIntent(Intent.AddTapped) }, { onIntent(Intent.AddAccountTapped) })
                }
                sections != null -> {
                    contactSections(sections, open, gate, call, message)
                    item(key = "sync", contentType = "sync") { SyncHint { onIntent(Intent.AddAccountTapped) } }
                }
            }
        }
        if (!searching && sections != null && sections.size > 1) {
            AlphabetIndex(
                sections.map { it.first }, sectionStarts(sections, head), list,
                Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                    .padding(top = suiteTopInset(subtitle = true), bottom = suiteBottomInset())
            )
        }
    }
}

@Composable
private fun navigationBar(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** The account switcher: "All accounts" and one chip per kind of account the contacts live in (Google, this phone, SIM, other apps). */
@Composable
private fun AccountSwitcher(kinds: List<AccountKind>, filter: AccountKind?, modifier: Modifier, onPick: (AccountKind?) -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        SuiteChip(
            "All accounts", filter == null, { onPick(null) }, icon = SuiteIcons.Labels, description = "Show contacts from every account"
        )
        kinds.forEach { kind ->
            val label = ContactsHomeContract.label(kind)
            SuiteChip(label, filter == kind, { onPick(kind) }, description = "Show contacts saved in $label")
        }
    }
}

/** The favourites as a strip of pebbles with first names, above the A to Z; one tap opens the person. */
@Composable
private fun FavouritesStrip(people: List<ContactSummary>, onOpen: (ContactSummary) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(bottom = Spacing.sm)) {
        Text(
            "FAVOURITES", Modifier.heading().padding(vertical = Spacing.sm), style = SuiteType.overline,
            color = SuiteTheme.colors.accentInk, maxLines = 1
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            items(people, key = { it.id }, contentType = { "favourite" }) { person ->
                Column(
                    Modifier.width(StripTile).clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Open ${person.displayName}") { onOpen(person) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    ContactAvatar(person.displayName, person.id, person.hasPhoto, StripAvatar)
                    Text(
                        person.displayName.substringBefore(' ').ifEmpty { "No name" }, style = SuiteType.caption,
                        color = SuiteTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** The results of a search in two groups, favourites first, each a stack of rows like a tray; nothing found is a calm page of its own. */
private fun LazyListScope.searchResults(
    favourites: List<ContactSummary>,
    others: List<ContactSummary>,
    query: String,
    onIntent: (Intent) -> Unit
) {
    if (favourites.isEmpty() && others.isEmpty()) {
        item(key = "none", contentType = "empty") {
            Box(Modifier.fillParentMaxHeight(EMPTY_SHARE), contentAlignment = Alignment.Center) {
                SuiteEmptyState("No one found", "Try a name, a number, an email or an organisation.", SuiteArt.Search)
            }
        }
        return
    }
    resultGroup("f", "Favourites", favourites, query) { onIntent(Intent.ContactTapped(it)) }
    resultGroup("c", "Contacts", others, query) { onIntent(Intent.ContactTapped(it)) }
}

private fun LazyListScope.resultGroup(
    prefix: String,
    title: String,
    people: List<ContactSummary>,
    query: String,
    onOpen: (ContactSummary) -> Unit
) {
    if (people.isEmpty()) return
    item(key = "$prefix-title", contentType = "group") {
        Text(
            title.uppercase(), Modifier.heading().padding(top = Spacing.sm, bottom = Spacing.sm), style = SuiteType.overline,
            color = SuiteTheme.colors.accentInk, maxLines = 1
        )
    }
    itemsIndexed(people, key = { _, person -> "$prefix${person.id}" }, contentType = { _, _ -> "contact" }) { index, person ->
        ContactRow(person, { onOpen(person) }, shape = stackShape(index, people.size), divider = index > 0, highlight = query)
    }
    item(key = "$prefix-gap", contentType = "gap") { Spacer(Modifier.size(Spacing.sm)) }
}

/** What the list shows when nothing is there: no contacts at all, or none in the account that is chosen. */
@Composable
internal fun EmptyContacts(filtered: Boolean, onAdd: () -> Unit, onAddAccount: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SuiteEmptyState(
            if (filtered) "Nothing in this account" else "No contacts here yet",
            if (filtered) "Choose All accounts to see everyone, or add someone here."
            else "Add a contact, or add your Google account in your phone's settings to bring yours over.",
            SuiteArt.People, actionLabel = "Add a contact", onAction = onAdd
        )
        SuiteActionButton("Add a Google account", onAddAccount, style = SuiteActionStyle.Quiet)
    }
}

/** The quiet line under the list that says where Google contacts come from, with the way to add an account. */
@Composable
internal fun SyncHint(onAddAccount: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Your Google contacts sync through your phone's accounts.", style = SuiteType.caption, color = SuiteTheme.colors.muted,
            textAlign = TextAlign.Center, maxLines = 3
        )
        SuiteActionButton("Add a Google account", onAddAccount, style = SuiteActionStyle.Quiet)
    }
}
