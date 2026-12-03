package com.zyke.message.presentation.suite

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.LocalInCard
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.LocalTrueBlack
import com.zyke.message.presentation.theme.Spacing

private val Hairline = 1.dp

/**
 * The suite's section card. A soft tint of the app's accent on the paper (no outline, except the faint edge that true black needs), an
 * optional small spaced [title] and under it the hairline "ledger line" that every tray has; rows go below with their own 16 to 20 dp
 * side padding, separated by [SuiteLedger] when they need a line. Where the old cards were heavy and all the same blue, a tray is quiet.
 */
@Composable
fun SuiteTray(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = SuiteTheme.colors
    val shape = AppShapes.card
    val nested = LocalInCard.current
    Column(
        if (nested) modifier.fillMaxWidth()
        else modifier.fillMaxWidth().clip(shape).background(colors.tray)
            .then(if (LocalTrueBlack.current) Modifier.border(Hairline, colors.hairline, shape) else Modifier)
    ) {
        if (title != null) {
            Text(
                title.uppercase(), Modifier.heading().padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.lg, bottom = Spacing.sm),
                style = SuiteType.overline, color = colors.accentInk, maxLines = 1
            )
            SuiteLedger()
        }
        CompositionLocalProvider(LocalInCard provides true) {
            Column(Modifier.padding(vertical = Spacing.xs), content = content)
        }
    }
}

/** The hairline of the language: under a tray's title, between rows ([inset] from the start, so it lines up with the text) and under a pinned bar. */
@Composable
fun SuiteLedger(modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    Box(modifier.fillMaxWidth().padding(start = inset).height(Hairline).background(SuiteTheme.colors.hairline))
}
