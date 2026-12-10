package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.RecentCalls
import com.zyke.message.domain.phone.RecentGroup
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/**
 * One row of History. A tap opens it in place ([expanded]) to its actions (and, for a recorded call, its [recording]: play and words);
 * long press still opens the menu; the glyph at the end calls. A
 * number the phone can call also swipes: right to call, left to message, with a tick at the line and the action's name behind the row.
 */
@Composable
internal fun HistoryRow(
    group: RecentGroup,
    highlighted: Boolean,
    contact: ContactSummary?,
    expanded: Boolean,
    canCall: Boolean,
    onToggle: () -> Unit,
    onIntent: (Intent) -> Unit,
    recording: (@Composable () -> Unit)? = null
) {
    val name = RecentCalls.title(group)
    val target = Target(group.number, group.name, contact, group.entries)
    val row = @Composable {
        Column {
            PhonePersonRow(
                callRowSpec(
                    group, highlighted, contact, if (expanded) "Hide actions for $name" else "Show actions for $name",
                    recorded = recording != null
                ),
                onClick = onToggle, onLongClick = { onIntent(Intent.Menu(target)) },
                trailing = if (group.callable) ({ PhoneCallButton(name) { onIntent(Intent.Call(group.number)) } }) else null
            )
            SuiteExpand(expanded) {
                Column {
                    RowActions(group, name, contact, target, onIntent)
                    // A recorded call plays and shows its words right here, without leaving History.
                    recording?.invoke()
                }
            }
        }
    }
    if (group.callable && canCall) {
        SwipeToContact({ onIntent(Intent.Call(group.number)) }, { onIntent(Intent.Message(group.number)) }, row)
    } else {
        row()
    }
}

/**
 * The actions an open row offers, as one row of equal columns (a round tinted glyph over its word) the way a phone's own call log does:
 * Message, WhatsApp, Save (a number that is nobody's) or Contact (someone saved), History and Delete. Calling is the glyph at the row's end
 * and the swipe, so it is not repeated here; nothing wraps onto a second line.
 */
@Composable
private fun RowActions(
    group: RecentGroup,
    name: String,
    contact: ContactSummary?,
    target: Target,
    onIntent: (Intent) -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm).padding(top = Spacing.xs, bottom = Spacing.md)) {
        if (group.callable) {
            RowAction("Message", SuiteIcons.Sms, "Message $name") { onIntent(Intent.Message(group.number)) }
            RowAction("WhatsApp", SuiteIcons.Chat, "WhatsApp $name") { onIntent(Intent.WhatsApp(group.number)) }
            if (contact == null) {
                RowAction("Save", SuiteIcons.AddPerson, "Add $name to contacts") { onIntent(Intent.Save(group.number, group.name)) }
            } else {
                RowAction("Contact", SuiteIcons.People, "Open $name in Contacts") { onIntent(Intent.OpenContact(contact)) }
            }
        }
        RowAction("History", SuiteIcons.Recents, "Call history of $name") { onIntent(Intent.History(target)) }
        RowAction("Delete", R.drawable.ic_delete_24, "Delete calls with $name") { onIntent(Intent.Delete(group.ids)) }
    }
}

/** One column of [RowActions]: a 44 dp tinted circle with the glyph, the word under it, the whole column one 48 dp-plus target. */
@Composable
private fun RowScope.RowAction(label: String, icon: Int, description: String, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(Spacing.md)).tappable(onClick, onClickLabel = description, tick = true)
            .padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Box(Modifier.size(ActionCircle).clip(CircleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
            SuiteIcon(icon, tint = colors.accentInk, size = ActionGlyph)
        }
        Text(label, style = SuiteType.caption, fontWeight = FontWeight.Medium, color = colors.ink, maxLines = 1, softWrap = false)
    }
}

private val ActionCircle = 44.dp
private val ActionGlyph = 22.dp
