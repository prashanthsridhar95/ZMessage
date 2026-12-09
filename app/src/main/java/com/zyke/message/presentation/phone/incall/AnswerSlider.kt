package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.SlideOutcome
import com.zyke.message.domain.phone.incall.SlideRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.rememberBoundedPulse
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.roundToInt

private val TrackHeight = 84.dp
private val ThumbSize = 68.dp
private val ThumbInset = 8.dp
private val EndIcon = 24.dp
private const val TRACK_ALPHA = 0.12f
/** The track is fully shown once the button is this share of the way to either end. */
private const val TRACK_FULL_AT = 0.3f
/** The arrows are gone by the time the button is this far (1 / this) along. */
private const val ARROW_FADE = 4f
private const val ARROW_DIM = 0.55f
private val NudgeReach = 10.dp
private val ArrowGap = 2.dp
private val ArrowSize = 22.dp
private const val DISC_ALPHA = 0.16f
private const val HALO_ALPHA = 0.5f
private const val FILL_ALPHA = 0.18f
private const val RESET_AFTER_MS = 1500L

/**
 * Answer or decline a ringing call with one deliberate gesture. At rest there is no track: the round accent button sits in the middle
 * with arrows either side, sways left and right a few times while the call rings, and one line under it says what to do. Dragging
 * brings the track up and, at the end the button heads for, a tinted disc with that side's glyph (red hang-up left, phone right); the
 * button blends to the decline colour going left. A tick is felt at a quarter and the middle of either half, and letting go three
 * quarters of the way ([SlideRules.outcome]) does it (a firmer buzz); earlier, the button springs back. Neither a pocket nor a stray tap
 * can answer or decline. For TalkBack the button is one button: a double tap answers, and Decline is its other action.
 */
