package com.zyke.message.presentation.suite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

private val FabHeight = 56.dp

/**
 * The floating action button of the suite: an accent pill with a glyph and, while [expanded], its [label] (collapse it to a 56 dp disc over a
 * busy list). Place it at the bottom end of the screen with [aboveDock] so it clears the dock. The label is always the spoken description.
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

/** Puts a [SuiteFab] at the end of the screen, clear of the system bar and of the [SuiteDock] below it. */
fun Modifier.aboveDock(): Modifier = navigationBarsPadding().padding(end = SuiteMetrics.gutter, bottom = SuiteMetrics.fabBottom)
