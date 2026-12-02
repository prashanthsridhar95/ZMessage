package com.zyke.message.presentation.suite

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.SlideSwap
import com.zyke.message.presentation.motion.enterOnce
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberEnterGate
import com.zyke.message.presentation.motion.rememberMotion

/*
 * The suite's shared motion kit (docs/SUITE_DESIGN.md, section 7a). Phone, Contacts and Calendar reuse these instead of writing their own,
 * so the three apps move the same way. Every helper asks rememberMotion() for its specs, so each is instant when system animations are off
 * or lite mode is on, and nothing loops. Specs and the entrance gate live in the motion package; this file only composes them for the suite.
 */

private const val TICKER_RISE_DP = 10
private const val POP_FROM = 1.25f
private const val TAB_SLIDE_DP = 16f

/** The gate of one screen's staggered entrance: the first showing only, kept across rotation and tab changes. Pair with [suiteEnter]. */
@Composable
fun rememberSuiteEntrance(): EnterGate = rememberEnterGate()

/**
 * A list item's one-shot entrance: it fades in while it rises 12 dp, each a little after the one before (40 ms apart, only the first eight).
 * Never replays on scroll, recomposition or when the person comes back to the tab; unchanged when motion is reduced.
 */
@Composable
fun Modifier.suiteEnter(gate: EnterGate, index: Int): Modifier = enterOnce(gate, index)

/** A press dip for a key, row or button: it shrinks to [scale] while held and springs back. Pass the source the click uses. */
@Composable
fun Modifier.suitePress(source: InteractionSource, scale: Float = Motion.PRESSED_SCALE): Modifier =
    pressFeedback(source, pressedScale = scale, pressedAlpha = 1f)

/**
 * Changes between the places of an app (Home, Dialer, History): a short shared-axis slide that follows the order of [order] (the new place
 * arrives from the right when its number is higher), with a fade, 200 ms. A fade through when the two are not neighbours is not needed:
 * the travel is only 16 dp, so a jump from the first to the third reads the same. Instant when motion is reduced.
 */
@Composable
fun <S> SuiteTabSwap(targetState: S, order: (S) -> Int, modifier: Modifier = Modifier, content: @Composable (S) -> Unit) {
    SlideSwap(
        targetState, { from, to -> order(to).compareTo(order(from)) }, modifier,
        maxSlideDp = TAB_SLIDE_DP, label = "suite-tab", content = content
    )
}

/**
 * A panel that opens and closes with a soft spring (it grows from its top edge while fading in, and closes quicker): the keypad panel, a
 * row's expanded actions. Instant when motion is reduced.
 */
@Composable
fun SuiteExpand(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val motion = rememberMotion()
    val enter = if (motion.reduced) {
        EnterTransition.None
    } else {
        expandVertically(motion.gentle<IntSize>()) + fadeIn(motion.tween(Motion.QUICK_MS))
    }
    val exit = if (motion.reduced) {
        ExitTransition.None
    } else {
        shrinkVertically(motion.exit<IntSize>(Motion.STANDARD_MS)) + fadeOut(motion.exit(Motion.QUICK_MS))
    }
    AnimatedVisibility(visible, modifier, enter, exit) { content() }
}

/**
 * A small pop when [trigger] changes (a badge whose count went up): it starts 25 % large and settles back. Nothing on the first showing, and
 * unchanged when motion is reduced.
 */
@Composable
fun Modifier.suitePop(trigger: Any?): Modifier {
    val motion = rememberMotion()
    if (motion.reduced) return this
    val scale = remember { Animatable(1f) }
    val seen = remember { booleanArrayOf(false) }
    LaunchedEffect(trigger) {
        if (seen[0]) {
            scale.snapTo(POP_FROM)
            scale.animateTo(1f, motion.snappy())
        }
        seen[0] = true
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Text whose characters tick: a character that is new or changed rises 10 dp into place while fading in (160 ms), the others stay. For the
 * number being dialled; centred by its parent. Nothing animates on the first showing, so a number that was already there just appears.
 */
@Composable
fun SuiteTicker(text: String, modifier: Modifier = Modifier, style: TextStyle = SuiteType.number, color: Color = Color.Unspecified) {
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { settled = true }
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            key(index, ch) { TickerChar(ch, remember { settled }, style, color) }
        }
    }
}

@Composable
private fun TickerChar(ch: Char, animate: Boolean, style: TextStyle, color: Color) {
    val motion = rememberMotion()
    val progress = remember { Animatable(if (animate && !motion.reduced) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) progress.animateTo(1f, motion.tween(Motion.QUICK_MS, Motion.Standard))
    }
    val rise = with(LocalDensity.current) { TICKER_RISE_DP.dp.toPx() }
    Text(
        ch.toString(),
        Modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * rise
        },
        color = color, style = style, maxLines = 1, softWrap = false
    )
}