@Composable
internal fun AnswerOrDecline(who: String, onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val scheme = MaterialTheme.colorScheme
    val motion = rememberMotion()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var zone by remember { mutableIntStateOf(0) }
    val answerColor = colors.accent
    val declineColor = scheme.error
    val answerText = "Answer the call from $who"
    val declineText = "Decline the call from $who"
    val pulse = rememberBoundedPulse(true)
    // How far either way the slide goes, as last laid out: the hint under it reads it to fade as the slide starts.
    var reach by remember { mutableFloatStateOf(1f) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(TrackHeight)) {
            val half = with(LocalDensity.current) { ((maxWidth - ThumbSize - ThumbInset * 2) / 2).toPx() }.coerceAtLeast(1f)
            val nudge = with(LocalDensity.current) { NudgeReach.toPx() }
            reach = half
            val signed = SlideRules.twoWay(offset.value, half)
            // No track at rest: it rises with the drag, so what each way does is seen only while sliding.
            Box(
                Modifier.matchParentSize().drawBehind {
                    val s = abs(SlideRules.twoWay(offset.value, half))
                    if (s > 0f) {
                        drawRoundRect(
                            scheme.onSurface.copy(alpha = TRACK_ALPHA * s.coerceAtMost(TRACK_FULL_AT) / TRACK_FULL_AT),
                            cornerRadius = CornerRadius(size.height / 2f)
                        )
                    }
                }
            )
            // The colour of the side the thumb is heading to fills the track from the middle to the thumb.
            Box(
                Modifier.matchParentSize().drawBehind {
                    val s = SlideRules.twoWay(offset.value, half)
                    if (s == 0f) return@drawBehind
                    val centre = size.width / 2f
                    val edge = centre + offset.value + (if (s > 0f) 1 else -1) * (ThumbSize / 2 + ThumbInset).toPx()
                    val left = minOf(centre, edge)
                    drawRoundRect(
                        (if (s > 0f) answerColor else declineColor).copy(alpha = FILL_ALPHA * abs(s) + FILL_ALPHA / 2),
                        topLeft = Offset(left, 0f), size = Size(abs(edge - centre), size.height),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                }
            )
            // Each end is a tinted disc with its glyph, where the thumb goes to do it; each fades as the thumb heads the other way.
            Row(
                Modifier.matchParentSize().padding(ThumbInset).clearAndSetSemantics { },
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                EndDisc(R.drawable.ic_incall_end_24, declineColor) { (-SlideRules.twoWay(offset.value, half)).coerceIn(0f, 1f) }
                EndDisc(R.drawable.ic_phone_call_24, answerColor) { SlideRules.twoWay(offset.value, half).coerceIn(0f, 1f) }
            }
            // At rest, arrows on both sides of the button say it slides either way; they fade as soon as it moves.
            Row(
                Modifier.align(Alignment.Center).clearAndSetSemantics { }
                    .graphicsLayer { alpha = (1f - abs(SlideRules.twoWay(offset.value, half)) * ARROW_FADE).coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(ArrowGap), verticalAlignment = Alignment.CenterVertically
            ) {
                Arrows(declineColor, pointsLeft = true)
                Box(Modifier.size(ThumbSize + ThumbInset * 2))
                Arrows(answerColor, pointsLeft = false)
            }
            val declining = signed < 0f
            Box(
                Modifier.align(Alignment.Center)
                    .offset {
                        // While it rings and nobody touches it, the button sways left and right a few times: it can be slid both ways.
                        val sway = if (offset.value == 0f) sin(pulse.value * 2f * PI.toFloat()) * nudge else 0f
                        IntOffset((offset.value + sway).roundToInt(), 0)
                    }
                    .padding(ThumbInset).size(ThumbSize)
                    .drawBehind {
                        val p = pulse.value
                        val reach = size.minDimension / 2f + ThumbInset.toPx() * p
                        if (p > 0f) drawCircle(answerColor.copy(alpha = (1f - p) * HALO_ALPHA), reach)
                    }
                    .clip(CircleShape)
                    .background(lerp(answerColor, declineColor, (-signed).coerceIn(0f, 1f)))
                    .draggable(
                        rememberDraggableState { delta ->
                            val next = (offset.value + delta).coerceIn(-half, half)
                            val now = SlideRules.zone(abs(SlideRules.twoWay(next, half)))
                            if (now > zone) haptics.detent()
                            zone = now
                            scope.launch { offset.snapTo(next) }
                        },
                        Orientation.Horizontal,
                        onDragStopped = {
                            zone = 0
                            when (SlideRules.outcome(SlideRules.twoWay(offset.value, half))) {
                                SlideOutcome.ANSWER -> {
                                    haptics.answer()
                                    offset.animateTo(half, motion.snappy())
                                    onAnswer()
                                    delay(RESET_AFTER_MS)
                                }
                                SlideOutcome.DECLINE -> {
                                    haptics.reject()
                                    offset.animateTo(-half, motion.snappy())
                                    onDecline()
                                    delay(RESET_AFTER_MS)
                                }
                                SlideOutcome.NONE -> Unit
                            }
                            // Still ringing a moment later (the phone refused): the thumb comes home.
                            offset.animateTo(0f, motion.snappy())
                        }
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = "$answerText. Slide right to answer, left to decline"
                        onClick(label = answerText) { haptics.answer(); onAnswer(); true }
                        customActions = listOf(CustomAccessibilityAction(declineText) { haptics.reject(); onDecline(); true })
                    },
                contentAlignment = Alignment.Center
            ) {
                SuiteIcon(
                    if (declining) R.drawable.ic_incall_end_24 else R.drawable.ic_phone_call_24,
                    tint = if (declining) scheme.onError else colors.onAccent, size = 30.dp
                )
            }
        }
        // Under it, the gesture in words; gone once the slide starts, when the ends say it instead.
        Text(
            "Slide right to answer, left to decline",
            Modifier.fillMaxWidth().clearAndSetSemantics { }.graphicsLayer { alpha = 1f - abs(SlideRules.twoWay(offset.value, reach)) },
            style = SuiteType.caption, color = colors.muted, maxLines = 1, textAlign = TextAlign.Center
        )
    }
}

/** A tinted disc at one end of the track with that end's glyph; [visibility] is read while drawing, so the drag does not recompose it. */
@Composable
private fun EndDisc(icon: Int, tint: Color, visibility: () -> Float) {
    Box(
        Modifier.graphicsLayer { alpha = visibility() }.size(ThumbSize).clip(CircleShape).background(tint.copy(alpha = DISC_ALPHA)),
        contentAlignment = Alignment.Center
    ) {
        SuiteIcon(icon, tint = tint, size = EndIcon)
    }
}

/** Two chevrons pointing the way the button slides on this side, the second fainter, in that side's colour. */
@Composable
private fun Arrows(tint: Color, pointsLeft: Boolean) {
    Row(Modifier.graphicsLayer { rotationZ = if (pointsLeft) HALF_TURN else 0f }, verticalAlignment = Alignment.CenterVertically) {
        SuiteIcon(R.drawable.baseline_chevron_right_24, Modifier.graphicsLayer { alpha = 1f }, tint = tint, size = ArrowSize)
        SuiteIcon(R.drawable.baseline_chevron_right_24, Modifier.graphicsLayer { alpha = ARROW_DIM }, tint = tint, size = ArrowSize)
    }
}

private const val HALF_TURN = 180f
