package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.LocalResponsive
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Frequent
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing

private val TileAvatar = 72.dp
private const val WIDE_COLUMNS = 3
private const val NARROW_COLUMNS = 2

/**
 * The Favourites tab: a large pebble grid of starred people (one tap calls, long press opens the actions) and, in a tray under it, the numbers
 * called most with a call button each. Starred people are chosen in Zyke Contacts.
 */
@Composable
internal fun FavouritesTab(state: State, onIntent: (Intent) -> Unit) {
    val list = rememberLazyListState()
    val subtitle = if (state.favourites.isEmpty() && state.frequent.isEmpty()) "Nobody starred yet" else "Starred people, one tap away"
    PhoneFrame("Favourites", subtitle, list, actions = { PhoneMenu(onIntent) }) {
        if (state.favourites.isEmpty() && state.frequent.isEmpty()) {
            Box(Modifier.phoneStaticPage(), contentAlignment = Alignment.Center) {
                SuiteEmptyState(
                    "No favourites yet",
                    "Star people in Zyke Contacts. The numbers you call most appear here on their own.",
                    SuiteArt.People,
                    actionLabel = if (state.contactsReady) "Open Zyke Contacts" else null,
                    onAction = if (state.contactsReady) ({ onIntent(Intent.OpenContactsApp) }) else null
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(), list,
                contentPadding = PaddingValues(top = phoneListTop(), bottom = suiteBottomInset()),
                verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
            ) {
                item(key = "travel") { Spacer(Modifier.height(phoneTitleTravel())) }
                if (state.demo) item(key = "demo") { DemoNote(Modifier.padding(horizontal = SuiteMetrics.gutter)) }
                if (state.favourites.isNotEmpty()) item(key = "grid") { FavouriteGrid(state.favourites, onIntent) }
                if (state.frequent.isNotEmpty()) {
                    item(key = "frequent") {
                        SuiteTray(Modifier.padding(horizontal = SuiteMetrics.gutter), title = "Often called") {
                            PhoneRowsIn(state.frequent) { row -> FrequentRow(row, onIntent) }
                        }
                    }
                }
            }
        }
    }
}

/** The starred people as big tiles, three across (two on a narrow phone or at large text), the last row padded so tiles keep one width. */
@Composable
private fun FavouriteGrid(favourites: List<ContactSummary>, onIntent: (Intent) -> Unit) {
    val columns = if (LocalResponsive.current.stackRows) NARROW_COLUMNS else WIDE_COLUMNS
    Column(Modifier.padding(horizontal = SuiteMetrics.gutter), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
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
