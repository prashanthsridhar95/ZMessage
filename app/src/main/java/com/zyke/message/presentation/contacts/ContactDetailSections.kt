package com.zyke.message.presentation.contacts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.phone.BlockCopy
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import com.zyke.message.presentation.common.FitText
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.contacts.ContactDetailContract.Intent
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.suite.SuiteActionButton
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
import java.time.LocalDate

private const val ABOUT_LINES = 6
private const val MESSAGE_LINES = 2
private const val FIT_FLOOR = 0.75f
private val RowTall = 64.dp
private val RowShort = 56.dp
private val UnreadDot = 8.dp

/**
 * Where the text of every row starts: the gutter, the 24 dp icon column and the 20 dp gap. Ledger lines inset by this so they line up
 * with the words.
 */
private val TextInset = SuiteMetrics.gutter + IconSize.lg + Spacing.xl

/**
 * Makes a row's text area tappable, and long-pressable for copying: the tap says what it does (`label`), the long press says it copies
 * (`longLabel`)
 * so a screen reader offers both. A row with neither is returned as it was. The long press buzzes (the firmer haptic).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.rowTap(onClick: (() -> Unit)?, onLong: (() -> Unit)?, label: String?, longLabel: String?): Modifier {
    if (onClick == null && onLong == null) return this
    val haptics = rememberHaptics()
    return combinedClickable(
        role = Role.Button, onClickLabel = label, onLongClickLabel = longLabel,
        onLongClick = onLong?.let { long -> { haptics.longPress(); long() } },
        onClick = { onClick?.invoke() }
    )
}

/**
 * The one row of every tray: an icon on the 24 dp column (only the first row of a list of the same kind shows it, the others leave the
 * column empty so
 * the words stay on one line), the title and the quiet line under it, 64 dp high with a caption (56 without), 20 dp gutters, the words
 * starting 64 dp
 * from the edge. [onClick] and [onLongClick] make the text area a button; [tail] holds its own 48 dp buttons beside it (SMS, WhatsApp,
 * directions).
 */
@Composable
internal fun DetailRow(
    icon: Int?,
    title: String,
    caption: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    clickLabel: String? = null,
    lines: Int = ABOUT_LINES,
    fit: Boolean = false,
    titleColor: Color = Color.Unspecified,
    tail: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = SuiteTheme.colors
    // No intrinsic measurements here: FitText is a BoxWithConstraints (a SubcomposeLayout), which cannot answer them and crashed the page.
    val minHeight = if (caption != null) RowTall else RowShort
    Row(modifier.fillMaxWidth().heightIn(min = minHeight), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = minHeight).rowTap(onClick, onLongClick, clickLabel, "Copy")
                .padding(
                    start = SuiteMetrics.gutter, end = if (tail != null) Spacing.sm else SuiteMetrics.gutter,
                    top = Spacing.md, bottom = Spacing.md
                ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xl), verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(IconSize.lg)) { if (icon != null) SuiteIcon(icon, tint = colors.accentInk) }
            Column(Modifier.weight(1f)) {
                if (fit) {
                    FitText(title, style = SuiteType.title.copy(fontFeatureSettings = "tnum"), color = titleColor, minScale = FIT_FLOOR)
                } else {
                    Text(title, style = SuiteType.body, color = titleColor, maxLines = lines, overflow = TextOverflow.Ellipsis)
                }
                if (caption != null) {
                    Text(caption, style = SuiteType.caption, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (tail != null) Row(Modifier.padding(end = Spacing.xs), verticalAlignment = Alignment.CenterVertically, content = tail)
    }
}

@Composable
private fun Rows(count: Int, row: @Composable (Int) -> Unit) {
    repeat(count) { index ->
        if (index > 0) SuiteLedger(inset = TextInset)
        row(index)
    }
}

/**
 * The numbers, each once ("+91 90036 13030" and "+919003613030" are one number, the default kept). Tapping a row calls it, a long press
 * copies it; SMS and
 * WhatsApp are two glyphs of their own on the right, a square bubble with dots and a round bubble with a handset, each saying its words
 * to a screen reader.
 */
@Composable
internal fun NumbersTray(contact: Contact, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val phones = remember(contact.phones) { ContactPresentation.distinctPhones(contact.phones) }
    if (phones.isEmpty()) return
    val name = contact.displayName.ifEmpty { "this contact" }
    SuiteTray(modifier, title = "Phone") {
        Rows(phones.size) { index -> NumberRow(name, phones[index], index == 0, onIntent) }
    }
}

@Composable
private fun NumberRow(name: String, phone: ContactPhone, first: Boolean, onIntent: (Intent) -> Unit) {
    val label = ContactFormat.phoneLabel(phone)
    DetailRow(
        if (first) SuiteIcons.Call else null, phone.number, if (phone.primary) "$label · Default" else label,
        onClick = { onIntent(Intent.CallTapped(phone.number)) }, onLongClick = { onIntent(Intent.CopyTapped("Number", phone.number)) },
        clickLabel = "Call $name on $label", fit = true
    ) {
        val ink = SuiteTheme.colors.accentInk
        SuiteGlyphButton(SuiteIcons.Sms, "Send an SMS to $name on $label", { onIntent(Intent.MessageTapped(phone.number)) }, tint = ink)
        SuiteGlyphButton(SuiteIcons.Chat, "WhatsApp $name on $label", { onIntent(Intent.WhatsAppTapped(phone.number)) }, tint = ink)
    }
}

@Composable
internal fun EmailsTray(contact: Contact, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    if (contact.emails.isEmpty()) return
    SuiteTray(modifier, title = "Email") {
        Rows(contact.emails.size) { index ->
            val email = contact.emails[index]
            DetailRow(
                if (index == 0) SuiteIcons.Email else null, email.address, ContactFormat.emailLabel(email),
                onClick = { onIntent(Intent.EmailTapped(email.address)) },
                onLongClick = { onIntent(Intent.CopyTapped("Email", email.address)) },
                clickLabel = "Write to ${email.address}", lines = 1
            )
        }
    }
}

/** Each address opens on the map; the directions glyph on the right does the same and says so. A long press copies it. */
@Composable
internal fun AddressTray(contact: Contact, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    if (contact.addresses.isEmpty()) return
    SuiteTray(modifier, title = "Address") {
        Rows(contact.addresses.size) { index ->
            val address = contact.addresses[index]
            DetailRow(
                if (index == 0) SuiteIcons.Place else null, address.formatted, address.label ?: "Address",
                onClick = { onIntent(Intent.AddressTapped(address.formatted)) },
                onLongClick = { onIntent(Intent.CopyTapped("Address", address.formatted)) }, clickLabel = "Show on the map"
            ) {
                SuiteGlyphButton(
                    SuiteIcons.Directions, "Show ${address.label ?: "the address"} on the map",
                    { onIntent(Intent.AddressTapped(address.formatted)) }, tint = SuiteTheme.colors.accentInk
                )
            }
        }
    }
}

/** A small pill saying how soon a date comes round ("in 12 days", "today"). */
@Composable
private fun SoonPill(text: String) {
    val colors = SuiteTheme.colors
    Text(
        text, Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.md, vertical = Spacing.xs),
        color = colors.accentInk, style = SuiteType.label, maxLines = 1
    )
}

