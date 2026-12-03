package com.zyke.message.presentation.suite

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
private val TitleBlockHeight = 52.dp
private val TitleBlockWithSubtitle = 72.dp
private val HairlineHeight = 1.dp

/** The room between the bar and the first card under it, so a card's top edge is never hidden under the bar. */
private val ContentGap = Spacing.md
private const val HAIRLINE_FROM = 0.8f
private const val SMALL_TITLE_FROM = 0.6f

/** The status bar, or a camera cut-out taller than it (some budget phones), as the Messages toolbar does. */
private val TopInsets: WindowInsets
    @Composable get() = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)

private fun expandedHeight(subtitle: Boolean): Dp = CollapsedHeight + if (subtitle) TitleBlockWithSubtitle else TitleBlockHeight

/**
 * How much room the content must leave at its top for a [SuiteTopBar]: the status bar and the expanded bar. Pad the list (or the top of
 * the scrolling column) with this; the bar floats over the content and shrinks as the content scrolls, so nothing jumps.
 */
@Composable
fun suiteTopInset(subtitle: Boolean = false): Dp = suiteCollapsedInset() + suiteTitleTravel(subtitle) + ContentGap

/** The status bar and the collapsed (small-title) bar with its hairline: where a sticky row pins once the large title has folded away. */
@Composable
fun suiteCollapsedInset(): Dp = TopInsets.asPaddingValues().calculateTopPadding() + CollapsedHeight + HairlineHeight

/** How much the bar shrinks as the page scrolls: the height of the large title (and its subtitle). */
fun suiteTitleTravel(subtitle: Boolean = false): Dp = expandedHeight(subtitle) - CollapsedHeight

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
 * The large collapsing title of the suite, laid out as a Material large top app bar. A 56 dp row holds the Back button (with [onBack]),
 * a small title and the [actions], all centred on one line; under it the large 32 sp title (with an optional quiet [subtitle]) starts
 * at the page gutter, never beside the Back button. Scrolled, the large title folds away, the small title fades in and a hairline
 * appears. [collapse] is read only while laying out and drawing (see [rememberSuiteCollapse]), so scrolling recomposes nothing. The
 * titles shrink to fit a narrow phone, never wrap, and the large one is a heading for screen readers. The bar adds the status bar inset.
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
    val block = if (subtitle != null) TitleBlockWithSubtitle else TitleBlockHeight
    Column(modifier.fillMaxWidth().background(colors.paper).windowInsetsPadding(TopInsets)) {
        Row(Modifier.fillMaxWidth().height(CollapsedHeight), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) SuiteGlyphButton(SuiteIcons.Back, "Back", onBack, Modifier.padding(start = Spacing.xs))
            FitText(
                title,
                Modifier.weight(1f)
                    .padding(start = if (onBack == null) SuiteMetrics.gutter else Spacing.xs, end = Spacing.sm)
                    .graphicsLayer { alpha = ((collapse() - SMALL_TITLE_FROM) / (1f - SMALL_TITLE_FROM)).coerceIn(0f, 1f) },
                style = SuiteType.title,
                minScale = 0.8f
            )
            Row(Modifier.padding(end = Spacing.xs), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Box(
            Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                val high = lerp(block.roundToPx(), 0, collapse().coerceIn(0f, 1f))
                val placeable = measurable.measure(constraints.copy(minHeight = block.roundToPx(), maxHeight = block.roundToPx()))
                layout(placeable.width, high) { placeable.placeRelative(0, high - placeable.height) }
            }
        ) {
            Box(
                Modifier.fillMaxSize().padding(start = SuiteMetrics.gutter, end = SuiteMetrics.gutter, bottom = Spacing.sm)
                    .graphicsLayer { alpha = 1f - collapse().coerceIn(0f, 1f) },
                contentAlignment = Alignment.BottomStart
            ) {
                TitleBlock(title, subtitle)
            }
        }
        Box(
            Modifier.fillMaxWidth().height(HairlineHeight).graphicsLayer {
                alpha = ((collapse() - HAIRLINE_FROM) / (1f - HAIRLINE_FROM)).coerceIn(0f, 1f)
            }.background(colors.hairline)
        )
    }
}

@Composable
private fun TitleBlock(title: String, subtitle: String?) {
    Column {
        FitText(title, Modifier.heading(), style = SuiteType.display, minScale = 0.62f)
        if (subtitle != null) Text(subtitle, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1)
    }
}
