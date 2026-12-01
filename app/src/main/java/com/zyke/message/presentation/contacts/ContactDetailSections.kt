package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

private const val DISCLOSURE_OPEN_DEGREES = 90f
private const val ABOUT_LINES = 6

/** A row of a tray: a glyph in the accent, a title and the quiet line under it. Give [modifier] a `tappable` to make the whole row a button. */
@Composable
private fun DetailRow(icon: Int, title: String, caption: String?, modifier: Modifier = Modifier, lines: Int = ABOUT_LINES) {
    Row(
        modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(icon, tint = SuiteTheme.colors.accentInk)
        Column(Modifier.weight(1f)) {
            Text(title, style = SuiteType.body, maxLines = lines, overflow = TextOverflow.Ellipsis)
            if (caption != null) Text(caption, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 2)
        }
    }
}

/**
 * One number, written once, with its kind and three different actions each with its own glyph and word: Call (a handset), SMS (a square bubble with
 * dots) and WhatsApp (a round bubble with a handset, labelled in words). Each says the person and the number's kind to a screen reader.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneBlock(name: String, phone: ContactPhone, onCall: () -> Unit, onMessage: () -> Unit, onWhatsApp: () -> Unit) {
    val label = ContactFormat.phoneLabel(phone)
    Column(Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.md)) {
        Text(phone.number, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (phone.primary) "$label, default" else label, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1)
        FlowRow(
            Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            SuiteActionChip("Call", SuiteIcons.Call, onCall, description = "Call $name on $label")
            SuiteActionChip("SMS", SuiteIcons.Sms, onMessage, description = "Send an SMS to $name on $label")
            SuiteActionChip("WhatsApp", SuiteIcons.Chat, onWhatsApp, description = "WhatsApp $name on $label")
        }
    }
}

/** The numbers, each once: two spellings of one number ("+91 90036 13030", "+919003613030") are one number, the default one kept. */
@Composable
internal fun NumbersTray(contact: Contact, onIntent: (ContactDetailContract.Intent) -> Unit) {
    val phones = remember(contact.phones) { ContactPresentation.distinctPhones(contact.phones) }
    if (phones.isEmpty()) return
    SuiteTray(title = "Phone") {
        phones.forEachIndexed { index, phone ->
            if (index > 0) SuiteLedger(inset = SuiteMetrics.gutter)
            PhoneBlock(
                contact.displayName, phone,
                { onIntent(ContactDetailContract.Intent.CallTapped(phone.number)) },
                { onIntent(ContactDetailContract.Intent.MessageTapped(phone.number)) },
                { onIntent(ContactDetailContract.Intent.WhatsAppTapped(phone.number)) }
            )
        }
    }
}

@Composable
internal fun EmailsTray(contact: Contact, onIntent: (ContactDetailContract.Intent) -> Unit) {
    if (contact.emails.isEmpty()) return
    SuiteTray(title = "Email") {
        contact.emails.forEach { email ->
            DetailRow(
                SuiteIcons.Email, email.address, ContactFormat.emailLabel(email),
                Modifier.tappable(
                    { onIntent(ContactDetailContract.Intent.EmailTapped(email.address)) }, onClickLabel = "Write to ${email.address}"
                ),
                lines = 1
            )
        }
    }
}

/** The birthday and the other dates, each with how soon it comes round when that is within a month ("Birthday, in 12 days"). */
@Composable
internal fun DatesTray(contact: Contact) {
    val today = remember { LocalDate.now() }
    val rows = buildList {
        contact.birthday?.let { add(Triple(SuiteIcons.Cake, it, "Birthday")) }
        contact.events.forEach { add(Triple(SuiteIcons.Event, it.date, ContactFormat.eventLabel(it))) }
    }
    if (rows.isEmpty()) return
    SuiteTray(title = "Dates") {
        rows.forEach { (icon, date, label) ->
            val soon = ContactFormat.untilNext(date, today)
            DetailRow(icon, ContactFormat.date(date), if (soon == null) label else "$label, ${soon.replaceFirstChar { it.lowercase() }}")
        }
    }
}

