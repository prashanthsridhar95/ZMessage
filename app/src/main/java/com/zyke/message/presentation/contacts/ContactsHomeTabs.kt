package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactGroup
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TileAvatar = 72.dp
private val GroupBadge = 44.dp
private val WideScreen = 600.dp
private const val NARROW_COLUMNS = 2
private const val WIDE_COLUMNS = 3

/** The padding of a tab's list: under the large title, clear of the bottom bar, with the suite's gutter. */
@Composable
private fun tabPadding(): PaddingValues = PaddingValues(
    top = suiteTopInset(subtitle = true), bottom = suiteBottomInset(), start = SuiteMetrics.gutter, end = SuiteMetrics.gutter
)

/** An empty tab: the illustration, one line and why, centred in the room between the title and the bar. */
@Composable
private fun CenteredEmpty(title: String, body: String) {
    Box(
        Modifier.fillMaxSize().padding(top = suiteTopInset(subtitle = true), bottom = suiteBottomInset()),
        contentAlignment = Alignment.Center
    ) {
        SuiteEmptyState(title, body, SuiteArt.People)
    }
}

/**
 * The Favourites tab: each starred person is a tile (a big pebble, the name, the number), two to a row (three on a wide screen) with equal tiles.
 * Empty it is a calm page that says how to fill it. [list] is hoisted so the large title follows the scroll.
 */
@Composable
internal fun FavouritesTab(favourites: List<ContactSummary>, onOpen: (ContactSummary) -> Unit, list: LazyListState) {
    if (favourites.isEmpty()) {
        CenteredEmpty("No favourites yet", "Star a contact and it appears here, one tap away.")
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= WideScreen) WIDE_COLUMNS else NARROW_COLUMNS
        val rows = remember(favourites, columns) { favourites.chunked(columns) }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = tabPadding(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            items(rows, key = { it.first().id }, contentType = { "tiles" }) { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    row.forEach { person -> FavouriteTile(person, { onOpen(person) }, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun FavouriteTile(person: ContactSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val name = person.displayName.ifEmpty { "No name" }
    Column(
        modifier.clip(AppShapes.card).background(colors.tray)
            .clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onClick).padding(Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        ContactAvatar(person.displayName, person.id, person.hasPhoto, TileAvatar, thumbnail = false)
        Text(
            name, Modifier.padding(top = Spacing.sm), style = SuiteType.title, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val number = person.primaryNumber
        if (number != null) Text(number, style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The Groups tab: the labels of the person's accounts, each with how many contacts it holds, as one stack of rows; opening one lists its members. */
@Composable
internal fun GroupsTab(groups: List<ContactGroup>, onOpen: (ContactGroup) -> Unit, list: LazyListState) {
    if (groups.isEmpty()) {
        CenteredEmpty("No groups yet", "The labels from your Google Contacts show up here once your account has synced.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = tabPadding()) {
        itemsIndexed(groups, key = { _, group -> group.id }, contentType = { _, _ -> "group" }) { index, group ->
            GroupRow(group, { onOpen(group) }, stackShape(index, groups.size), divider = index > 0)
        }
    }
}

@Composable
private fun GroupRow(group: ContactGroup, onClick: () -> Unit, shape: Shape, divider: Boolean) {
    val colors = SuiteTheme.colors
    Column(Modifier.fillMaxWidth().clip(shape).background(colors.tray)) {
        if (divider) SuiteLedger(inset = SuiteMetrics.gutter + GroupBadge + Spacing.lg)
        Row(
            Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.lg)
                .clickable(role = Role.Button, onClickLabel = "Open ${group.title}", onClick = onClick)
                .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(GroupBadge).clip(PebbleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
                SuiteIcon(SuiteIcons.Labels, tint = colors.accentInk)
            }
            Column(Modifier.weight(1f)) {
                Text(group.title, style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (group.memberCount == 1) "1 contact" else "${group.memberCount} contacts", style = SuiteType.caption,
                    color = colors.muted, maxLines = 1
                )
            }
            SuiteIcon(SuiteIcons.Chevron, tint = colors.muted, size = IconSize.md)
        }
    }
}

/** The people of one group, A to Z like the main list; the sections are computed off the main thread. */
@Composable
internal fun GroupMembers(group: ContactGroup, members: List<ContactSummary>, onOpen: (ContactSummary) -> Unit, list: LazyListState) {
    val computed by produceState<ContactSections?>(null, members) {
        value = withContext(Dispatchers.Default) { ContactPresentation.sections(members) }
    }
    val sections = computed
    if (members.isEmpty() && group.memberCount == 0) {
        CenteredEmpty("Nobody has this label", "Add the label to a contact in Google Contacts and it shows up here.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = tabPadding()) {
        if (sections != null) contactSections(sections, onOpen)
    }
}
