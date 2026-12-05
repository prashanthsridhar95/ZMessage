package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.AudioRoutes
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.incall.Dtmf
import com.zyke.message.domain.phone.incall.QuickReplies
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.Panel
import com.zyke.message.presentation.phone.incall.InCallContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteKey
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing

private const val SCRIM_ALPHA = 0.4f
private const val VISIBLE_KEYS = 14
private val PanelMaxHeight = 600.dp
private val KeyHeight = 56.dp

/** How far the open panel is in, 0 (gone) to 1 (fully up): the scrim fades and the tray slides by it. */
private val LocalPanelIn = compositionLocalOf<() -> Float> { { 1f } }

/**
 * The panel the person opened over the call, if any: keypad, sound outputs, quick replies, conference members. It opens the way a bottom
 * sheet does, the scrim fading in while the tray slides up from the bottom edge on a soft spring, and closes the same way back down (the
 * last panel stays drawn until it is gone). With reduced motion both are instant.
 */
@Composable
internal fun CallPanels(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val motion = rememberMotion()
    val open = state.panel != Panel.NONE
    var last by remember { mutableStateOf(state.panel) }
    SideEffect { if (open) last = state.panel }
    val shown = if (open) state.panel else last
    val progress = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) {
        progress.animateTo(if (open) 1f else 0f, if (open) motion.gentle() else motion.exit(Motion.STANDARD_MS))
        if (!open) last = Panel.NONE
    }
    if (shown == Panel.NONE) return
    CompositionLocalProvider(LocalPanelIn provides { progress.value }) {
        when (shown) {
            Panel.NONE -> Unit
            Panel.KEYPAD -> CallKeypadPanel(state.typed, onIntent)
            Panel.AUDIO -> CallAudioPanel(state, onIntent)
            Panel.REPLIES -> CallRepliesPanel(call, onIntent)
            Panel.CONFERENCE -> CallConferencePanel(state, call, onIntent)
            Panel.RECORD_SETUP -> CallRecordSetupPanel(state, onIntent)
        }
    }
}

/** The frame of every panel: a scrim that closes it, and a tray rising from the bottom with a title and a Close. */
@Composable
private fun CallPanelFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = SuiteTheme.colors
    val progress = LocalPanelIn.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = progress().coerceIn(0f, 1f) }.background(colors.ink.copy(alpha = SCRIM_ALPHA))
                .tappable(onClose, onClickLabel = "Close $title")
        )
        Column(
            Modifier.widthIn(max = CallContentWidth).fillMaxWidth().graphicsLayer {
                // The whole tray travels from below the bottom edge; the spring may settle a hair past the top, never further.
                translationY = (1f - progress()).coerceAtLeast(0f) * size.height
            }.clip(RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card))
                .background(colors.paper).navigationBarsPadding()
                .heightIn(max = PanelMaxHeight).verticalScroll(rememberScrollState())
                .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(title.uppercase(), Modifier.semantics { heading() }, style = SuiteType.overline, color = colors.accentInk, maxLines = 1)
            content()
            SuiteActionButton("Close", onClose, Modifier.fillMaxWidth(), style = SuiteActionStyle.Quiet, description = "Close $title")
        }
    }
}

/** The in-call keypad: what was typed so far, and the twelve keys. Each key sends its tone to the call at once. */
@Composable
private fun CallKeypadPanel(typed: String, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    CallPanelFrame("Keypad", { onIntent(Intent.ClosePanel) }) {
        Text(
            typed.takeLast(VISIBLE_KEYS).ifEmpty { "Tap a key" }, Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target),
            style = SuiteType.number, color = if (typed.isEmpty()) colors.muted else colors.ink, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Dtmf.KEYS.toList().chunked(3).forEach { rowKeys ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                rowKeys.forEach { key ->
                    SuiteKey(
                        key.toString(), Dtmf.letters(key), Dtmf.spoken(key), { onIntent(Intent.Key(key)) },
                        Modifier.weight(1f).heightIn(min = KeyHeight), compact = true
                    )
                }
            }
        }
    }
}

/** Where the sound goes: one row for each output the phone offers, the current one marked. */
@Composable
private fun CallAudioPanel(state: State, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val audio = state.snapshot.audio
    CallPanelFrame("Sound output", { onIntent(Intent.ClosePanel) }) {
        audio.available.forEach { route ->
            val selected = AudioRoutes.isCurrent(route, audio.route)
            val label = AudioRoutes.label(route)
            Row(
                Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow)
                    .tappable(
                        { onIntent(Intent.PickRoute(route)) }, role = Role.RadioButton, onClickLabel = "Send the sound to $label",
                        tick = true
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                SuiteIcon(routeIcon(route), tint = if (selected) colors.accentInk else colors.ink)
                Text(label, Modifier.weight(1f), style = SuiteType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selected) SuiteIcon(R.drawable.baseline_check_24, tint = colors.accentInk)
            }
        }
    }
}

/** Decline with a message: the presets, one tap each. The text goes out through the phone's own decline-with-message. */
@Composable
private fun CallRepliesPanel(call: CallInfo, onIntent: (Intent) -> Unit) {
    CallPanelFrame("Decline with a message", { onIntent(Intent.ClosePanel) }) {
        QuickReplies.presets.forEach { text ->
            Text(
                text,
                Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow)
                    .tappable({ onIntent(Intent.Reply(call.id, text)) }, onClickLabel = "Decline and send: $text", tick = true)
                    .padding(vertical = Spacing.lg),
                style = SuiteType.body, maxLines = 3
            )
        }
    }
}

/** The calls inside a conference, each with Split (talk to one alone) when the phone allows it. */
@Composable
private fun CallConferencePanel(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    CallPanelFrame("Conference call", { onIntent(Intent.ClosePanel) }) {
        state.snapshot.membersOf(call).map { state.named(it) }.forEach { member ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(CallText.title(member), style = SuiteType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    CallText.subtitle(member)?.let { Text(it, style = SuiteType.caption, color = colors.muted, maxLines = 1) }
                }
                if (member.canSeparate) {
                    SuiteActionButton(
                        "Split", { onIntent(Intent.Split(member.id)) }, style = SuiteActionStyle.Secondary,
                        description = "Talk to ${CallText.title(member)} alone"
                    )
                }
            }
        }
    }
}

/**
 * The one-time explanation before anything is recorded: what a recording captures (your microphone, the other person only on speaker), the
 * law, where the file stays and that emergency calls are never recorded. "I understand" is the yes; it is then followed by Android's own
 * microphone dialog when the permission is missing. Nothing is recorded before it.
 */
@Composable
private fun CallRecordSetupPanel(state: State, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val agreed = RecordingRules.consentGiven(state.recordSettings)
    CallPanelFrame(RecordingCopy.EXPLAINER_TITLE, { onIntent(Intent.ClosePanel) }) {
        Text(RecordingCopy.EXPLAINER, style = SuiteType.title, maxLines = 4)
        if (agreed) Text(RecordingCopy.PERMISSION_BODY, style = SuiteType.caption, color = colors.muted, maxLines = 2)
        SuiteActionPair(
            SuiteAction(if (agreed) RecordingCopy.PERMISSION_TITLE else RecordingCopy.AGREE, { onIntent(Intent.AcceptRecording) }),
            SuiteAction(RecordingCopy.NOT_NOW, { onIntent(Intent.ClosePanel) })
        )
    }
}
