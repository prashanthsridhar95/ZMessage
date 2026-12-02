package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallBack
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.LocalResponsive
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Frequent
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Tab
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing

private val TileAvatar = 72.dp
private const val WIDE_COLUMNS = 3
private const val NARROW_COLUMNS = 2

/** How much of the page the empty illustration takes. */
private const val EMPTY_SHARE = 0.6f

/**
 * The Home tab, the people hub (docs/SUITE_DESIGN.md): the large "Phone" title, a persistent search field (contacts, calls and a typed number;
 * results replace the page below it, so there is no Search tab), then **Call back** (people who rang and were not answered: one tap calls, a
 * cross puts the card away), **Favourites** (a pebble grid: one tap calls, long press has the actions) and **Often called** in a tray. Starred
 * people are chosen in Zyke Contacts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeTab(state: State, onIntent: (Intent) -> Unit) {
    val list = rememberLazyListState()
    val query = state.searchQuery.trim()
    val gate = rememberSuiteEntrance()
    val subtitle = when {
        query.isNotEmpty() -> "Contacts, calls and numbers"
        state.callBacks.isNotEmpty() -> "${state.callBacks.size} to call back"
        else -> "Your people, one tap away"
    }
    PhoneFrame(
        "Phone", subtitle, list,
        actions = {
            if (state.contactsReady) SuiteGlyphButton(SuiteIcons.People, "Open Zyke Contacts", { onIntent(Intent.OpenContactsApp) })
            PhoneMenu(onIntent)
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
                        state.searchQuery, { onIntent(Intent.SearchQuery(it)) }, "Search people or calls",
                        Modifier.padding(bottom = Spacing.sm)
                    )
                }
            }
            if (state.demo) item(key = "demo") { DemoNote(Modifier.padding(horizontal = SuiteMetrics.gutter)) }
            if (query.isNotEmpty()) searchResults(state, query, onIntent) else homeSections(state, gate, onIntent)
        }
    }
}

private fun LazyListScope.homeSections(state: State, gate: EnterGate, onIntent: (Intent) -> Unit) {
    val gutter = Modifier.padding(horizontal = SuiteMetrics.gutter)
    val empty = state.favourites.isEmpty() && state.frequent.isEmpty() && state.callBacks.isEmpty()
    if (state.callBacks.isNotEmpty()) {
        item(key = "callbacks") {
            SuiteTray(gutter.suiteEnter(gate, 0).then(itemMotion()), title = "Call back") {
                PhoneRowsIn(state.callBacks) { callBack -> CallBackRow(callBack, state, onIntent) }
            }
        }
    }
    if (state.favourites.isNotEmpty()) {
        item(key = "favourites") { FavouriteGrid(state.favourites, Modifier.suiteEnter(gate, 1), onIntent) }
    }
    if (state.frequent.isNotEmpty()) {
        item(key = "frequent") {
            SuiteTray(gutter.suiteEnter(gate, 2), title = "Often called") {
                PhoneRowsIn(state.frequent) { row -> FrequentRow(row, onIntent) }
            }
        }
    }
    if (!state.access.canReadLog) item(key = "log") { LogNudge(gutter.suiteEnter(gate, 3), onIntent) }
    if (empty) {
        item(key = "empty") {
            SuiteEmptyState(
                "Your people live here",
                "Star people in Zyke Contacts. The numbers you call most, and anyone you missed, appear here on their own.",
                SuiteArt.People, Modifier.fillParentMaxHeight(EMPTY_SHARE),
                actionLabel = if (state.contactsReady) "Open Zyke Contacts" else null,
                onAction = if (state.contactsReady) ({ onIntent(Intent.OpenContactsApp) }) else null
            )
        }
    }
}

/** One person to call back: their name and when they rang (in the danger tone with the missed glyph and the word), a call button and a cross. */
@Composable
private fun CallBackRow(callBack: CallBack, state: State, onIntent: (Intent) -> Unit) {
    val contact = SuiteLinks.numberKey(callBack.number)?.let { state.recents.contacts[it] }
    val name = contact?.displayName ?: callBack.name ?: callBack.number
    val time = timeText(callBack.newestMillis)
    val times = if (callBack.missed > 1) "${callBack.missed} missed" else "Missed"
    val spoken = (if (callBack.missed > 1) "$times calls" else "$times call") + " from $name, $time"
    val spec = RowSpec(
        title = name, subtitle = "$times · $time", spoken = spoken, avatarName = contact?.displayName ?: callBack.name,
        contact = contact, clickLabel = "Call back $name", longClickLabel = "More actions", missed = true,
        subtitleIcon = callGlyph(CallType.MISSED)
    )
    PhonePersonRow(
        spec, onClick = { onIntent(Intent.Call(callBack.number)) },
        onLongClick = { onIntent(Intent.Menu(Target(callBack.number, contact?.displayName ?: callBack.name, contact))) },
        trailing = {
            if (state.canCall) PhoneCallButton(name) { onIntent(Intent.Call(callBack.number)) }
            SuiteGlyphButton(
                R.drawable.baseline_close_24, "Dismiss call back from $name", { onIntent(Intent.DismissCallBack(callBack.newestId)) },
                tint = SuiteTheme.colors.muted
            )
        }
    )
}

