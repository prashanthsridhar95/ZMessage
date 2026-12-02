package com.zyke.message.presentation.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.motion.Motion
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
 * The bottom navigation of every Zyke app: Zyke Message's own bar, shared. A full-width Material bar under a hairline, the selected place
 * showing its filled glyph in the indicator pill and every label in one line. Zyke Message's colours are the theme's, so Zyke Phone, Contacts
 * and Calendar get their own accent through `SuiteTheme` (the indicator is the accent wash) with no other difference. Five places on a 320 to
 * 360 dp phone get 64 to 72 dp each: the labels follow the text size only up to 1.3, and a label that still does not fit shrinks (one line,
 * never wrapped or cut mid-word). [itemModifier] decorates one item by index (the guided tour anchors its targets there).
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
    Column(modifier) {
        HorizontalDivider(
            Modifier.padding(horizontal = DIVIDER_INSET),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = DIVIDER_ALPHA)
        )
        ChromeScale {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                items.forEachIndexed { index, item ->
                    NavigationBarItem(
                        modifier = itemModifier(index),
                        selected = index == selected,
                        onClick = {
                            if (index != selected) haptics.tick()
                            onSelect(index)
                        },
                        icon = { AnimatedTabIcon(item, selected = index == selected) },
                        label = {
                            FitText(
                                item.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                                minScale = LABEL_MIN_SCALE
                            )
                        }
                    )
                }
            }
        }
    }
}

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
        BadgedBox(badge = { Badge(Modifier.suitePop(item.badge)) { Text(count) } }) { icon() }
    } else {
        icon()
    }
}

private const val FILL_FROM_SCALE = 0.7f
private const val LABEL_MIN_SCALE = 0.7f
private const val DIVIDER_ALPHA = 0.4f
private const val BADGE_MAX = 99
private val DIVIDER_INSET = 8.dp
private val ICON_SIZE = 24.dp