/**
 * The birthday and the other dates: the date, what it is (and "turns 34" when the year is known) and, within a month, a pill with "in 12
 * days".
 */
@Composable
internal fun DatesTray(contact: Contact, modifier: Modifier = Modifier) {
    val today = remember { LocalDate.now() }
    val rows = buildList {
        contact.birthday?.let { add(Triple(SuiteIcons.Cake, it, "Birthday")) }
        contact.events.forEach { add(Triple(SuiteIcons.Event, it.date, ContactFormat.eventLabel(it))) }
    }
    if (rows.isEmpty()) return
    SuiteTray(modifier, title = "Dates") {
        Rows(rows.size) { index ->
            val (icon, date, label) = rows[index]
            val soon = ContactFormat.untilNext(date, today)
            val turning = if (icon == SuiteIcons.Cake) ContactFormat.turning(date, today) else null
            val pill: (@Composable RowScope.() -> Unit)? = if (soon == null) null else {
                { Box(Modifier.padding(end = Spacing.md)) { SoonPill(soon.replaceFirstChar { it.lowercase() }) } }
            }
            DetailRow(icon, ContactFormat.date(date), listOfNotNull(label, turning).joinToString(" · "), tail = pill)
        }
    }
}

/** Websites and notes: facts with a label. A website opens in the browser; a long press copies either. */
@Composable
internal fun AboutTray(contact: Contact, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    if (contact.websites.isEmpty() && contact.note == null) return
    SuiteTray(modifier, title = "About") {
        val rows = contact.websites.size + if (contact.note != null) 1 else 0
        Rows(rows) { index ->
            val site = contact.websites.getOrNull(index)
            if (site != null) {
                DetailRow(
                    SuiteIcons.Link, site, "Website", onClick = { onIntent(Intent.WebsiteTapped(site)) },
                    onLongClick = { onIntent(Intent.CopyTapped("Website", site)) }, clickLabel = "Open $site", lines = 2
                )
            } else {
                val note = contact.note.orEmpty()
                DetailRow(SuiteIcons.Notes, note, "Notes", onLongClick = { onIntent(Intent.CopyTapped("Note", note)) })
            }
        }
    }
}

/**
 * The last texts with this person from Zyke Message's own inbox, newest first (a dot marks an unread one), and a way into the whole
 * conversation.
 */
