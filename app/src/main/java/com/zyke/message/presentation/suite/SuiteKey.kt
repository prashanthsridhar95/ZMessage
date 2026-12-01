package com.zyke.message.presentation.suite

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.theme.Spacing

private val Ring = 2.dp
private const val DIGIT = 28
private const val COMPACT_DIGIT = 24

/**
 * A key of the dial pad: a soft pebble with a little tonal depth (lighter at the top, no shadow) that dips while held and shows a thin
 * accent ring; the digit in tabular figures and, when [showLetters], its letters under it. It fills the cell it is given, so a pad of
 * twelve keys uses the screen height by weight. [spoken] is what a screen reader says ("5", "star", "zero, plus on long press"); a long
 * press (if [onLongClick] is given) buzzes and is announced with [longClickLabel]. A tap ticks. [compact] makes it a pill with a smaller digit and a stronger fill (the strong wash),
 * for a keypad that shares the screen with a list (Zyke Phone's keypad); the 48 dp target stays.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SuiteKey(
    digit: String,
    letters: String,
    spoken: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    showLetters: Boolean = true,
    compact: Boolean = false
) {
    val shape = if (compact) CircleShape else PebbleShape
    val colors = SuiteTheme.colors
    val fill = if (compact) listOf(colors.washStrong, colors.washStrong) else listOf(colors.keyTop, colors.key)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = rememberMotion()
    val haptics = rememberHaptics()
    val ring by animateFloatAsState(if (pressed) 1f else 0f, animationSpec = motion.snappy(), label = "key-ring")
    Column(
        modifier.heightIn(min = SuiteMetrics.target)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(shape)
            .background(Brush.verticalGradient(fill))
            .border(Ring, colors.accent.copy(alpha = ring), shape)
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, role = Role.Button,
                onClick = { haptics.tick(); onClick() },
                onLongClickLabel = longClickLabel,
                onLongClick = onLongClick?.let { long -> { haptics.longPress(); long() } }
            )
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val size = if (compact) COMPACT_DIGIT.sp else DIGIT.sp
        Text(digit, style = SuiteType.number.copy(fontSize = size), fontWeight = FontWeight.Medium, maxLines = 1)
        if (showLetters && letters.isNotEmpty()) {
            Text(letters, Modifier.padding(top = Spacing.xs / 2), style = SuiteType.overline, color = colors.muted, maxLines = 1)
        }
    }
}
