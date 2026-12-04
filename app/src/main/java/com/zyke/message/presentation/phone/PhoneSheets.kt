package com.zyke.message.presentation.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.BlockCopy
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallPrompt
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.phone.PhoneContract.Dialog
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

/** Whichever dialog the state asks for: explanations before the system's permission dialogs, the menu, the history, the clear confirmation. */
@Composable
internal fun PhoneDialogs(state: State, onIntent: (Intent) -> Unit) {
    val close = { onIntent(Intent.CloseDialog) }
    when (val dialog = state.dialog) {
        null -> Unit
        is Dialog.ExplainCall -> ExplainSheet(
            CallPrompt.EXPLAIN_TITLE, CallPrompt.EXPLAIN_BODY, "Allow", "Not now", close,
            onAllow = { onIntent(Intent.AllowRequested(SuitePermission.CALL_PHONE)) }, onLater = { onIntent(Intent.CallWithoutPermission) }
        )
        Dialog.ExplainWrite -> {
            val blocked = state.access.writeLog == PermissionState.PERMANENTLY_DENIED
            ExplainSheet(
                "Change your call log",
                "Allow Zyke Phone to change the call log so it can delete calls.",
                if (blocked) "Open settings" else "Allow", "Not now", close,
                onAllow = { onIntent(if (blocked) Intent.OpenAppSettings else Intent.AllowRequested(SuitePermission.WRITE_CALL_LOG)) },
                onLater = close
            )
        }
        Dialog.ConfirmClear -> ConfirmDialog(
            "Clear call history?", "This removes every call from the call log. It can't be undone.", "Clear history",
            onConfirm = { onIntent(Intent.ConfirmClear) }, onDismiss = close
        )
        is Dialog.Menu -> MenuSheet(dialog.target, state, onIntent, close)
        is Dialog.History -> HistorySheet(dialog.target, state, onIntent, close)
        is Dialog.ChooseApp -> AdaptiveSheet("Open with", close, subtitle = "Remembered for next time") {
            ResponsiveRow(spacing = Spacing.sm) {
                dialog.installed.forEach { app ->
                    SuiteActionButton(app.label, { onIntent(Intent.ChooseApp(app)) }, Modifier.cell(), style = SuiteActionStyle.Secondary)
                }
            }
        }
    }
}

@Composable
private fun ExplainSheet(
    title: String,
    body: String,
    allow: String,
    later: String,
    onDismiss: () -> Unit,
    onAllow: () -> Unit,
    onLater: () -> Unit
) {
    AdaptiveSheet(
        title, onDismiss,
        footer = { SuiteActionPair(SuiteAction(allow, onAllow), SuiteAction(later, onLater)) }
    ) {
        Text(body, style = SuiteType.body)
        Text(
            SuitePermissionCopy.PRIVACY_LINE, Modifier.padding(top = Spacing.sm), style = SuiteType.caption,
            color = SuiteTheme.colors.muted, maxLines = 3
        )
    }
}

/** One line of a menu: a glyph and a label, 56 dp tall, one tap. [danger] is for the one that removes something. */
@Composable
private fun ActionRow(icon: Int, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape).tappable(onClick, onClickLabel = label)
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        SuiteIcon(icon, tint = if (danger) colors.danger else colors.accentInk)
        Text(label, style = SuiteType.body, color = if (danger) colors.danger else colors.ink, maxLines = 2)
    }
}

