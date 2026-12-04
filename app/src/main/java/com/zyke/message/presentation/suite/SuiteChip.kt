package com.zyke.message.presentation.suite

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.pressDip
import com.zyke.message.presentation.common.pressRipple
import com.zyke.message.presentation.common.tappableTarget
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.readableOn

private val ChipHeight = 36.dp

/**
 * A filter or choice chip: a 36 dp pill inside a 48 dp target. Chosen it is the strong wash with accent ink; not chosen it is the tray with
 * ink. [badge] (a count of missed calls, say) shows as a small accent pill after the label; say the count in [description] too. Chips
 * are single-choice (a radio role), so a row of them reads as "one of".
 */
@Composable
fun SuiteChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    badge: Int = 0,
    description: String = label
) {
    val colors = SuiteTheme.colors
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val fill = if (selected) colors.washStrong else colors.tray
    val ink = readableOn(fill, if (selected) colors.accentInk else colors.ink)
    Box(
        modifier.heightIn(min = SuiteMetrics.target)
            .selectable(
                selected = selected, interactionSource = source, indication = null, role = Role.RadioButton,
                onClick = { haptics.tick(); onClick() }
            )
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Row(
            // The ripple and the dip are the pill's own, inside its shape, not the 48 dp target's square around it.
            Modifier.pressDip(source).heightIn(min = ChipHeight).clip(CircleShape).background(fill).pressRipple(source)
                .padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) SuiteIcon(icon, tint = ink, size = IconSize.sm)
            Text(label, color = ink, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (badge > 0) {
                Text(
                    badge.coerceAtMost(MAX_BADGE).toString(), Modifier.clip(CircleShape).background(colors.accent)
                        .padding(horizontal = Spacing.sm - Spacing.xs / 2),
                    color = colors.onAccent, style = SuiteType.overline, maxLines = 1
                )
            }
        }
    }
}

private const val MAX_BADGE = 99

/**
 * A small action pill for a row inside a tray (Call, SMS and WhatsApp under a phone number): a glyph and a short label on the strong wash, a 36 dp pill in
 * a 48 dp target. Unlike [SuiteChip] it is a button, not a choice. Give each action its own glyph and say what it acts on in [description].
 */
@Composable
fun SuiteActionChip(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, description: String = label) {
    val colors = SuiteTheme.colors
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = SuiteMetrics.target).tappableTarget(source, onClick, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.pressDip(source).heightIn(min = ChipHeight).clip(CircleShape).background(colors.washStrong).pressRipple(source)
                .padding(horizontal = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SuiteIcon(icon, tint = colors.accentInk, size = IconSize.sm)
            Text(label, color = colors.accentInk, style = SuiteType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
