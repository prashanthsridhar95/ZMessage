package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/** What the large title gives back when it has collapsed (the 92 dp bar with a subtitle shrinks to 56 dp). */
private val TitleTravel = 36.dp

/**
 * The top padding of a list that scrolls under the title bar and has a sticky row of its own: the collapsed bar. The list starts with a
 * [TitleTravel] spacer, so at rest it looks like the expanded bar and, scrolled, the sticky row pins right under the small title.
 */
@Composable
internal fun phoneListTop(): Dp = suiteTopInset(subtitle = true) - TitleTravel

/** The height of the spacer a list starts with, to stand where the expanded bar ends. */
internal fun phoneTitleTravel(): Dp = TitleTravel

/**
 * The frame every Phone tab but the keypad shares: the content fills the screen and the suite's large title (with its [subtitle]) floats
 * over it, collapsing with [list]'s scroll. Tabs without a list (an empty page, an explanation) pass a state that never scrolls.
 */
@Composable
internal fun PhoneFrame(
    title: String,
    subtitle: String,
    list: LazyListState,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.fillMaxSize()) {
        content()
        SuiteTopBar(title, rememberSuiteCollapse(list, subtitle = true), subtitle = subtitle, actions = actions)
    }
}

/** The quiet line that says the data is made up (Demo mode). */
@Composable
internal fun DemoNote(modifier: Modifier = Modifier) {
    Text(
        "Demo data: made-up calls and people, nothing from your phone", modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis
    )
}

/** The suite's pill search field: a tray-toned pill with a glyph, the text and a clear button once something is typed. */
@Composable
internal fun PhoneSearchField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false
) {
    val colors = SuiteTheme.colors
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).focusRequester(focus).semantics(mergeDescendants = true) {},
        singleLine = true,
        textStyle = SuiteType.title.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target).clip(CircleShape).background(colors.tray)
                    .padding(start = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SuiteIcon(SuiteIcons.Search, tint = colors.muted)
                Box(Modifier.weight(1f).padding(horizontal = Spacing.md), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = SuiteType.title, color = colors.muted, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) {
                    SuiteGlyphButton(R.drawable.baseline_close_24, "Clear what you typed", { onChange("") }, tint = colors.muted)
                }
            }
        }
    )
}

/** A full-width box for a page that is not a list (an empty state, an explanation): clear of the title bar and the bottom bar. */
@Composable
internal fun Modifier.phoneStaticPage(): Modifier =
    fillMaxSize().padding(top = suiteTopInset(subtitle = true), bottom = suiteBottomInset())
