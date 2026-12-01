package com.zyke.message.presentation.suite

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.zyke.message.presentation.common.FitText
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.theme.Spacing

private val CollapsedHeight = 56.dp
private val ExpandedHeight = 72.dp
private val ExpandedWithSubtitle = 92.dp
private val Lift = 8.dp
private const val COLLAPSED_SCALE = 0.62f
private const val HAIRLINE_FROM = 0.8f

private fun expandedHeight(subtitle: Boolean): Dp = if (subtitle) ExpandedWithSubtitle else ExpandedHeight

/**
 * How much room the content must leave at its top for a [SuiteTopBar]: the status bar and the expanded bar. Pad the list (or the top of
 * the scrolling column) with this; the bar floats over the content and shrinks as the content scrolls, so nothing jumps.
 */
@Composable
fun suiteTopInset(subtitle: Boolean = false): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + expandedHeight(subtitle)

/** How collapsed the bar is (0 expanded, 1 small) for a page that scrolls with [state]; read only while laying out and drawing. */
@Composable
fun rememberSuiteCollapse(state: ScrollState, subtitle: Boolean = false): () -> Float {
    val range = with(LocalDensity.current) { (expandedHeight(subtitle) - CollapsedHeight).toPx() }
    return remember(state, range) { { (state.value / range).coerceIn(0f, 1f) } }
}

/** [rememberSuiteCollapse] for a lazy list: fully collapsed once the first item has scrolled away. */
@Composable
fun rememberSuiteCollapse(state: LazyListState, subtitle: Boolean = false): () -> Float {
    val range = with(LocalDensity.current) { (expandedHeight(subtitle) - CollapsedHeight).toPx() }
    return remember(state, range) {
        { if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / range).coerceIn(0f, 1f) }
    }
}

/**
 * The large collapsing title of the suite. Expanded it is a 32 sp bold title (with an optional quiet [subtitle] under it) at the
 * start of the bar and the [actions] at the end; scrolled, it shrinks into a 56 dp bar with a smaller title, the subtitle fades away and
 * a hairline appears. [collapse] is read only while laying out and drawing (see [rememberSuiteCollapse]), so scrolling recomposes
 * nothing. With [onBack] a labelled Back button leads the bar. The title shrinks to fit a narrow phone, never wraps, and is a heading
 * for screen readers. The bar adds the status bar inset itself.
 */
@Composable
fun SuiteTopBar(
    title: String,
    collapse: () -> Float,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = SuiteTheme.colors
    val expanded = expandedHeight(subtitle != null)
    Column(modifier.fillMaxWidth().background(colors.paper).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().layout { measurable, constraints ->
                val high = lerp(expanded.roundToPx(), CollapsedHeight.roundToPx(), collapse().coerceIn(0f, 1f))
                val placeable = measurable.measure(constraints.copy(minHeight = high, maxHeight = high))
                layout(placeable.width, high) { placeable.placeRelative(0, 0) }
            },
            verticalAlignment = Alignment.Top
        ) {
            if (onBack != null) SuiteGlyphButton(SuiteIcons.Back, "Back", onBack, Modifier.padding(start = Spacing.xs))
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .padding(start = if (onBack == null) SuiteMetrics.gutter else Spacing.xs, bottom = Spacing.sm),
                contentAlignment = Alignment.BottomStart
            ) {
                TitleBlock(title, subtitle, collapse)
            }
            Row(Modifier.padding(end = Spacing.xs), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Box(
            Modifier.fillMaxWidth().height(1.dp).graphicsLayer {
                alpha = ((collapse() - HAIRLINE_FROM) / (1f - HAIRLINE_FROM)).coerceIn(0f, 1f)
            }.background(colors.hairline)
        )
    }
}

@Composable
private fun TitleBlock(title: String, subtitle: String?, collapse: () -> Float) {
    val lift = with(LocalDensity.current) { Lift.toPx() }
    Column {
        FitText(
            title,
            Modifier.heading().graphicsLayer {
                val c = collapse().coerceIn(0f, 1f)
                val scale = lerp(1f, COLLAPSED_SCALE, c)
                scaleX = scale
                scaleY = scale
                translationY = -lift * c
                transformOrigin = TransformOrigin(0f, 1f)
            },
            style = SuiteType.display,
            minScale = COLLAPSED_SCALE
        )
        if (subtitle != null) {
            Text(
                subtitle,
                Modifier.layout { measurable, constraints ->
                    val c = collapse().coerceIn(0f, 1f)
                    val placeable = measurable.measure(constraints)
                    val high = (placeable.height * (1f - c)).toInt()
                    layout(placeable.width, high) { placeable.placeRelative(0, 0) }
                }.graphicsLayer { alpha = 1f - collapse().coerceIn(0f, 1f) },
                style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1
            )
        }
    }
}
