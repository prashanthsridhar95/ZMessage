package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val TrackHeight = 80.dp
private val ThumbSize = 64.dp
private val ThumbInset = 8.dp
private val EndIcon = 22.dp
private const val FILL_ALPHA = 0.18f
private const val RESET_AFTER_MS = 1500L

/**
 * Answer or decline a ringing call with one deliberate gesture: a pill track with the round thumb resting in its middle, "Decline" at
 * the left end and "Answer" at the right. Drag right to answer, left to decline; a tick is felt at a quarter and the middle of either
 * half, and letting go three quarters of the way ([SlideRules.outcome]) does it (a firmer buzz); earlier, the thumb springs back. The
 * thumb turns to the decline colour and glyph as it goes left, and the track fills behind it in that side's colour. Neither a pocket nor
 * a stray tap can answer or decline. For TalkBack the thumb is one button: a double tap answers, and Decline is its other action.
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
    BoxWithConstraints(
        modifier.fillMaxWidth().height(TrackHeight).clip(CircleShape).background(scheme.surfaceContainerHighest)
    ) {
        val half = with(LocalDensity.current) { ((maxWidth - ThumbSize - ThumbInset * 2) / 2).toPx() }.coerceAtLeast(1f)
        val signed = SlideRules.twoWay(offset.value, half)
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
                    topLeft = Offset(left, 0f), size = Size(abs(edge - centre), size.height), cornerRadius = CornerRadius(size.height / 2f)
                )
            }
        )
        // The two ends say what each way does; each fades as the thumb heads the other way.
        Row(
            Modifier.matchParentSize().padding(horizontal = Spacing.xxl).clearAndSetSemantics { },
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.graphicsLayer { alpha = 1f - SlideRules.twoWay(offset.value, half).coerceAtLeast(0f) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                SuiteIcon(R.drawable.ic_incall_end_24, tint = declineColor, size = EndIcon)
                Text("Decline", style = SuiteType.label, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1)
            }
            Row(
                Modifier.graphicsLayer { alpha = 1f + SlideRules.twoWay(offset.value, half).coerceAtMost(0f) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text("Answer", style = SuiteType.label, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1)
                SuiteIcon(R.drawable.ic_phone_call_24, tint = answerColor, size = EndIcon)
            }
        }
        val declining = signed < 0f
        Box(
            Modifier.align(Alignment.Center).offset { IntOffset(offset.value.roundToInt(), 0) }.padding(ThumbInset).size(ThumbSize)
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
}