/** The long-press menu of a number: Call, WhatsApp, Message, the contact (open or add), the history, copy, and remove. */
@Composable
private fun MenuSheet(target: Target, state: State, onIntent: (Intent) -> Unit, close: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val number = target.number
    val act = { intent: Intent -> close(); onIntent(intent) }
    AdaptiveSheet(target.name ?: number.ifBlank { "Unknown caller" }, close,
        subtitle = number.takeIf { target.name != null && it.isNotBlank() }) {
        if (target.callable) {
            if (state.canCall) ActionRow(SuiteIcons.Call, "Call") { act(Intent.Call(number)) }
            ActionRow(SuiteIcons.Chat, "WhatsApp") { act(Intent.WhatsApp(number)) }
            ActionRow(SuiteIcons.Sms, "Message") { act(Intent.Message(number)) }
            val contact = target.contact
            if (contact != null) {
                ActionRow(SuiteIcons.People, "Open contact") { act(Intent.OpenContact(contact)) }
            } else {
                ActionRow(SuiteIcons.AddPerson, "Add to contacts") { act(Intent.Save(number, target.name)) }
            }
            ActionRow(SuiteIcons.Recents, "Call history") { act(Intent.History(target)) }
            ActionRow(R.drawable.baseline_content_copy_24, "Copy number") { clipboard.setText(AnnotatedString(number)); close() }
            val blocked = SuiteLinks.numberKey(number) in state.blocked
            val who = target.name ?: number
            ActionRow(R.drawable.baseline_block_24, if (blocked) BlockCopy.UNBLOCK else BlockCopy.BLOCK, danger = !blocked) {
                act(Intent.Block(number, who, !blocked))
            }
        }
        if (target.entries.isNotEmpty()) {
            ActionRow(R.drawable.ic_delete_24, "Remove from recents", danger = true) { act(Intent.Delete(target.entries.map { it.id })) }
        }
    }
}

/** Everything about one number: who, the actions, every call in a tray, and a way to remove them (with Undo). */
@Composable
private fun HistorySheet(target: Target, state: State, onIntent: (Intent) -> Unit, close: () -> Unit) {
    val number = target.number
    val contact = target.contact
    AdaptiveSheet(target.name ?: number.ifBlank { "Unknown caller" }, close,
        subtitle = number.takeIf { target.name != null && it.isNotBlank() }, contentSpacing = Spacing.md) {
        if (target.callable) {
            SuiteActionPair(
                SuiteAction("Call", { onIntent(Intent.Call(number)) }, SuiteIcons.Call, state.canCall, "Call ${target.name ?: number}"),
                SuiteAction("WhatsApp", { onIntent(Intent.WhatsApp(number)) }, SuiteIcons.Chat, true, "WhatsApp ${target.name ?: number}")
            )
            ResponsiveRow(spacing = Spacing.md) {
                SuiteActionButton("Message", { onIntent(Intent.Message(number)) }, Modifier.cell(), SuiteIcons.Sms, SuiteActionStyle.Quiet)
                if (contact != null) {
                    SuiteActionButton(
                        "Open contact", { onIntent(Intent.OpenContact(contact)) }, Modifier.cell(), SuiteIcons.People,
                        SuiteActionStyle.Quiet
                    )
                } else {
                    SuiteActionButton(
                        "Add to contacts", { onIntent(Intent.Save(number, target.name)) }, Modifier.cell(), SuiteIcons.AddPerson,
                        SuiteActionStyle.Quiet
                    )
                }
            }
        }
        if (target.callable) {
            val blocked = SuiteLinks.numberKey(number) in state.blocked
            SuiteActionButton(
                if (blocked) BlockCopy.UNBLOCK else BlockCopy.BLOCK, { onIntent(Intent.Block(number, target.name ?: number, !blocked)) },
                Modifier.fillMaxWidth(), R.drawable.baseline_block_24, SuiteActionStyle.Quiet,
                description = if (blocked) "Unblock ${target.name ?: number}" else "Block ${target.name ?: number}"
            )
        }
        if (target.entries.isEmpty()) {
            Text("No calls with this number.", style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 2)
        } else {
            SuiteTray(title = "Calls") {
                PhoneRowsIn(target.entries) { entry -> HistoryLine(entry.type, entry.dateMillis, entry.durationSeconds, entry.connected) }
            }
            ActionRow(R.drawable.ic_delete_24, "Delete this history", danger = true) {
                onIntent(Intent.Delete(target.entries.map { it.id }))
            }
        }
    }
}

@Composable
private fun HistoryLine(type: CallType, date: Long, seconds: Long, connected: Boolean) {
    val colors = SuiteTheme.colors
    val missed = type == CallType.MISSED
    val summary = CallFormat.typeLabel(type) + if (connected) ", ${CallFormat.duration(seconds)}" else ""
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        SuiteIcon(callGlyph(type), tint = if (missed) colors.danger else colors.muted, size = IconSize.md)
        Column {
            Text(summary, style = SuiteType.title, color = if (missed) colors.danger else colors.ink)
            Text(dateTimeText(date), style = SuiteType.caption, color = colors.muted)
        }
    }
}
