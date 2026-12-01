package com.zyke.message.presentation.suite

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.ChromeScale
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

/** One place of a [SuiteDock]: its glyph, the label it shows while selected, what a screen reader says, and a count to show as a dot. */
@Immutable
data class SuiteDockItem(val icon: Int, val label: String, val description: String = label, val badge: Int = 0)

/**
 * The bottom padding scrolling content needs so its last row can be scrolled clear of the [SuiteDock]: [SuiteMetrics.dockClearance] plus the
 * system navigation bar, which the dock stands above. Content that is not scrolled (a keypad, a panel) ends this far above the screen bottom.
 */
@Composable
fun suiteBottomInset(): Dp = SuiteMetrics.dockClearance + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

private val DockMaxWidth = 420.dp
private val DockPadding = Spacing.sm
private val BadgeSize = 10.dp
private const val IDLE_ALPHA = 0.72f

/**
 * The floating navigation of the suite: a rounded pill that hovers above the bottom edge instead of a full-width bar. Only the selected
 * place shows its label (it grows to take the room the others do not need); the rest are 48 dp glyphs, so up to four places fit a 320 dp
 * phone. The pill is dark in every mode, so the accent on it is the light variant. Put it at the bottom centre of a `Box` and give
 * the content [SuiteMetrics.dockClearance] of bottom padding; the dock adds the system bar inset itself. Text follows the system size
 * up to 1.3. Selecting ticks and moves through the motion funnel.
 */
@Composable
fun SuiteDock(items: List<SuiteDockItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val motion = rememberMotion()
    val haptics = rememberHaptics()
    ChromeScale {
        BoxWithConstraints(
            modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SuiteMetrics.gutter)
                .padding(bottom = SuiteMetrics.dockInset),
            contentAlignment = Alignment.BottomCenter
        ) {
            val pill = if (maxWidth < DockMaxWidth) maxWidth else DockMaxWidth
            val idle = SuiteMetrics.target
            val room = pill - DockPadding * 2 - idle * (items.size - 1)
            val wide = if (room > idle) room else idle
            Row(
                Modifier.width(pill).heightIn(min = SuiteMetrics.dockHeight).clip(CircleShape).background(colors.dock).padding(DockPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val grown by animateFloatAsState(
                        if (index == selected) 1f else 0f, animationSpec = motion.tween(Motion.QUICK_MS), label = "dock-item"
                    )
                    DockItem(item, index == selected, grown, idle + (wide - idle) * grown) {
                        if (index != selected) haptics.tick()
                        onSelect(index)
                    }
                }
            }
        }
    }
}

@Composable
private fun DockItem(item: SuiteDockItem, selected: Boolean, grown: Float, width: Dp, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    val ink = lerp(colors.dockInk.copy(alpha = IDLE_ALPHA), colors.dockOnAccent, grown)
    Box(
        Modifier.width(width).height(SuiteMetrics.target).clip(CircleShape).background(colors.dockAccent.copy(alpha = grown))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .clearAndSetSemantics { contentDescription = item.description },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Box {
                SuiteIcon(item.icon, tint = ink, size = IconSize.lg)
                if (item.badge > 0) {
                    Box(Modifier.align(Alignment.TopEnd).offset(x = Spacing.xs, y = -Spacing.xs).size(BadgeSize).clip(CircleShape)
                        .background(colors.danger))
                }
            }
            Text(
                item.label, Modifier.alpha(grown), color = ink, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1,
                softWrap = false, overflow = TextOverflow.Clip
            )
        }
    }
}
