package com.zyke.message.presentation.suite

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.MotionSpecs
import com.zyke.message.presentation.motion.rememberMotion

/*
 * The places of a suite app (Phone: Home, Dialer, History; Contacts; Calendar's views) share one tab host. A tab that has been shown stays
 * composed (a few at most), so coming back to it is a fade and a 12 dp slide, not a rebuild: its scroll position, typed text and decoded
 * photos are all still there, and nothing is measured from scratch. The tab left behind is inert (no touches, hidden from a screen reader,
 * focus dropped) and costs no drawing while it is invisible.
 */

private const val TAB_OFFSET_DP = 12f
private const val KEEP_ALIVE = 3

/** Which tabs are composed, and which way the last change went. Plain state: it only changes together with the target, which recomposes the host. */
private class TabHost<S>(val first: S) {
    val kept = ArrayList<S>()
    var side = 0
    var settled = false
    private var current: S = first

    fun show(target: S, order: (S) -> Int, keep: Int) {
        if (target != current) {
            side = order(target).compareTo(order(current))
            current = target
        }
        kept.remove(target)
        kept.add(target)
        while (kept.size > keep) kept.removeAt(0)
    }
}

/**
 * Changes between the places of an app: the new place fades in (180 ms) while it slides 12 dp from the side its number lies on, and the old
 * one fades out faster (90 ms), so a change reads as one quick shared-axis move. The most recent [keepAlive] places stay composed, so a change back is
 * instant. Instant when motion is reduced. Never animates the size or position of the content, only its opacity and a small shift.
 */
@Composable
fun <S> SuiteTabSwap(
    targetState: S,
    order: (S) -> Int,
    modifier: Modifier = Modifier,
    keepAlive: Int = KEEP_ALIVE,
    content: @Composable (S) -> Unit
) {
    val motion = rememberMotion()
    val host = remember { TabHost(targetState) }
    host.show(targetState, order, keepAlive.coerceAtLeast(2))
    val offsetPx = with(LocalDensity.current) { TAB_OFFSET_DP.dp.toPx() }
    LaunchedEffect(host) { host.settled = true }
    Box(modifier) {
        host.kept.sortedBy(order).forEach { tab ->
            key(tab) {
                TabLayer(tab == targetState, !host.settled && tab == host.first, host.side, motion, offsetPx) { content(tab) }
            }
        }
    }
}

@Composable
private fun TabLayer(active: Boolean, initial: Boolean, side: Int, motion: MotionSpecs, offsetPx: Float, content: @Composable () -> Unit) {
    val progress = remember { Animatable(if (active && initial) 1f else 0f) }
    val direction = remember { floatArrayOf(0f) }
    val focus = LocalFocusManager.current
    LaunchedEffect(active, motion) {
        direction[0] = (if (active) side else -side).toFloat()
        if (!active) focus.dropFocus()
        val spec = if (active) motion.tween<Float>(Motion.TAB_MS) else motion.exit<Float>(Motion.INSTANT_MS)
        progress.animateTo(if (active) 1f else 0f, spec)
    }
    Box(
        Modifier.fillMaxSize().zIndex(if (active) 1f else 0f)
            .graphicsLayer {
                val shown = progress.value
                alpha = shown
                translationX = (1f - shown) * offsetPx * direction[0]
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .then(if (active) Modifier else Modifier.inert())
    ) { content() }
}

private fun FocusManager.dropFocus() = clearFocus(force = true)

/** A place that is out of sight: it takes the touches that would reach it (nothing under the shown place) and says nothing to a screen reader. */
private fun Modifier.inert(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}.clearAndSetSemantics { }
