package com.zyke.message.presentation.suite

import androidx.compose.foundation.LocalIndication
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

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
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE, pressedAlpha = 1f)
            .selectable(
                selected = selected, interactionSource = source, indication = LocalIndication.current, role = Role.RadioButton,
                onClick = { haptics.tick(); onClick() }
            )
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.heightIn(min = ChipHeight).clip(CircleShape).background(fill)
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
    Box(
        modifier.heightIn(min = SuiteMetrics.target).tappable(onClick, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.heightIn(min = ChipHeight).clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SuiteIcon(icon, tint = colors.accentInk, size = IconSize.sm)
            Text(label, color = colors.accentInk, style = SuiteType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** [preferred] when it reads on [fill] (4.5:1, WCAG AA), else black or white, whichever reads better: no palette gives pale on pale. */
internal fun readableOn(fill: Color, preferred: Color): Color {
    fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + CONTRAST_OFFSET) / (lo + CONTRAST_OFFSET)
    }
    if (contrast(preferred, fill) >= READABLE) return preferred
    val black = Color.Black
    val white = Color.White
    return if (contrast(black, fill) >= contrast(white, fill)) black else white
}

private const val READABLE = 4.5f
private const val CONTRAST_OFFSET = 0.05f
