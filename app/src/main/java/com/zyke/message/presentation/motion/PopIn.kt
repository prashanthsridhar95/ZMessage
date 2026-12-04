package com.zyke.message.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

private const val POP_FROM = 0.72f
private const val POP_STEP_MS = 40L
private const val POP_PEAK = 1.14f
private const val SCREEN_FROM = 0.96f

/**
 * Grows the element into place from a little smaller, fading in, with a small overshoot ([MotionSpecs.lively]); the [index]th of a group
 * starts [POP_STEP_MS] after the one before, so a grid of controls arrives as a ripple rather than all at once. Plays when first composed.
 * Read in graphicsLayer, so nothing recomposes; the modifier is returned unchanged when motion is reduced.
 */
@Composable
fun Modifier.popIn(index: Int = 0): Modifier {
    val motion = rememberMotion()
    if (motion.reduced) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * POP_STEP_MS)
        progress.animateTo(1f, motion.lively())
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        val s = POP_FROM + (1f - POP_FROM) * p
        scaleX = s
        scaleY = s
    }
}

/**
 * A short bounce each time [key] changes after the first showing: the icon of a toggle answering the tap (Mute, Speaker, Hold).
 * Read in graphicsLayer; unchanged when motion is reduced.
 */
@Composable
fun Modifier.popOnChange(key: Any?): Modifier {
    val motion = rememberMotion()
    if (motion.reduced) return this
    val scale = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(key) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        scale.animateTo(POP_PEAK, motion.tween(Motion.INSTANT_MS))
        scale.animateTo(1f, motion.lively())
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** A whole screen arriving: it fades in while it settles from a touch smaller, once, on the emphasized curve. Unchanged when reduced. */
@Composable
fun Modifier.screenEnter(): Modifier {
    val motion = rememberMotion()
    if (motion.reduced) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, motion.tween(Motion.EMPHASIZED_MS, Motion.Emphasized)) }
    return graphicsLayer {
        val p = progress.value
        alpha = p
        val s = SCREEN_FROM + (1f - SCREEN_FROM) * p
        scaleX = s
        scaleY = s
    }
}
