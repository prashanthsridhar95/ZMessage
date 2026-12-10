package com.zyke.message.presentation.phone.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.screening.CallRisk
import com.zyke.message.domain.phone.screening.CallTranscript
import com.zyke.message.domain.phone.screening.RiskLevel
import com.zyke.message.domain.phone.screening.TranscribeStatus
import com.zyke.message.domain.phone.screening.TranscriptRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.rememberBoundedPulse
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/** Words a person reads on the transcript; said once here so the screen and the docs agree. */
internal object TranscriptCopy {
    const val TRANSCRIBE = "Transcribe"
    const val TRANSCRIBE_HINT = "Answer on the speaker and read what they say"
    const val LISTENING = "Transcribing on the speaker"
    const val STARTING = "Getting ready to listen…"
    const val WAITING = "Listening for the caller…"
    const val STOP = "Stop"
    const val AGAIN = "Start again"
    const val STOPPED = "Transcript"
    const val PRIVACY = "They can hear you. Written on this phone, gone after the call."
}

/**
 * The live transcript of a call answered with "Transcribe": a frosted sheet with the finished sentences, newest at the bottom, and the
 * words still being heard dimmed under them. The head says it is listening (a soft pulse of the accent) with Stop beside it; the foot says
 * plainly that the caller hears the room and that nothing is kept. Talk by just speaking (or Mute), and hang up with End call below.
 */
@Composable
internal fun TranscriptPanel(transcript: CallTranscript, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    Column(
        modifier.fillMaxWidth().clip(PanelShape).background(glass()).padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        TranscriptHead(transcript, onIntent)
        val problem = transcript.status.message
        if (problem != null) {
            Text(
                problem, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = SuiteType.body, color = colors.muted
            )
        }
        TranscriptLines(transcript, Modifier.weight(1f))
        Text(TranscriptCopy.PRIVACY, style = SuiteType.caption, color = colors.muted, maxLines = 2)
    }
}

@Composable
private fun TranscriptHead(transcript: CallTranscript, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val title = when (transcript.status) {
        TranscribeStatus.STARTING -> TranscriptCopy.STARTING
        TranscribeStatus.LISTENING -> TranscriptCopy.LISTENING
        else -> TranscriptCopy.STOPPED
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ListeningDot(transcript.active)
        Text(title, Modifier.weight(1f), style = SuiteType.label, color = colors.ink, maxLines = 1)
        val callId = transcript.callId
        val (word, action) = if (transcript.active) {
            TranscriptCopy.STOP to Intent.StopTranscribing
        } else {
            TranscriptCopy.AGAIN to callId?.let { Intent.StartTranscribing(it) }
        }
        if (action != null) {
            Text(
                word,
                Modifier.clip(CircleShape).tappable({ onIntent(action) }, onClickLabel = "$word transcribing")
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                style = SuiteType.label, color = colors.accent, maxLines = 1
            )
        }
    }
}

/** A small accent dot; while listening it breathes a few times, then rests lit. */
@Composable
private fun ListeningDot(active: Boolean) {
    val colors = SuiteTheme.colors
    val pulse = rememberBoundedPulse(active)
    Box(
        Modifier.size(Dot).graphicsLayer { val p = pulse.value; scaleX = 1f + p * DOT_GROW; scaleY = 1f + p * DOT_GROW }
            .clip(CircleShape).background(if (active) colors.accent else colors.muted)
    )
}

@Composable
private fun TranscriptLines(transcript: CallTranscript, modifier: Modifier) {
    val colors = SuiteTheme.colors
    val list = rememberLazyListState()
    val motion = rememberMotion()
    val count = transcript.lines.size + if (transcript.partial.isNotBlank()) 1 else 0
    LaunchedEffect(count, transcript.partial.length) {
        if (count > 0) {
            if (motion.reduced) list.scrollToItem(count - 1) else list.animateScrollToItem(count - 1)
        }
    }
    if (count == 0) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (transcript.active) {
                val waiting = if (transcript.silent) TranscriptRules.SILENT else TranscriptCopy.WAITING
                Text(waiting, style = SuiteType.body, color = colors.muted, textAlign = TextAlign.Center)
            }
        }
        return
    }
    LazyColumn(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        state = list, verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        // A line keeps its place once heard (the oldest only drop off a very long call), so its position is its key.
        items(transcript.lines.size, key = { it }) { at ->
            Text(transcript.lines[at], style = SuiteType.title, color = colors.ink)
        }
        if (transcript.partial.isNotBlank()) {
            item(key = PARTIAL_KEY) {
                Text(transcript.partial, style = SuiteType.title.copy(fontStyle = FontStyle.Italic), color = colors.muted)
            }
        }
    }
}

private val PanelShape = RoundedCornerShape(24.dp)
private val Dot = 8.dp
private const val DOT_GROW = 0.6f
private const val PARTIAL_KEY = "partial"

/**
 * The spam or scam warning under the caller's name: "Likely scam" in the error colours with the reason beside it ("Asks for a one-time
 * code"), or a quieter "Be careful". It appears as soon as the network's label is known and updates as the transcript adds signs.
 */
@Composable
internal fun RiskBanner(risk: CallRisk, modifier: Modifier = Modifier) {
    val title = risk.title ?: return
    val loud = risk.level == RiskLevel.SCAM || risk.level == RiskLevel.SPAM
    val fill = if (loud) MaterialTheme.colorScheme.errorContainer else SuiteTheme.colors.washStrong
    val ink = if (loud) MaterialTheme.colorScheme.onErrorContainer else SuiteTheme.colors.ink
    Row(
        modifier.clip(RiskShape).background(fill).padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .semantics(mergeDescendants = true) { liveRegion = if (loud) LiveRegionMode.Assertive else LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_incall_warning_24), null, Modifier.size(RiskIcon), tint = ink)
        Text(title, style = SuiteType.label, color = ink, maxLines = 1)
        risk.reason?.let { Text(it, Modifier.weight(1f, fill = false), style = SuiteType.caption, color = ink, maxLines = 2) }
    }
}

private val RiskIcon = 18.dp
private val RiskShape = RoundedCornerShape(16.dp)
