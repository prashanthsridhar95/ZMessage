package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.domain.contacts.ContactGroup
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.AppBottomBar
import com.zyke.message.presentation.common.BarHost
import com.zyke.message.presentation.common.BottomBarItem
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactsHomeContract.Intent
import com.zyke.message.presentation.contacts.ContactsHomeContract.State
import com.zyke.message.presentation.contacts.ContactsHomeContract.Tab
import com.zyke.message.presentation.suite.SuiteFab
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTabSwap
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.aboveBar
import com.zyke.message.presentation.suite.rememberSuiteCollapse

private val barItems = listOf(
    BottomBarItem("Contacts", SuiteIcons.People),
    BottomBarItem("Favourites", SuiteIcons.Star, SuiteIcons.StarOutline),
    BottomBarItem("Groups", SuiteIcons.Labels)
)

/**
 * The home of Zyke Contacts, in the suite's language: the permission gate until contacts may be read, then the large collapsing title over one of
 * three pages (the A to Z list with search, the favourites, the groups), the bottom bar (Zyke Message's own) and, on the list, the new-contact button. A group that is
 * open takes the page and gets a Back in the title.
 */
@Composable
fun ContactsHomeScreen(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(SuiteTheme.colors.paper)) {
        if (state.granted) {
            HomeBody(state, onIntent)
        } else {
            ContactsGate(state.permission, { onIntent(Intent.ContinueTapped) }, { onIntent(Intent.OpenSettingsTapped) })
        }
    }
}

/** The page number of an open group, after the three tabs. */
private const val GROUP_PAGE = 3

@Composable
private fun HomeBody(state: State, onIntent: (Intent) -> Unit) {
    val contactsList = rememberLazyListState()
    val favouritesList = rememberLazyListState()
    val groupsList = rememberLazyListState()
    val group = state.openGroup
    val membersList = key(group?.id) { rememberLazyListState() }
    val active = when {
        group != null -> membersList
        state.tab == Tab.CONTACTS -> contactsList
        state.tab == Tab.FAVOURITES -> favouritesList
        else -> groupsList
    }
    val collapse = rememberSuiteCollapse(active, subtitle = true)
    val open: (ContactSummary) -> Unit = { onIntent(Intent.ContactTapped(it)) }
    val count = remember(state.contacts, state.filter) { state.visible.size }
    // The same bar as Zyke Message's, floating over the lists; it steps aside while searching so the list has the height above the keyboard.
    val bar: (@Composable () -> Unit)? = if (state.searching) null else {
        { AppBottomBar(barItems, state.tab.ordinal, { onIntent(Intent.TabSelected(Tab.entries[it])) }) }
    }
    BarHost(bar) {
        Box(Modifier.fillMaxSize()) {
            SuiteTabSwap(if (group != null) GROUP_PAGE else state.tab.ordinal, { it }, Modifier.fillMaxSize()) { page ->
                when (page) {
                    GROUP_PAGE -> if (group != null) GroupMembers(group, state.groupMembers, open, membersList)
                    Tab.CONTACTS.ordinal -> ContactsTab(state, onIntent, contactsList)
                    Tab.FAVOURITES.ordinal -> FavouritesTab(state.byFilter(state.favourites), open, favouritesList)
                    else -> GroupsTab(state.groups, { onIntent(Intent.GroupOpened(it)) }, groupsList)
                }
            }
            HomeHeader(state, group, count, collapse, onIntent)
            if (state.tab == Tab.CONTACTS && group == null && !state.searching) {
                NewContactButton(contactsList) { onIntent(Intent.AddTapped) }
            }
        }
    }
}

/** The large title: the page's name and how many people it holds, a Back while a group is open, and the menu on the list. */
@Composable
private fun BoxScope.HomeHeader(state: State, group: ContactGroup?, count: Int, collapse: () -> Float, onIntent: (Intent) -> Unit) {
    val title = when {
        group != null -> group.title
        state.tab == Tab.CONTACTS -> "Contacts"
        state.tab == Tab.FAVOURITES -> "Favourites"
        else -> "Groups"
    }
    val subtitle = when {
        group != null -> countText(group.memberCount, "contact")
        state.tab == Tab.CONTACTS -> if (count == 1) "1 person" else "$count people"
        state.tab == Tab.FAVOURITES -> countText(state.byFilter(state.favourites).size, "person", "people")
        else -> countText(state.groups.size, "group")
    }
    SuiteTopBar(
        title, collapse, Modifier.align(Alignment.TopCenter), subtitle = subtitle,
        onBack = if (group != null) ({ onIntent(Intent.GroupClosed) }) else null
    ) {
        if (state.tab == Tab.CONTACTS && group == null) MoreMenu(onIntent)
    }
}

private fun countText(count: Int, one: String, many: String = "${one}s"): String = if (count == 1) "1 $one" else "$count $many"

@Composable
private fun MoreMenu(onIntent: (Intent) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        SuiteGlyphButton(SuiteIcons.More, "More", { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Find duplicates") }, onClick = { menu = false; onIntent(Intent.DuplicatesTapped) })
            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onIntent(Intent.SettingsTapped) })
        }
    }
}

/** The new-contact button: the accent pill above the dock, which shrinks to its glyph once the list has scrolled. */
@Composable
private fun BoxScope.NewContactButton(list: LazyListState, onClick: () -> Unit) {
    val atTop by remember(list) { derivedStateOf { list.firstVisibleItemIndex == 0 } }
    SuiteFab("New contact", SuiteIcons.AddPerson, onClick, Modifier.align(Alignment.BottomEnd).aboveBar(), expanded = atTop)
}
