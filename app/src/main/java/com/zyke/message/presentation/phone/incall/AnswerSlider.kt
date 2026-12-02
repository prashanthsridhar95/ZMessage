package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.SlideRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.ShimmerMotion
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.motion.rememberShimmerSweep
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val TrackHeight = 72.dp
private val ThumbSize = 56.dp
private val ThumbInset = 8.dp
private const val FILL_ALPHA = 0.22f
private const val BAND_SHARE = 0.4f
private const val SHIMMER_ALPHA = 0.85f
private const val RESET_AFTER_MS = 1500L

/**
 * Slide to answer: a pill track with a round thumb (56 dp) at its start and the words in the space after it, which a highlight passes over twice and
 * then leaves alone. Drag the thumb right: a tick is felt at a quarter, the middle and the answering point, and letting go past
 * [SlideRules.ANSWER_AT] answers (a firmer buzz); letting go earlier springs back. One gesture only. For TalkBack the thumb is one action,
 * [description], also reachable by double tap; the spring and the shimmer are instant or absent when motion is reduced.
 */
@Composable
internal fun SlideToAnswer(label: String, description: String, onAnswer: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val motion = rememberMotion()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var zone by remember { mutableIntStateOf(0) }
    val shimmer = rememberShimmerSweep(true)
    BoxWithConstraints(
        modifier.fillMaxWidth().height(TrackHeight).clip(CircleShape).background(colors.washStrong).drawBehind {
            val reach = offset.value + (ThumbSize + ThumbInset * 2).toPx()
            drawRect(colors.accent.copy(alpha = FILL_ALPHA), size = Size(reach, size.height))
        }
    ) {
        val reach = with(LocalDensity.current) { (maxWidth - ThumbSize - ThumbInset * 2).toPx() }.coerceAtLeast(1f)
        val inkBand = colors.paper.copy(alpha = SHIMMER_ALPHA)
        Text(
            label,
            Modifier.align(Alignment.Center).padding(start = ThumbSize + ThumbInset * 2, end = ThumbInset).graphicsLayer {
                alpha = SlideRules.labelAlpha(SlideRules.progress(offset.value, reach))
                compositingStrategy = CompositingStrategy.Offscreen
            }.drawWithContent {
                drawContent()
                val at = shimmer.value
                if (at > ShimmerMotion.IDLE) {
                    val band = size.width * BAND_SHARE
                    val start = at * (size.width + band) - band
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, inkBand, Color.Transparent), start, start + band),
                        blendMode = BlendMode.SrcAtop
                    )
                }
            },
            style = SuiteType.label, color = colors.accentInk, maxLines = 1
        )
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.padding(ThumbInset).size(ThumbSize).clip(CircleShape)
                .background(colors.accent)
                .draggable(
                    rememberDraggableState { delta ->
                        val next = (offset.value + delta).coerceIn(0f, reach)
                        val now = SlideRules.zone(SlideRules.progress(next, reach))
                        if (now > zone) haptics.detent()
                        zone = now
                        scope.launch { offset.snapTo(next) }
                    },
                    Orientation.Horizontal,
                    onDragStopped = {
                        zone = 0
                        if (SlideRules.answers(SlideRules.progress(offset.value, reach))) {
                            haptics.answer()
                            offset.animateTo(reach, motion.snappy())
                            onAnswer()
                            // If the call is still ringing a moment later (the phone refused), the thumb comes home.
                            delay(RESET_AFTER_MS)
                        }
                        offset.animateTo(0f, motion.snappy())
                    }
                )
                .semantics {
                    role = Role.Button
                    contentDescription = description
                    onClick(label = description) { haptics.answer(); onAnswer(); true }
                },
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(R.drawable.ic_phone_call_24, tint = colors.onAccent, size = 32.dp)
        }
    }
}
