package com.zyke.message.presentation.messaging

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.messaging.DefaultAppCopy
import com.zyke.message.domain.messaging.SendState
import com.zyke.message.domain.messaging.SentStatusText
import com.zyke.message.domain.messaging.SentText
import com.zyke.message.domain.messaging.SmsComposer
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messaging.ComposerContract.Intent
import com.zyke.message.presentation.messaging.ComposerContract.State
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing
import java.text.DateFormat
import java.util.Date

private const val DEMO_EXAMPLE = "Example: running late, see you at 6"

/**
 * The box under a conversation. Three faces: the real one (a rounded field, a send button, a counter once the text is long), the one that
 * explains how to make Zyke the default messaging app, and Demo mode's canned example that sends nothing. Stateless: [state] in, [onIntent] out.
 */
@Composable
fun ComposerBar(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        when {
            state.demo -> {
                DraftRow(DEMO_EXAMPLE, enabled = false, canSend = false, onChange = {}, onSend = {}, onDictate = null)
                Caption("Demo mode: nothing is sent", maxLines = 2)
            }
            !state.isDefault -> NotDefaultNote { onIntent(Intent.MakeDefault) }
            else -> {
                val dictate = rememberDictation { onIntent(Intent.Dictated(it)) }
                DraftRow(
                    state.body, enabled = !state.sending, canSend = state.canSend,
                    onChange = { onIntent(Intent.BodyChanged(it)) }, onSend = { onIntent(Intent.Send) }, onDictate = dictate
                )
                DraftFootnote(state)
            }
        }
    }
}

@Composable
private fun DraftRow(
    body: String,
    enabled: Boolean,
    canSend: Boolean,
    onChange: (String) -> Unit,
    onSend: () -> Unit,
    onDictate: (() -> Unit)?
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedTextField(
            value = body,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            placeholder = { Text("Message") },
            shape = RoundedCornerShape(Radius.card),
            maxLines = MAX_LINES,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )
        // Type by voice: the phone's own speech-to-text, offline when it can; the words are added to the draft, never sent by themselves.
        if (onDictate != null) {
            IconButton(onClick = onDictate, enabled = enabled) {
                Icon(painterResource(R.drawable.ic_incall_mic_24), contentDescription = "Type by voice")
            }
        }
        IconButton(onClick = onSend, enabled = canSend) {
            Icon(painterResource(R.drawable.ic_send_24), contentDescription = "Send message")
        }
    }
}

@Composable
private fun DraftFootnote(state: State) {
    val problem = state.problem?.let { SmsComposer.problemText(it) } ?: state.notice
    if (problem != null) Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2)
    else if (state.counter.isNotEmpty()) Caption(state.counter)
}

@Composable
private fun NotDefaultNote(onMakeDefault: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Caption(DefaultAppCopy.COMPOSER_HINT, Modifier.weight(1f), maxLines = 3)
        AppButton("Set up", onMakeDefault, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
    }
}

/** A text this phone sent, as a bubble on the right with its state underneath: Sending, Sent, Delivered, or "Not sent. Tap to retry". */
@Composable
fun SentBubble(
    text: SentText,
    canDelete: Boolean,
    onRetry: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val failed = text.state == SendState.FAILED
    val time = remember(text.date) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(text.date)) }
    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs), horizontalAlignment = Alignment.End) {
        Surface(
            modifier = Modifier.widthIn(max = BUBBLE_MAX).tappable({ if (failed) onRetry() else menu = true }, onClickLabel = if (failed) "Try sending again" else "Message actions"),
            shape = RoundedCornerShape(Radius.card),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(text.body, Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md), color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(
            "$time · ${SentStatusText.of(text.state)}",
            style = MaterialTheme.typography.labelSmall,
            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs)
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Copy text") }, onClick = { menu = false; onCopy() })
            DropdownMenuItem(text = { Text("Forward") }, onClick = { menu = false; onForward() })
            DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; onShare() })
            if (canDelete) DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; confirm = true })
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = "Delete this message?",
            body = "It is removed from this phone. The person you sent it to still has it.",
            confirmLabel = "Delete",
            onConfirm = { confirm = false; onDelete() },
            onDismiss = { confirm = false }
        )
    }
}

/** The "New message" page: who to, then the text. Without the default-app role it says why it cannot send and how to change that. */
@Composable
fun NewMessagePage(state: State, onIntent: (Intent) -> Unit) {
    val footer: (@Composable ColumnScope.() -> Unit)? = if (state.isDefault && !state.demo) {
        { ComposerBar(state, onIntent) }
    } else {
        null
    }
    AppPage(title = "New message", onBack = { onIntent(Intent.CloseNew) }, footer = footer) {
        when {
            state.demo -> {
                Caption("Demo mode shows how a message is written. Nothing is sent.", Modifier.padding(horizontal = Spacing.lg), maxLines = 3)
                ComposerBar(state, onIntent)
            }
            !state.isDefault -> {
                Text(DefaultAppCopy.COMPOSER_HINT, Modifier.padding(horizontal = Spacing.lg), style = MaterialTheme.typography.bodyLarge)
                Caption(DefaultAppCopy.WHAT_YOU_LOSE, Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), maxLines = 6)
                AppButton("Make Zyke my default", { onIntent(Intent.MakeDefault) }, Modifier.padding(horizontal = Spacing.lg))
            }
            else -> Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                FormField(
                    label = "To",
                    value = state.recipient,
                    onChange = { onIntent(Intent.RecipientChanged(it)) },
                    placeholder = "Phone number",
                    autoFocus = state.recipient.isEmpty()
                )
                AppButton("Choose from contacts", { onIntent(Intent.PickContact) }, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
            }
        }
    }
}

private const val MAX_LINES = 5
private val BUBBLE_MAX = 300.dp
