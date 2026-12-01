package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.SearchField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactsHomeContract.Intent
import com.zyke.message.presentation.contacts.ContactsHomeContract.State
import com.zyke.message.presentation.contacts.ContactsHomeContract.Tab
import com.zyke.message.presentation.demo.DemoBanner
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole

/** The home of Zyke Contacts: the permission gate until contacts may be read, then the three tabs with search and the account filter. */
@Composable
fun ContactsHomeScreen(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        if (state.demo) DemoBanner()
        if (!state.granted) {
            ContactsGate(state.permission, { onIntent(Intent.ContinueTapped) }, { onIntent(Intent.OpenSettingsTapped) },
                Modifier.weight(1f))
        } else {
            Header(onIntent)
            if (state.tab == Tab.CONTACTS) {
                SearchField(
                    state.query, { onIntent(Intent.QueryChanged(it)) }, Modifier.padding(horizontal = Spacing.lg),
                    placeholder = "Search names, numbers, emails", autoFocus = false
                )
                AccountFilter(state, onIntent)
            }
            Box(Modifier.weight(1f)) { TabContent(state, onIntent) }
            HomeBar(state.tab) { onIntent(Intent.TabSelected(it)) }
        }
    }
}

@Composable
private fun Header(onIntent: (Intent) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Contacts", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
        )
        ContactAction(R.drawable.ic_contacts_add_24, "Add contact", { onIntent(Intent.AddTapped) })
        Box {
            ContactAction(R.drawable.ic_more_vert_24, "More", { menu = true })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Find duplicates") }, onClick = { menu = false; onIntent(Intent.DuplicatesTapped) })
                DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onIntent(Intent.SettingsTapped) })
            }
        }
    }
}

/** One chip per kind of account the contacts live in, plus "All"; not shown when everything is in one place. */
@Composable
private fun AccountFilter(state: State, onIntent: (Intent) -> Unit) {
    val kinds = state.kinds
    if (kinds.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        FilterChip("All", state.filter == null) { onIntent(Intent.FilterSelected(null)) }
        kinds.forEach { kind -> FilterChip(ContactsHomeContract.label(kind),
            state.filter == kind) { onIntent(Intent.FilterSelected(kind)) } }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val fill = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val ink = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    Box(
        Modifier.heightIn(min = 48.dp).clip(AppShapes.chip).background(fill)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

@Composable
private fun TabContent(state: State, onIntent: (Intent) -> Unit) {
    val open: (ContactSummary) -> Unit = { onIntent(Intent.ContactTapped(it)) }
    when (state.tab) {
        Tab.FAVOURITES -> FavouriteContactsTab(state.byFilter(state.favourites), open)
        Tab.GROUPS -> GroupsTab(
            state.groups, state.openGroup, state.groupMembers, { onIntent(Intent.GroupOpened(it)) }, open
        )
        Tab.CONTACTS -> {
            val visible = remember(state.contacts, state.filter) { state.visible }
            val sections = remember(visible) { ContactPresentation.sections(visible) }
            val shown = if (state.searching) state.byFilter(state.results) else visible
            val sync = @Composable { SyncHint({ onIntent(Intent.AddAccountTapped) }) }
            when {
                !state.loaded && !state.searching -> Box(Modifier.fillMaxSize())
                shown.isEmpty() -> EmptyContacts(state.searching, { onIntent(Intent.AddTapped) }, { onIntent(Intent.AddAccountTapped) })
                state.searching -> FlatContactList(shown, open)
                else -> SectionedContactList(sections, open, footer = sync)
            }
        }
    }
}

@Composable
private fun HomeBar(tab: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        listOf(
            Triple(Tab.CONTACTS, "Contacts", R.drawable.baseline_person_24),
            Triple(Tab.FAVOURITES, "Favourites", R.drawable.ic_contacts_star_outline_24),
            Triple(Tab.GROUPS, "Groups", R.drawable.ic_contacts_label_24)
        ).forEach { (target, label, icon) ->
            NavigationBarItem(
                selected = tab == target, onClick = { onSelect(target) }, icon = { ContactIcon(icon) },
                label = { Text(label, style = TypeRole.caption, maxLines = 1) }
            )
        }
    }
}
