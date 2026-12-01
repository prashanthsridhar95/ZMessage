package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactDetailContract.Intent
import com.zyke.message.presentation.contacts.ContactDetailContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing

/** One contact as a page: the person, the quick actions, then a card each for numbers, emails, details, recent activity and accounts. */
@Composable
fun ContactDetailScreen(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val contact = state.contact
    AppPage(title = contact?.displayName?.ifEmpty { "Contact" } ?: "Contact", onBack = onBack,
        actions = { if (contact != null) DetailActions(contact, onIntent) }) {
        when {
            contact != null -> DetailBody(contact, state, onIntent)
            state.notFound -> EmptyState("This contact is gone", "It may have been deleted or merged in another app.",
                icon = R.drawable.baseline_person_24)
        }
    }
    if (state.confirmDelete && contact != null) {
        ConfirmDialog(
            title = "Delete ${contact.displayName.ifEmpty { "this contact" }}?",
            body = "It is removed from this phone and from the account it is saved in. You can undo this right after.",
            confirmLabel = "Delete", onConfirm = { onIntent(Intent.DeleteConfirmed) }, onDismiss = { onIntent(Intent.DeleteDismissed) }
        )
    }
}

@Composable
private fun RowScope.DetailActions(contact: Contact, onIntent: (Intent) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    ContactAction(
        if (contact.starred) R.drawable.ic_contacts_star_24 else R.drawable.ic_contacts_star_outline_24,
        if (contact.starred) "Remove from favourites" else "Add to favourites", { onIntent(Intent.StarTapped) }
    )
    ContactAction(R.drawable.ic_edit_24, "Edit contact", { onIntent(Intent.EditTapped) })
    Box {
        ContactAction(R.drawable.ic_more_vert_24, "More", { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; onIntent(Intent.ShareTapped) })
            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onIntent(Intent.DeleteTapped) })
        }
    }
}

@Composable
private fun DetailBody(contact: Contact, state: State, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Hero(contact)
        QuickActions(contact, onIntent)
        NumbersCard(contact, onIntent)
        EmailsCard(contact, onIntent)
        AboutCard(contact)
        ActivityCard(contact, state.recentCalls) { contact.primaryNumber?.let { onIntent(Intent.MessageTapped(it)) } }
        AccountsCard(contact) { onIntent(Intent.AddAccountTapped) }
        AppButton("Delete contact", { onIntent(Intent.DeleteTapped) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
    }
}

@Composable
private fun Hero(contact: Contact) {
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.md), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        ContactAvatar(contact.displayName, contact.id, contact.hasPhoto, 104.dp, thumbnail = false)
        Text(
            contact.displayName.ifEmpty { "No name" }, Modifier.padding(top = Spacing.sm).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        contact.organization?.let { Caption(it, maxLines = 2, textAlign = TextAlign.Center) }
    }
}

/** Call, Message and WhatsApp for the number to use first; equal-width buttons that stack on a narrow phone or at large text. */
@Composable
private fun QuickActions(contact: Contact, onIntent: (Intent) -> Unit) {
    val number = contact.primaryNumber ?: return
    ResponsiveRow(Modifier.fillMaxWidth(), spacing = Spacing.sm) {
        AppButton("Call", { onIntent(Intent.CallTapped(number)) }, Modifier.cell(), size = ButtonSize.REGULAR)
        AppButton("Message", { onIntent(Intent.MessageTapped(number)) }, Modifier.cell(), style = ButtonStyle.TONAL)
        AppButton("WhatsApp", { onIntent(Intent.WhatsAppTapped(number)) }, Modifier.cell(), style = ButtonStyle.TONAL)
    }
}
