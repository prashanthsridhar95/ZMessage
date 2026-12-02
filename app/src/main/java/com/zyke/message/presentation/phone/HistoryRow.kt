package com.zyke.message.presentation.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.RecentCalls
import com.zyke.message.domain.phone.RecentGroup
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.theme.Spacing

/**
 * One row of History. A tap opens it in place ([expanded]) to its actions; long press still opens the menu; the glyph at the end calls. A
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
    onIntent: (Intent) -> Unit
) {
    val name = RecentCalls.title(group)
    val target = Target(group.number, group.name, contact, group.entries)
    val row = @Composable {
        Column {
            PhonePersonRow(
                callRowSpec(group, highlighted, contact, if (expanded) "Hide actions for $name" else "Show actions for $name"),
                onClick = onToggle, onLongClick = { onIntent(Intent.Menu(target)) },
                trailing = if (group.callable) ({ PhoneCallButton(name) { onIntent(Intent.Call(group.number)) } }) else null
            )
            SuiteExpand(expanded) { RowActions(group, name, contact, canCall, target, onIntent) }
        }
    }
    if (group.callable && canCall) {
        SwipeToContact({ onIntent(Intent.Call(group.number)) }, { onIntent(Intent.Message(group.number)) }, row)
    } else {
        row()
    }
}

/** The actions an open row offers: Call, WhatsApp, Message, Save (a number that is nobody's), Info (its history) and Delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowActions(
    group: RecentGroup,
    name: String,
    contact: ContactSummary?,
    canCall: Boolean,
    target: Target,
    onIntent: (Intent) -> Unit
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = Spacing.lg + RowAvatar + Spacing.md - Spacing.sm, end = Spacing.sm, bottom = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        if (group.callable) {
            if (canCall) SuiteActionChip("Call", SuiteIcons.Call, { onIntent(Intent.Call(group.number)) }, description = "Call $name")
            SuiteActionChip("WhatsApp", SuiteIcons.Chat, { onIntent(Intent.WhatsApp(group.number)) }, description = "WhatsApp $name")
            SuiteActionChip("Message", SuiteIcons.Sms, { onIntent(Intent.Message(group.number)) }, description = "Message $name")
            if (contact == null) {
                SuiteActionChip(
                    "Save", SuiteIcons.AddPerson, { onIntent(Intent.Save(group.number, group.name)) }, description = "Add $name to contacts"
                )
            }
        }
        SuiteActionChip("Info", SuiteIcons.Recents, { onIntent(Intent.History(target)) }, description = "Call history of $name")
        SuiteActionChip(
            "Delete", R.drawable.ic_delete_24, { onIntent(Intent.Delete(group.ids)) }, description = "Delete calls with $name"
        )
    }
}
