package com.zyke.message.presentation.phone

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallPrompt
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.phone.PhoneContract.Dialog
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.theme.AppColors
import com.zyke.message.presentation.theme.AppShapes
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
                "To remove calls, Zyke Phone needs permission to change the call log. It removes only what you choose.",
                if (blocked) "Open settings" else "Allow", "Not now", close,
                onAllow = { onIntent(if (blocked) Intent.OpenAppSettings else Intent.AllowRequested(SuitePermission.WRITE_CALL_LOG)) },
                onLater = close
            )
        }
        Dialog.ConfirmClear -> ConfirmDialog(
            "Clear call history?", "Every call is removed from this phone's call log. This cannot be undone.", "Clear history",
            onConfirm = { onIntent(Intent.ConfirmClear) }, onDismiss = close
        )
        is Dialog.Menu -> MenuSheet(dialog.target, state, onIntent, close)
        is Dialog.History -> HistorySheet(dialog.target, state, onIntent, close)
        is Dialog.ChooseApp -> AdaptiveSheet("Open with", close, subtitle = "Remembered for next time") {
            ResponsiveRow(spacing = Spacing.sm) {
                dialog.installed.forEach { app -> AppButton(app.label, { onIntent(Intent.ChooseApp(app)) }, Modifier.cell(),
                    style = ButtonStyle.TONAL) }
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
        footer = {
            ResponsiveRow(spacing = Spacing.sm) {
                AppButton(later, onLater, Modifier.cell(), style = ButtonStyle.OUTLINE)
                AppButton(allow, onAllow, Modifier.cell())
            }
        }
    ) {
        Text(body, style = MaterialTheme.typography.bodyLarge)
        Caption("Everything stays on this phone. Zyke has no server and sends nothing anywhere.", Modifier.padding(top = Spacing.sm),
            maxLines = 3)
    }
}

/** One line of a menu: an icon and a label, 56 dp tall, one tap. */
@Composable
private fun ActionRow(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(AppShapes.control).tappable(onClick,
            onClickLabel = label).padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        PhoneIcon(icon, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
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
            if (state.canCall) ActionRow(R.drawable.ic_phone_call_24, "Call") { act(Intent.Call(number)) }
            ActionRow(R.drawable.baseline_message_24, "WhatsApp") { act(Intent.WhatsApp(number)) }
            ActionRow(R.drawable.ic_send_24, "Message") { act(Intent.Message(number)) }
            val contact = target.contact
            if (contact != null) {
                ActionRow(R.drawable.baseline_person_24, "Open contact") { act(Intent.OpenContact(contact)) }
            } else {
                ActionRow(R.drawable.ic_person_add_24, "Add to contacts") { act(Intent.Save(number, target.name)) }
            }
            ActionRow(R.drawable.ic_history_24, "Call history") { act(Intent.History(target)) }
            ActionRow(R.drawable.baseline_content_copy_24, "Copy number") { clipboard.setText(AnnotatedString(number)); close() }
        }
        if (target.entries.isNotEmpty()) ActionRow(R.drawable.ic_delete_24,
            "Remove from recents") { act(Intent.Delete(target.entries.map { it.id })) }
    }
}

/** Everything about one number: the actions, the contact, every call, and a way to remove them (with Undo). */
@Composable
private fun HistorySheet(target: Target, state: State, onIntent: (Intent) -> Unit, close: () -> Unit) {
    val number = target.number
    val contact = target.contact
    AdaptiveSheet(target.name ?: number.ifBlank { "Unknown caller" }, close,
        subtitle = number.takeIf { target.name != null && it.isNotBlank() }) {
        if (target.callable) {
            ResponsiveRow(spacing = Spacing.sm) {
                if (state.canCall) AppButton("Call", { onIntent(Intent.Call(number)) }, Modifier.cell())
                AppButton("WhatsApp", { onIntent(Intent.WhatsApp(number)) }, Modifier.cell(), style = ButtonStyle.TONAL)
                AppButton("Message", { onIntent(Intent.Message(number)) }, Modifier.cell(), style = ButtonStyle.TONAL)
            }
            if (contact != null) {
                AppButton("Open contact", { onIntent(Intent.OpenContact(contact)) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE,
                    size = ButtonSize.COMPACT)
            } else {
                AppButton("Add to contacts", { onIntent(Intent.Save(number, target.name)) }, Modifier.fillMaxWidth(),
                    style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
            }
        }
        if (target.entries.isEmpty()) {
            Caption("No calls with this number.", Modifier.padding(top = Spacing.md), maxLines = 2)
        } else {
            target.entries.forEach { entry -> HistoryLine(entry.type, entry.dateMillis, entry.durationSeconds, entry.connected) }
            AppButton(
                "Delete this history", { onIntent(Intent.Delete(target.entries.map { it.id })) },
                Modifier.fillMaxWidth().padding(top = Spacing.sm),
                style = ButtonStyle.OUTLINE
            )
        }
    }
}

@Composable
private fun HistoryLine(type: CallType, date: Long, seconds: Long, connected: Boolean) {
    val summary = CallFormat.typeLabel(type) + if (connected) ", ${CallFormat.duration(seconds)}" else ""
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = Spacing.xs)) {
        Text(summary, style = MaterialTheme.typography.bodyLarge,
            color = if (type == CallType.MISSED) AppColors.danger else MaterialTheme.colorScheme.onSurface)
        Text(dateTimeText(date), style = MaterialTheme.typography.bodySmall, color = mutedColor())
    }
}
