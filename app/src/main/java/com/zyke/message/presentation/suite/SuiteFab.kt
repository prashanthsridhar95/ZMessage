package com.zyke.message.presentation.suite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

private val FabHeight = 56.dp

/**
 * The floating action button of the suite: an accent pill with a glyph and, while [expanded], its [label] (collapse it to a 56 dp disc over a
 * busy list). Place it at the bottom end of the screen with [aboveBar] so it clears the bottom bar. The label is always the spoken description.
 */
@Composable
fun SuiteFab(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, expanded: Boolean = true) {
    val colors = SuiteTheme.colors
    Row(
        modifier.heightIn(min = FabHeight).widthIn(min = FabHeight).clip(CircleShape).background(colors.accent)
            .tappable(onClick, onClickLabel = label, tick = true)
            .padding(horizontal = if (expanded) Spacing.xl else Spacing.lg)
            .clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(icon, tint = colors.onAccent, size = IconSize.lg)
        if (expanded) {
            Text(
                label, Modifier.padding(start = Spacing.sm), color = colors.onAccent, style = SuiteType.title, fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/** Puts a [SuiteFab] at the end of the page, the standard gap above the floating bottom bar ([LocalBarClearance] covers the system bar). */
@Composable
fun Modifier.aboveBar(): Modifier = padding(end = SuiteMetrics.gutter, bottom = SuiteMetrics.fabGap + LocalBarClearance.current)

/**
 * The bottom padding scrolling content needs so its last row has room under it: [SuiteMetrics.contentBottom], plus the room the floating
 * bottom bar takes ([LocalBarClearance]), since the page runs under the bar. Add [SuiteMetrics.fabClearance] under a button.
 */
@Composable
fun suiteBottomInset(): Dp = SuiteMetrics.contentBottom + LocalBarClearance.current
