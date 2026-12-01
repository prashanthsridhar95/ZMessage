package com.zyke.message.presentation.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactGroup
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing

/** The Favourites tab: starred contacts as big avatars, one tap to open. */
@Composable
fun FavouritesTab(favourites: List<ContactSummary>, onOpen: (ContactSummary) -> Unit, modifier: Modifier = Modifier) {
    if (favourites.isEmpty()) {
        Column(modifier.fillMaxSize().padding(Spacing.lg)) {
            EmptyState(
                title = "No favourites yet", body = "Star a contact and it appears here, one tap away.",
                icon = R.drawable.ic_contacts_star_outline_24
            )
        }
        return
    }
    LazyVerticalGrid(
        GridCells.Adaptive(96.dp), modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        items(favourites, key = { it.id }) { person ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button,
                    onClickLabel = "Open ${person.displayName}") { onOpen(person) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                ContactAvatar(person.displayName, person.id, person.hasPhoto, 72.dp, thumbnail = false)
                Text(
                    person.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** The Groups tab: the labels of the person's accounts with how many contacts each holds; opening one lists its members. */
@Composable
fun GroupsTab(
    groups: List<ContactGroup>,
    openGroup: ContactGroup?,
    members: List<ContactSummary>,
    onOpenGroup: (ContactGroup) -> Unit,
    onOpenContact: (ContactSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        openGroup != null -> SectionedContactList(remember(members) { ContactPresentation.sections(members) }, onOpenContact, modifier)
        groups.isEmpty() -> Column(modifier.fillMaxSize().padding(Spacing.lg)) {
            EmptyState(
                title = "No groups yet",
                body = "Groups are the labels you make in Google Contacts. They show up here once your Google account has synced.",
                icon = R.drawable.ic_contacts_label_24
            )
        }
        else -> LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.xxl)) {
            items(groups.size, key = { groups[it].id }) { index -> GroupRow(groups[index]) { onOpenGroup(groups[index]) } }
        }
    }
}

@Composable
private fun GroupRow(group: ContactGroup, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClickLabel = "Open ${group.title}", onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
    ) {
        ContactIcon(R.drawable.ic_contacts_label_24)
        Column(Modifier.weight(1f)) {
            Text(group.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Caption(if (group.memberCount == 1) "1 contact" else "${group.memberCount} contacts")
        }
    }
}

/** What the list shows when nothing is there: no contacts at all, or nothing for the account filter or the search. */
@Composable
fun EmptyContacts(searching: Boolean, onAdd: () -> Unit, onAddAccount: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        EmptyState(
            title = if (searching) "No one found" else "No contacts here yet",
            body = if (searching) "Try a name, a number, an email or an organisation." else
                "Add a contact, or add your Google account in your phone's settings to bring yours over.",
            icon = R.drawable.baseline_person_24,
            actionLabel = if (searching) null else "Add a contact",
            onAction = if (searching) null else onAdd
        )
        if (!searching) AppButton("Add a Google account", onAddAccount, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
    }
}

/** The line under the list that says where Google contacts come from, with the way to add an account. */
@Composable
fun SyncHint(onAddAccount: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Caption("Your Google contacts sync through your phone's accounts.", maxLines = 3)
        AppButton("Add a Google account", onAddAccount, style = ButtonStyle.TEXT)
    }
}
