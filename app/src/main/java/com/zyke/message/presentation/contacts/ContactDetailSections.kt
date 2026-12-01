package com.zyke.message.presentation.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole
import java.text.DateFormat
import java.util.Date

/** A titled card of the detail page; the rows inside are laid out by the caller. */
@Composable
internal fun DetailCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FintechCard(modifier) {
        Text(title, style = TypeRole.section, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(bottom = Spacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) { content() }
    }
}

/** One number with its kind and the three quick actions: call, message, WhatsApp. Every action names the person and the number's kind. */
@Composable
internal fun PhoneRow(name: String, phone: ContactPhone, onCall: () -> Unit, onMessage: () -> Unit, onWhatsApp: () -> Unit) {
    val label = ContactFormat.phoneLabel(phone)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(phone.number, style = TypeRole.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Caption(if (phone.primary) "$label, default" else label)
        }
        ContactAction(R.drawable.ic_contacts_call_24, "Call $name on $label", onCall)
        ContactAction(R.drawable.baseline_message_24, "Message $name on $label", onMessage)
        ContactAction(R.drawable.ic_contacts_chat_24, "WhatsApp $name on $label", onWhatsApp)
    }
}

@Composable
internal fun NumbersCard(contact: Contact, onIntent: (ContactDetailContract.Intent) -> Unit) {
    if (contact.phones.isEmpty()) return
    DetailCard("Phone") {
        contact.phones.forEach { phone ->
            PhoneRow(
                contact.displayName, phone,
                { onIntent(ContactDetailContract.Intent.CallTapped(phone.number)) },
                { onIntent(ContactDetailContract.Intent.MessageTapped(phone.number)) },
                { onIntent(ContactDetailContract.Intent.WhatsAppTapped(phone.number)) }
            )
        }
    }
}

@Composable
internal fun EmailsCard(contact: Contact, onIntent: (ContactDetailContract.Intent) -> Unit) {
    if (contact.emails.isEmpty()) return
    DetailCard("Email") {
        contact.emails.forEach { email ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClickLabel = "Write to ${email.address}") {
                    onIntent(ContactDetailContract.Intent.EmailTapped(email.address))
                },
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
            ) {
                ContactIcon(R.drawable.ic_contacts_email_24)
                Column(Modifier.weight(1f)) {
                    Text(email.address, style = TypeRole.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Caption(ContactFormat.emailLabel(email))
                }
            }
        }
    }
}

/** Birthday, other dates, addresses, websites: facts with a label, no action. */
@Composable
internal fun AboutCard(contact: Contact) {
    val rows = buildList {
        contact.organization?.let { add(Triple(R.drawable.ic_contacts_business_24, it, "Organisation")) }
        contact.birthday?.let { add(Triple(R.drawable.ic_contacts_cake_24, ContactFormat.date(it), "Birthday")) }
        contact.events.forEach { add(Triple(R.drawable.baseline_event_24, ContactFormat.date(it.date), ContactFormat.eventLabel(it))) }
        contact.addresses.forEach { add(Triple(R.drawable.ic_place_24, it.formatted, it.label ?: "Address")) }
        contact.websites.forEach { add(Triple(R.drawable.ic_contacts_link_24, it, "Website")) }
        contact.note?.let { add(Triple(R.drawable.ic_contacts_notes_24, it, "Notes")) }
    }
    if (rows.isEmpty()) return
    DetailCard("About") {
        rows.forEach { (icon, text, label) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                verticalAlignment = Alignment.CenterVertically) {
                ContactIcon(icon)
                Column(Modifier.weight(1f)) {
                    Text(text, style = TypeRole.body, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    Caption(label)
                }
            }
        }
    }
}

/** The last calls with this number (from the call log, when its permission is granted) and the way to Zyke Message. */
@Composable
internal fun ActivityCard(contact: Contact, calls: List<CallLogEntry>, onMessages: () -> Unit) {
    if (calls.isEmpty() && contact.primaryNumber == null) return
    DetailCard("Recent") {
        calls.forEach { entry ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(CallFormat.summary(entry), Modifier.weight(1f), style = TypeRole.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Caption(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.dateMillis)))
            }
        }
        if (contact.primaryNumber != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button,
                    onClickLabel = "Open messages with ${contact.displayName}", onClick = onMessages),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
            ) {
                ContactIcon(R.drawable.baseline_message_24)
                Text("Messages with ${contact.displayName}", Modifier.weight(1f), style = TypeRole.body, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Where the contact is saved, and the honest note about syncing. */
@Composable
internal fun AccountsCard(contact: Contact, onAddAccount: () -> Unit) {
    DetailCard("Saved in") {
        val places = contact.accounts.map { it.title }.distinct().ifEmpty { listOf("On this phone") }
        places.forEach { Text(it, style = TypeRole.body, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Caption("Your Google contacts sync through your phone's accounts.", Modifier.padding(top = Spacing.xs), maxLines = 3)
        AppButton("Add a Google account", onAddAccount, style = ButtonStyle.TEXT)
    }
}