/** Organisation, addresses, websites and notes: facts with a label, no action. */
@Composable
internal fun AboutTray(contact: Contact) {
    val rows = buildList {
        contact.organization?.let { add(Triple(SuiteIcons.Business, it, "Organisation")) }
        contact.addresses.forEach { add(Triple(SuiteIcons.Place, it.formatted, it.label ?: "Address")) }
        contact.websites.forEach { add(Triple(SuiteIcons.Link, it, "Website")) }
        contact.note?.let { add(Triple(SuiteIcons.Notes, it, "Notes")) }
    }
    if (rows.isEmpty()) return
    SuiteTray(title = "About") {
        rows.forEach { (icon, text, label) -> DetailRow(icon, text, label) }
    }
}

/** The last calls with this person (from the call log, when its permission is granted): the kind in words, when, how long, and a call-back button. */
@Composable
internal fun RecentCallsTray(contact: Contact, calls: List<CallLogEntry>, onCall: (String) -> Unit) {
    if (calls.isEmpty()) return
    val name = contact.displayName.ifEmpty { "this contact" }
    SuiteTray(title = "Recent calls") {
        calls.forEachIndexed { index, entry ->
            if (index > 0) SuiteLedger(inset = SuiteMetrics.gutter)
            val missed = entry.type == CallType.MISSED
            Row(
                Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).padding(start = SuiteMetrics.gutter, end = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = Spacing.sm)) {
                    Text(
                        CallFormat.summary(entry), style = SuiteType.body,
                        color = if (missed) SuiteTheme.colors.danger else Color.Unspecified, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.dateMillis)),
                        style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1
                    )
                }
                SuiteGlyphButton(SuiteIcons.Call, "Call $name back", { onCall(entry.number) }, tint = SuiteTheme.colors.accentInk)
            }
        }
    }
}

/** The way to the conversation in Zyke Message: one row in a tray of its own (the messages themselves live in that app). */
@Composable
internal fun MessagesTray(contact: Contact, onMessages: () -> Unit) {
    if (contact.primaryNumber == null) return
    val name = contact.displayName.ifEmpty { "this contact" }
    SuiteTray(title = "Messages") {
        DetailRow(
            SuiteIcons.Sms, "Messages with $name", "Open the conversation in Zyke Message",
            Modifier.tappable(onMessages, onClickLabel = "Open messages with $name"), lines = 2
        )
    }
}

/**
 * Where the contact is saved, in one quiet line: the Google account or the phone itself. The sync accounts of other apps (WhatsApp, 3CX, Meet) are not
 * shown until the person opens the disclosure, together with the honest note about syncing and the way to add a Google account.
 */
@Composable
internal fun SavedInRow(contact: Contact, onAddAccount: () -> Unit) {
    val saved = remember(contact.accounts) { ContactPresentation.savedIn(contact.accounts) }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SAVED IN", style = SuiteType.overline, color = SuiteTheme.colors.muted, maxLines = 1)
                Text(saved.shown.joinToString(", "), style = SuiteType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Disclosure(if (saved.hasOthers) "+${saved.others.size} apps" else "About sync", open) { open = !open }
        }
        if (open) {
            saved.others.forEach {
                Text(it, Modifier.padding(top = Spacing.xs), style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1)
            }
            Text(
                "Your Google contacts sync through your phone's accounts.", Modifier.padding(top = Spacing.xs), style = SuiteType.caption,
                color = SuiteTheme.colors.muted, maxLines = 3
            )
            SuiteActionButton("Add a Google account", onAddAccount, style = SuiteActionStyle.Quiet)
        }
    }
}

/** The small pill that opens and closes a quiet section; its chevron turns and a screen reader hears whether it is open. */
@Composable
private fun Disclosure(label: String, open: Boolean, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.heightIn(min = SuiteMetrics.target)
            .tappable(onClick, onClickLabel = if (open) "Hide $label" else "Show $label"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(label, style = SuiteType.label, color = colors.accentInk, maxLines = 1)
        SuiteIcon(
            SuiteIcons.Chevron, Modifier.rotate(if (open) DISCLOSURE_OPEN_DEGREES else 0f), tint = colors.accentInk, size = IconSize.md
        )
    }
}

/** Delete, quiet and in the danger colour, at the very end of the page; it asks before it does anything. */
@Composable
internal fun DeleteRow(name: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).tappable(onClick, onClickLabel = "Delete $name"),
        contentAlignment = Alignment.Center
    ) {
        Text("Delete contact", style = SuiteType.title, fontWeight = FontWeight.Bold, color = SuiteTheme.colors.danger, maxLines = 1)
    }
}