/** Without the call log, Home cannot say who to call back: a quiet tray explains and opens History, which asks. */
@Composable
private fun LogNudge(modifier: Modifier, onIntent: (Intent) -> Unit) {
    SuiteTray(modifier, title = "Recent calls") {
        Text(
            "Allow the call log to see who you missed and who you call most.",
            Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), style = SuiteType.body, color = SuiteTheme.colors.muted
        )
        SuiteActionButton(
            "Set up", { onIntent(Intent.SelectTab(Tab.HISTORY)) },
            Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
            style = SuiteActionStyle.Secondary
        )
    }
}

/** The starred people as big tiles, three across (two on a narrow phone or at large text), the last row padded so tiles keep one width. */
@Composable
private fun FavouriteGrid(favourites: List<ContactSummary>, modifier: Modifier, onIntent: (Intent) -> Unit) {
    val columns = if (LocalResponsive.current.stackRows) NARROW_COLUMNS else WIDE_COLUMNS
    Column(modifier.padding(horizontal = SuiteMetrics.gutter), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Favourites", Modifier.padding(start = Spacing.sm), style = SuiteType.overline, color = SuiteTheme.colors.accentInk,
            maxLines = 1
        )
        favourites.chunked(columns).forEach { chunk ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                chunk.forEach { contact -> FavouriteTile(contact, Modifier.weight(1f), onIntent) }
                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavouriteTile(contact: ContactSummary, modifier: Modifier, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val number = contact.primaryNumber
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Column(
        modifier
            .pressFeedback(source, pressedScale = Motion.CARD_PRESSED_SCALE)
            .clip(AppShapes.card)
            .background(colors.tray)
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, role = Role.Button,
                onClickLabel = if (number != null) "Call ${contact.displayName}" else "Open ${contact.displayName}",
                onClick = { onIntent(if (number != null) Intent.Call(number) else Intent.OpenContact(contact)) },
                onLongClickLabel = "More actions",
                onLongClick = {
                    haptics.longPress()
                    onIntent(if (number != null) Intent.Menu(Target(number, contact.displayName, contact)) else Intent.OpenContact(contact))
                }
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.lg)
            .clearAndSetSemantics { contentDescription = "${contact.displayName}, ${number ?: "no number"}" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PhoneAvatar(contact.displayName, contact.id, contact.hasPhoto, size = TileAvatar)
        Text(
            contact.displayName.substringBefore(' '), Modifier.padding(top = Spacing.sm), style = SuiteType.title,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
        Text(
            number ?: "No number", style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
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
        onLongClick = {
            onIntent(if (number != null) Intent.Menu(Target(number, contact.displayName, contact)) else Intent.OpenContact(contact))
        },
        trailing = if (number != null) ({ PhoneCallButton(contact.displayName) { onIntent(Intent.Call(number)) } }) else null
    )
}

@Composable
private fun FrequentRow(row: Frequent, onIntent: (Intent) -> Unit) {
    val title = row.name ?: row.number
    val spec = RowSpec(
        title = title, subtitle = "${row.count} calls", spoken = "$title, ${row.count} calls", avatarName = row.name,
        contact = row.contact, clickLabel = "Call $title", longClickLabel = "More actions"
    )
    PhonePersonRow(
        spec, onClick = { onIntent(Intent.Call(row.number)) },
        onLongClick = { onIntent(Intent.Menu(Target(row.number, row.name, row.contact))) },
        trailing = { PhoneCallButton(title) { onIntent(Intent.Call(row.number)) } }
    )
}
