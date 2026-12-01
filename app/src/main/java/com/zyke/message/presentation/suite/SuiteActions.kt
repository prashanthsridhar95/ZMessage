package com.zyke.message.presentation.suite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

/** How loud a [SuiteActionButton] is: the accent fill, the accent wash, or only accent-coloured words. */
enum class SuiteActionStyle { Primary, Secondary, Quiet }

/** What a suite button does: a label, an optional glyph, and what a screen reader says (defaults to the label; say what it acts on). */
@Immutable
data class SuiteAction(
    val label: String,
    val onClick: () -> Unit,
    val icon: Int? = null,
    val enabled: Boolean = true,
    val description: String = label
)

private val BigHeight = 56.dp
private const val DISABLED_ALPHA = 0.45f

/**
 * The suite's button: a full pill, 56 dp high (48 dp for [SuiteActionStyle.Quiet]), a bold label and an optional glyph. [Primary][SuiteActionStyle.Primary]
 * is the accent with the on-accent label, [Secondary][SuiteActionStyle.Secondary] the strong wash with accent ink, [Quiet][SuiteActionStyle.Quiet] no fill.
 * A disabled button stays readable (a lighter fill, never unreadable grey) and ignores taps. A confirmed tap ticks.
 */
@Composable
fun SuiteActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    style: SuiteActionStyle = SuiteActionStyle.Primary,
    enabled: Boolean = true,
    description: String = label
) {
    val colors = SuiteTheme.colors
    val fill = when (style) {
        SuiteActionStyle.Primary -> colors.accent
        SuiteActionStyle.Secondary -> colors.washStrong
        SuiteActionStyle.Quiet -> Color.Transparent
    }
    val ink = if (style == SuiteActionStyle.Primary) colors.onAccent else colors.accentInk
    Row(
        modifier.heightIn(min = if (style == SuiteActionStyle.Quiet) SuiteMetrics.target else BigHeight)
            .alpha(if (enabled) 1f else DISABLED_ALPHA).clip(CircleShape).background(fill)
            .tappable(onClick, enabled = enabled, onClickLabel = description, tick = true)
            .padding(horizontal = Spacing.lg)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) SuiteIcon(icon, Modifier.padding(end = Spacing.sm), tint = ink, size = IconSize.md)
        Text(label, color = ink, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The bold pair under a header: [primary] filled and [secondary] washed, the same width. On a narrow phone or at large text the two stack
 * (the primary first), so a longer label never truncates. Call and WhatsApp, Save and Cancel.
 */
@Composable
fun SuiteActionPair(primary: SuiteAction, secondary: SuiteAction, modifier: Modifier = Modifier) {
    ResponsiveRow(modifier.fillMaxWidth(), spacing = Spacing.md) {
        SuiteActionButton(
            primary.label, primary.onClick, Modifier.cell(), primary.icon, SuiteActionStyle.Primary, primary.enabled, primary.description
        )
        SuiteActionButton(
            secondary.label, secondary.onClick, Modifier.cell(), secondary.icon, SuiteActionStyle.Secondary, secondary.enabled,
            secondary.description
        )
    }
}
