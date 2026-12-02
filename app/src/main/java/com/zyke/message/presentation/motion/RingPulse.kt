package com.zyke.message.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember

/** The numbers of the bounded ring: a pulse takes [PULSE_MS] and there are at most [PULSES] of them per start. */
object RingMotion {
    const val PULSE_MS = 1400
    const val PULSES = 3
}

/**
 * A ring that grows from the avatar and fades, a few times and then rests: 0 to 1 once per pulse while [active], [RingMotion.PULSES] pulses
 * per time [active] turns true (a call that rings or is being dialled), and never an endless loop. Read the value while drawing. Stays at 0
 * (nothing drawn) when motion is reduced or [active] is false.
 */
@Composable
fun rememberBoundedPulse(active: Boolean, pulses: Int = RingMotion.PULSES): State<Float> {
    val motion = rememberMotion()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active, motion.reduced) {
        progress.snapTo(0f)
        if (active && !motion.reduced) {
            repeat(pulses) {
                progress.snapTo(0f)
                progress.animateTo(1f, motion.tween(RingMotion.PULSE_MS, Motion.Standard))
            }
            progress.snapTo(0f)
        }
    }
    return progress.asState()
}
