package com.zyke.message.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay

/** The numbers of the one-shot shimmer: a sweep takes [SWEEP_MS], there are [SWEEPS] of them, [PAUSE_MS] apart. */
object ShimmerMotion {
    const val SWEEP_MS = 1100
    const val SWEEPS = 2
    const val PAUSE_MS = 500L
    const val IDLE = -1f
}

/**
 * A highlight that passes over a label a couple of times and then rests (never an endless loop): 0 to 1 across the label for each sweep, and
 * [ShimmerMotion.IDLE] (nothing drawn) the rest of the time. Starts again when [active] turns true. Stays idle when motion is reduced.
 */
@Composable
fun rememberShimmerSweep(active: Boolean): State<Float> {
    val motion = rememberMotion()
    val progress = remember { Animatable(ShimmerMotion.IDLE) }
    LaunchedEffect(active, motion.reduced) {
        progress.snapTo(ShimmerMotion.IDLE)
        if (active && !motion.reduced) {
            repeat(ShimmerMotion.SWEEPS) {
                progress.snapTo(0f)
                progress.animateTo(1f, motion.tween(ShimmerMotion.SWEEP_MS, Motion.Standard))
                delay(ShimmerMotion.PAUSE_MS)
            }
            progress.snapTo(ShimmerMotion.IDLE)
        }
    }
    return progress.asState()
}
