package com.zyke.message.presentation.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.suite.suitePop

/**
 * One place of an [AppBottomBar]: the label, the filled glyph shown while selected, the [outline] glyph shown otherwise (the same glyph when an
 * app has no outline set) and a count to show as a badge (0 shows none).
 */
@Immutable
data class BottomBarItem(val label: String, val icon: Int, val outline: Int = icon, val badge: Int = 0)

/**
 * The bottom navigation of every Zyke app, one component: a floating pill in the style of Instagram's bar. Icons only (each place's label is
 * what TalkBack reads, with its count), on a capsule lifted off the page by a soft shadow and a hairline, with a quiet rounded highlight behind
 * the selected place that glides to the next one on a lively spring. Zyke Message's colours are the theme's, so Zyke Phone, Contacts and
 * Calendar get their own tints through `SuiteTheme` with no other difference. Five places on a 320 dp phone still get 57 dp each, and a badge's
 * count follows the text size only up to the chrome cap. [itemModifier] decorates one item by index (the guided tour anchors its targets there).
 */
@Composable
fun AppBottomBar(
    items: List<BottomBarItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: (Int) -> Modifier = { Modifier }
) {
    val haptics = rememberHaptics()
    val motion = rememberMotion()
    val scheme = MaterialTheme.colorScheme
    val dark = com.zyke.message.presentation.theme.isDarkScheme()
    val fill = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
    val highlight = scheme.onSurface.copy(alpha = if (dark) HIGHLIGHT_DARK else HIGHLIGHT_LIGHT)
    ChromeScale {
        Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = PILL_MARGIN, vertical = PILL_GAP)) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(PILL_HEIGHT)
                    .shadow(PILL_ELEVATION, PillShape, clip = false)
                    .clip(PillShape).background(fill)
                    .border(HAIRLINE, scheme.outlineVariant.copy(alpha = OUTLINE_ALPHA), PillShape)
                    .selectableGroup()
            ) {
                val slot = maxWidth / items.size.coerceAtLeast(1)
                val width = minOf(slot - INDICATOR_INSET * 2, INDICATOR_MAX)
                val place = selected.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                val at by animateDpAsState(slot * place, motion.lively(), label = "nav-highlight")
                if (selected in items.indices) {
                    Box(
                        Modifier.align(Alignment.CenterStart).offset { IntOffset((at + (slot - width) / 2).roundToPx(), 0) }
                            .size(width, INDICATOR_HEIGHT).clip(CircleShape).background(highlight)
                    )
                }
                Row(Modifier.fillMaxSize()) {
                    items.forEachIndexed { index, item ->
                        val on = index == selected
                        val source = remember { MutableInteractionSource() }
                        val spoken = item.label + if (item.badge > 0) ", ${item.badge} new" else ""
                        Box(
                            itemModifier(index).weight(1f).fillMaxHeight()
                                .selectable(
                                    selected = on, interactionSource = source, indication = null, role = Role.Tab,
                                    onClick = {
                                        if (!on) haptics.tick()
                                        onSelect(index)
                                    }
                                )
                                .semantics { contentDescription = spoken },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.pressFeedback(source, pressedScale = PRESSED_SCALE, pressedAlpha = 1f)) {
                                CompositionLocalProvider(LocalContentColor provides if (on) scheme.onSurface else scheme.onSurfaceVariant) {
                                    AnimatedTabIcon(item, selected = on)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * How much of the bottom of the page the floating [AppBottomBar] covers (the pill, its gaps and the system navigation bar), or 0 dp where no
 * bar floats over it. Scrolling content pads its end by this so its last row can scroll clear of the pill; buttons pinned to the bottom sit
 * this far up. Provided by [BarHost].
 */
val LocalBarClearance = compositionLocalOf { 0.dp }

/**
 * Lays [bar] over [content], the way Instagram's bar floats: no band behind it, the page runs to the bottom of the screen and scrolls under
 * the pill. [content] gets [LocalBarClearance] for the room the pill takes; with no [bar] (it steps aside, say while searching) it gets 0 dp.
 */
@Composable
fun BarHost(bar: (@Composable () -> Unit)?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val clearance = if (bar == null) 0.dp else barClearance()
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBarClearance provides clearance, content = content)
        if (bar != null) Box(Modifier.align(Alignment.BottomCenter)) { bar() }
    }
}

/** The height an [AppBottomBar] takes from the bottom of the screen: the pill, the gap above and below it, and the navigation bar. */
@Composable
private fun barClearance(): Dp = PILL_HEIGHT + PILL_GAP * 2 + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * A place's glyph, drawn as an outline. Choosing it fills it in: the solid glyph grows in over the outline and the outline fades out, a
 * smooth settle rather than a jump. With reduced motion the change is instant.
 */
@Composable
private fun AnimatedTabIcon(item: BottomBarItem, selected: Boolean) {
    val motion = rememberMotion()
    val fill by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motion.tween(Motion.STANDARD_MS),
        label = "tab-fill"
    )
    val icon: @Composable () -> Unit = {
        // A fixed 24 dp box: whatever a drawable's own size, the glyph never changes the pill or the label under it.
        Box(Modifier.size(ICON_SIZE), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(item.outline), contentDescription = null,
                modifier = Modifier.size(ICON_SIZE).graphicsLayer { alpha = 1f - fill }
            )
            Icon(
                painterResource(item.icon), contentDescription = null,
                modifier = Modifier.size(ICON_SIZE).graphicsLayer {
                    alpha = fill
                    val grow = FILL_FROM_SCALE + (1f - FILL_FROM_SCALE) * fill
                    scaleX = grow
                    scaleY = grow
                }
            )
        }
    }
    if (item.badge > 0) {
        val count = if (item.badge > BADGE_MAX) "$BADGE_MAX+" else item.badge.toString()
        BadgedBox(badge = { Badge(Modifier.suitePop(item.badge).clearAndSetSemantics { }) { Text(count) } }) { icon() }
    } else {
        icon()
    }
}

private const val FILL_FROM_SCALE = 0.7f
private const val HIGHLIGHT_LIGHT = 0.08f
private const val HIGHLIGHT_DARK = 0.14f
private const val OUTLINE_ALPHA = 0.5f
private const val PRESSED_SCALE = 0.86f
private const val BADGE_MAX = 99
private val PILL_HEIGHT = 60.dp
private val PILL_MARGIN = 16.dp
private val PILL_GAP = 8.dp
private val PILL_ELEVATION = 10.dp
private val PillShape = RoundedCornerShape(30.dp)
private val HAIRLINE = 0.5.dp
private val INDICATOR_HEIGHT = 44.dp
private val INDICATOR_MAX = 72.dp
private val INDICATOR_INSET = 6.dp
private val ICON_SIZE = 24.dp
