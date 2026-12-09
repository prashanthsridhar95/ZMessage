package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallNetworks
import com.zyke.message.domain.phone.incall.CallLine
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.incall.CallTimer
import com.zyke.message.domain.phone.recording.RecorderStatus
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberBoundedPulse
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.motion.rememberProgressReveal
import com.zyke.message.presentation.phone.PhoneAvatar
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.State
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTicker
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val RingReach = 28.dp
private val RingStroke = 3.dp
private val RecDot = 10.dp
private const val RING_ALPHA = 0.55f
private val HaloGap = 6.dp
private val HaloLine = 1.dp
private val LiveDot = 8.dp
private const val HALO_FILL_ALPHA = 0.12f
private const val HALO_LINE_ALPHA = 0.35f
private const val CAPSULE_ALPHA = 0.09f

/**
 * Who and what, in Google Phone's order: the emergency label when it applies, how the call is carried (Wi-Fi Calling, VoLTE...) above the
 * name, the name and the number, and under them the state line ("Calling…", then the running timer).
 * The picture, the recording badge and what is known about the person are [CallPortrait]; a short screen stacks both through [CallHeader].
 */
@Composable
internal fun CallTitle(call: CallInfo, now: Long, modifier: Modifier = Modifier, saved: Boolean = false) {
    val colors = SuiteTheme.colors
    Column(
        modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        CallText.label(call)?.let { label ->
            Text(
                label, Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = SuiteType.overline, color = colors.accentInk, maxLines = 1
            )
        }
        // How the call is carried, above the name as on Google's Phone app: Wi-Fi Calling, VoLTE, VoNR, 3G or 2G, and HD voice.
        CallNetworks.line(call)?.let {
            Text(it, style = SuiteType.caption, color = colors.muted, textAlign = TextAlign.Center, maxLines = 1)
        }
        Text(CallText.title(call), Modifier.fillMaxWidth(), style = SuiteType.display, textAlign = TextAlign.Center, maxLines = 2)
        CallText.subtitle(call)?.let { Text(it, style = SuiteType.body, color = colors.muted, textAlign = TextAlign.Center, maxLines = 1) }
        // Under the name: "Calling…" or "Incoming call", then the timer once the call is answered.
        CallStatusLine(call, now)
        // CNAP: a name the network sent says where it came from; for a saved contact it is the registered name, under theirs.
        CallText.networkNote(call, saved)?.let {
            Text(it, style = SuiteType.caption, color = colors.muted, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/** The round picture (a ring pulses a few times while the call rings or is dialled), the recording badge and what is known about the person. */
@Composable
internal fun CallPortrait(state: State, call: CallInfo, avatar: Dp, onIntent: (Intent) -> Unit, showContext: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CallAvatar(state, call, avatar)
        CallExtras(state, call, onIntent, showContext)
    }
}

/** The caller's round picture (or initial) inside the ring that pulses while it rings or dials. */
@Composable
internal fun CallAvatar(state: State, call: CallInfo, avatar: Dp) {
    val person = state.personOf(call)
    val reveal = rememberProgressReveal(1f)
    RingedAvatar(ringing = call.state == CallState.Ringing || call.state == CallState.Dialing, size = avatar) {
        PhoneAvatar(
            call.displayName, person?.contactId, person?.hasPhoto == true,
            Modifier.graphicsLayer { alpha = reveal.value }, size = avatar, shape = CircleShape
        )
    }
}

/** What sits under the name: the recording badge while recording, and the context lines (last message, next event) when there is room. */
@Composable
internal fun CallExtras(state: State, call: CallInfo, onIntent: (Intent) -> Unit, showContext: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (state.recording) RecordingBadge(state)
        // Any call going on, one you placed too: write down what the other person says.
        if (state.offersTranscribe(call)) {
            SuiteActionChip(
                TranscriptCopy.TRANSCRIBE, R.drawable.ic_incall_transcribe_24, { onIntent(Intent.StartTranscribing(call.id)) },
                description = "Transcribe what ${CallText.title(call)} says, on the speaker"
            )
        }
        if (call.isLive && !call.isRinging) {
            state.transcribeNotice?.let {
                Text(it, style = SuiteType.caption, color = SuiteTheme.colors.muted, textAlign = TextAlign.Center, maxLines = 3)
            }
        }
        if (showContext) CallContextLines(state, call, onIntent)
    }
}

/** Title and portrait stacked, for a short screen that scrolls. */
@Composable
internal fun CallHeader(state: State, call: CallInfo, avatar: Dp, onIntent: (Intent) -> Unit, showContext: Boolean = true) {
    Column(
        Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        CallTitle(call, state.now, saved = state.saved(call))
        CallPortrait(state, call, avatar, onIntent, showContext)
    }
}

/**
 * The round picture on a soft disc of the accent, with a fine ring just outside its edge, so it sits on the screen like a medallion rather
 * than a flat circle. While the call rings or is dialled a ring grows from it and fades three times, then rests.
 */
@Composable
private fun RingedAvatar(ringing: Boolean, size: Dp, content: @Composable () -> Unit) {
    val pulse = rememberBoundedPulse(ringing)
    val ring = SuiteTheme.colors.accent
    Box(
        Modifier.size(size + RingReach * 2).drawWithCache {
            val stroke = Stroke(RingStroke.toPx())
            val hairline = Stroke(HaloLine.toPx())
            val radius = size.toPx() / 2f
            onDrawBehind {
                drawCircle(ring.copy(alpha = HALO_FILL_ALPHA), radius + HaloGap.toPx() * 2)
                drawCircle(ring.copy(alpha = HALO_LINE_ALPHA), radius + HaloGap.toPx(), style = hairline)
                val p = pulse.value
                if (p > 0f) {
                    drawCircle(ring.copy(alpha = (1f - p) * RING_ALPHA), radius + RingReach.toPx() * p, style = stroke)
                }
            }
        },
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * The state in words, announced when it changes. While talking the line is the running timer (its digits are the same width, and a changed
 * digit rises into place), spoken as words when asked but not announced every second.
 */
@Composable
private fun CallStatusLine(call: CallInfo, now: Long) {
    val talking = call.state == CallState.Active && !call.remotelyHeld
    val spoken = if (talking) CallTimer.spoken(CallTimer.elapsedSeconds(call, now)) else CallText.spoken(call, now)
    val line = CallLine.status(call, now)
    val ink = SuiteTheme.colors.muted
    val motion = rememberMotion()
    // Connected: "Incoming call" lifts away and the timer rises into its place.
    androidx.compose.animation.AnimatedContent(
        talking,
        transitionSpec = {
            if (motion.reduced) {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            } else {
                val enter = androidx.compose.animation.fadeIn(motion.tween(Motion.STANDARD_MS)) +
                    androidx.compose.animation.slideInVertically(motion.lively()) { it / 2 }
                val exit = androidx.compose.animation.fadeOut(motion.exit()) +
                    androidx.compose.animation.slideOutVertically(motion.exit()) { -it / 2 }
                enter togetherWith exit
            }
        },
        label = "call-status"
    ) { live ->
        if (live) {
            // The running timer sits in a frosted capsule with a small accent dot: the call is live.
            Row(
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = CAPSULE_ALPHA))
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(LiveDot).clip(CircleShape).background(SuiteTheme.colors.accent))
                SuiteTicker(line, Modifier.clearAndSetSemantics { contentDescription = spoken }, SuiteType.title, SuiteTheme.colors.ink)
            }
        } else {
            Text(
                line, Modifier.semantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
                style = SuiteType.title, color = ink, textAlign = TextAlign.Center, maxLines = 2
            )
        }
    }
}

/** A red dot, "Recording" (announced once when it appears) and the recording's own timer. */
@Composable
private fun RecordingBadge(state: State) {
    val colors = SuiteTheme.colors
    val since = (state.recorder as? RecorderStatus.Recording)?.startedAt
    val seconds = if (since == null) 0L else ((state.now - since) / CallTimer.MILLIS).coerceAtLeast(0L)
    Row(
        Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.md, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(RecDot).clip(CircleShape).background(MaterialTheme.colorScheme.error))
        Text(
            RecordingCopy.RECORDING, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = SuiteType.label, color = colors.ink,
            maxLines = 1
        )
        Text(
            CallTimer.format(seconds), Modifier.clearAndSetSemantics { }, style = SuiteType.label, color = colors.muted, maxLines = 1
        )
    }
}

/** Organisation and label, place, when you last spoke, and a chip for the latest text from this number (Zyke Message). */
@Composable
private fun CallContextLines(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val context = state.contextOf(call)
    val first = listOfNotNull(context.organisation, context.label).joinToString(" · ")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        listOfNotNull(first.ifEmpty { null }, context.location, context.lastSpoke).forEach {
            Text(it, style = SuiteType.caption, color = colors.muted, textAlign = TextAlign.Center, maxLines = 2)
        }
        context.related?.let { related ->
            SuiteActionChip(
                related.preview, R.drawable.baseline_message_24, { onIntent(Intent.OpenThread(related.address)) },
                Modifier.padding(top = Spacing.xs), description = "Latest message from ${CallText.title(call)}: ${related.preview}"
            )
        }
    }
}
