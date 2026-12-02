package com.zyke.message.presentation.phone.incall

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val BigButton = 80.dp
private val ControlButton = 64.dp
private val EndHeight = 64.dp
private val ThumbSize = 72.dp
private val TrackHeight = 80.dp
private val ThumbInset = 4.dp
private const val ANSWER_SHARE = 0.8f
private const val DISABLED_ALPHA = 0.4f

/**
 * The big pebble button of a call (Decline): a label under it, one 48 dp-plus target around both, and a spoken [description] (what it does to
 * which call).
 */
@Composable
internal fun CallPebbleButton(
    label: String,
    icon: Int,
    fill: Color,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label
) {
    Column(
        modifier.tappable(onClick, onClickLabel = description, tick = true).clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(Modifier.size(BigButton).clip(PebbleShape).background(fill), contentAlignment = Alignment.Center) {
            SuiteIcon(icon, tint = ink, size = 32.dp)
        }
        Text(label, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Swipe to answer: a track with the accent thumb at its start. Dragging it to the far end answers; let go earlier and it springs back. A light
 * tick is felt the moment the thumb passes the answering point. For TalkBack the thumb is one action, "[description]". Instant (no spring) when
 * motion is reduced.
 */
@Composable
internal fun SwipeToAnswer(label: String, description: String, onAnswer: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val motion = rememberMotion()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var crossed by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth().height(TrackHeight).clip(CircleShape).background(colors.washStrong)) {
        val reach = with(LocalDensity.current) { (maxWidth - ThumbSize - ThumbInset * 2).toPx() }.coerceAtLeast(1f)
        Text(
            label, Modifier.align(Alignment.Center).graphicsLayer { alpha = 1f - (offset.value / reach).coerceIn(0f, 1f) },
            style = SuiteType.title, color = colors.accentInk, maxLines = 1
        )
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.padding(ThumbInset).size(ThumbSize).clip(PebbleShape)
                .background(colors.accent)
                .draggable(
                    rememberDraggableState { delta ->
                        val next = (offset.value + delta).coerceIn(0f, reach)
                        if (!crossed && next >= reach * ANSWER_SHARE) {
                            crossed = true
                            haptics.confirm()
                        } else if (crossed && next < reach * ANSWER_SHARE) {
                            crossed = false
                        }
                        scope.launch { offset.snapTo(next) }
                    },
                    Orientation.Horizontal,
                    onDragStopped = {
                        val answered = offset.value >= reach * ANSWER_SHARE
                        crossed = false
                        if (answered) onAnswer()
                        offset.animateTo(0f, motion.snappy())
                    }
                )
                .semantics { onClick(label = description) { onAnswer(); true } },
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(R.drawable.ic_phone_call_24, tint = colors.onAccent, size = 32.dp)
        }
    }
}

/**
 * One control of an ongoing call (Mute, Keypad, Speaker, Hold, Add call, Merge): a pebble with a glyph and a word under it. [on] fills it with
 * the accent (muted, on hold, speaker on). A control the call cannot use is dimmed and ignores taps but keeps its place, so the grid never shifts.
 */
@Composable
internal fun CallControl(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    enabled: Boolean = true,
    description: String = label,
    alert: Boolean = false
) {
    val colors = SuiteTheme.colors
    val motion = rememberMotion()
    val onFill = if (alert) MaterialTheme.colorScheme.error else colors.accent
    val fill by animateColorAsState(if (on) onFill else colors.washStrong, motion.tween(Motion.QUICK_MS), label = "control-fill")
    val ink by animateColorAsState(
        if (on) (if (alert) MaterialTheme.colorScheme.onError else colors.onAccent) else colors.accentInk, motion.tween(Motion.QUICK_MS),
        label = "control-ink"
    )
    Column(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA).heightIn(min = ControlButton)
            .tappable(onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = if (on) "$description, on" else description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Box(
            Modifier.size(ControlButton).clip(PebbleShape).background(fill),
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = ink)
        }
        Text(
            label, style = SuiteType.caption, color = colors.ink, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The wide red End call button under the controls: a full pill, 64 dp high, the glyph and the words. */
@Composable
internal fun CallEndButton(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, description: String = label) {
    Row(
        modifier.fillMaxWidth().heightIn(min = EndHeight).clip(CircleShape).background(MaterialTheme.colorScheme.error)
            .tappable(onClick, onClickLabel = description, tick = true)
            .padding(horizontal = Spacing.lg)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(icon, Modifier.padding(end = Spacing.sm), tint = MaterialTheme.colorScheme.onError, size = 28.dp)
        Text(label, color = MaterialTheme.colorScheme.onError, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A row of controls; each child takes an equal share with `Modifier.weight(1f)`. */
@Composable
internal fun ControlRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top,
        content = content
    )
}

/** The width a panel or a row of the call screen may take on a wide screen. */
internal val CallContentWidth: Dp = 480.dp