@Composable
internal fun MessagesTray(
    contact: Contact,
    messages: List<MessagePreview>,
    now: Long,
    onMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (contact.primaryNumber == null) return
    val name = contact.displayName.ifEmpty { "this contact" }
    SuiteTray(modifier, title = "Messages") {
        val open = "Open messages with $name"
        if (messages.isEmpty()) {
            DetailRow(
                SuiteIcons.Sms, "Messages with $name", "Open the conversation in Zyke Message", onClick = onMessages,
                clickLabel = open, lines = 2
            )
        } else {
            Rows(messages.size + 1) { index ->
                val message = messages.getOrNull(index)
                if (message == null) {
                    val ink = SuiteTheme.colors.accentInk
                    DetailRow(null, "Open conversation", null, onClick = onMessages, clickLabel = open, titleColor = ink)
                } else {
                    val dot: (@Composable RowScope.() -> Unit)? = if (message.unread) ({ UnreadMark() }) else null
                    DetailRow(
                        if (index == 0) SuiteIcons.Sms else null, message.text,
                        ContactFormat.stamp(message.dateMillis, now) + if (message.unread) " · Unread" else "",
                        onClick = onMessages, clickLabel = open, lines = MESSAGE_LINES, tail = dot
                    )
                }
            }
        }
    }
}

@Composable
private fun UnreadMark() {
    Box(Modifier.padding(end = Spacing.lg).size(UnreadDot).clip(CircleShape).background(SuiteTheme.colors.accent))
}

/**
 * Upcoming events of the phone's calendar that name this person (the calendar is read only to find them); a tap opens the event in Zyke
 * Calendar.
 */
@Composable
internal fun EventsTray(events: List<DeviceEvent>, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    if (events.isEmpty()) return
    SuiteTray(modifier, title = "Reminders and events") {
        Rows(events.size) { index ->
            val event = events[index]
            val where = event.location?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            DetailRow(
                if (index == 0) SuiteIcons.Event else null, event.title.ifBlank { "Event" }, ContactFormat.eventTime(event) + where,
                onClick = { onOpen(event.id) }, clickLabel = "Open ${event.title.ifBlank { "event" }}", lines = 2
            )
        }
    }
}

/** The last calls with this person (from the call log, when its permission is granted): the kind in words, when, and a call-back button. */
@Composable
internal fun RecentCallsTray(
    contact: Contact,
    calls: List<CallLogEntry>,
    now: Long,
    onCall: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (calls.isEmpty()) return
    val name = contact.displayName.ifEmpty { "this contact" }
    SuiteTray(modifier, title = "Recent calls") {
        Rows(calls.size) { index ->
            val entry = calls[index]
            DetailRow(
                if (index == 0) SuiteIcons.Recents else null, CallFormat.summary(entry), ContactFormat.stamp(entry.dateMillis, now),
                titleColor = if (entry.type == CallType.MISSED) SuiteTheme.colors.danger else Color.Unspecified, lines = 2
            ) {
                SuiteGlyphButton(SuiteIcons.Call, "Call $name back", { onCall(entry.number) }, tint = SuiteTheme.colors.accentInk)
            }
        }
    }
}

/**
 * Where the contact is saved, as chips (the Google account, the phone itself, the sync accounts of other apps), and "Linked from 3
 * accounts" when
 * more than one holds the same person. One honest line about syncing and the way to add a Google account.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedInRow(contact: Contact, onAddAccount: () -> Unit, modifier: Modifier = Modifier) {
    val saved = remember(contact.accounts) { ContactPresentation.savedIn(contact.accounts) }
    val colors = SuiteTheme.colors
    SuiteTray(modifier, title = "Saved in") {
        FlowRow(
            Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            (saved.shown + saved.others).forEach { account ->
                Text(
                    account,
                    Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    color = colors.accentInk, style = SuiteType.label, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        val linked = contact.accounts.size
        val note = (if (linked > 1) "Linked from $linked accounts. " else "") + "Your Google contacts sync through your phone's accounts."
        Text(note, Modifier.padding(horizontal = SuiteMetrics.gutter), style = SuiteType.caption, color = colors.muted, maxLines = 3)
        SuiteActionButton(
            "Add a Google account", onAddAccount, Modifier.padding(start = Spacing.xs, bottom = Spacing.xs), style = SuiteActionStyle.Quiet
        )
    }
}

/** Block contact (or Unblock), quiet, just above Delete: every number of the contact goes on the phone's own blocked list. */
@Composable
internal fun BlockRow(name: String, blocked: Boolean, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    val label = if (blocked) BlockCopy.UNBLOCK_CONTACT else BlockCopy.BLOCK_CONTACT
    Box(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).clip(CircleShape)
            .tappable(onClick, onClickLabel = if (blocked) "Unblock $name" else "Block $name"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, style = SuiteType.title, fontWeight = FontWeight.Bold, color = if (blocked) colors.accentInk else colors.danger,
            maxLines = 1
        )
    }
}

/** Delete, quiet and in the danger colour, at the very end of the page; it asks before it does anything, and Undo follows. */
@Composable
internal fun DeleteRow(name: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).clip(CircleShape).tappable(onClick, onClickLabel = "Delete $name"),
        contentAlignment = Alignment.Center
    ) {
        Text("Delete contact", style = SuiteType.title, fontWeight = FontWeight.Bold, color = SuiteTheme.colors.danger, maxLines = 1)
    }
}
