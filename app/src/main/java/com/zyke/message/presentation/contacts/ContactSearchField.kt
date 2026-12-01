package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val FieldHeight = 52.dp
private const val SEARCH_PLACEHOLDER = "Search names, numbers, emails"

/**
 * The search field of Zyke Contacts: a pill on the tray tone with a glyph, the hint in the muted colour, and a clear button once something is typed.
 * It is a plain text field that lives in the list, so the same list shows the people and then the grouped results without losing the cursor.
 */
@Composable
internal fun ContactSearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val focus = LocalFocusManager.current
    Row(
        modifier.fillMaxWidth().heightIn(min = FieldHeight).clip(CircleShape).background(colors.tray).padding(start = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(SuiteIcons.Search, tint = colors.muted)
        Box(Modifier.weight(1f).padding(horizontal = Spacing.md), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(SEARCH_PLACEHOLDER, style = SuiteType.body, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = query, onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search contacts" },
                singleLine = true, textStyle = SuiteType.body.copy(color = colors.ink), cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
            )
        }
        if (query.isNotEmpty()) SuiteGlyphButton(R.drawable.baseline_close_24, "Clear the search", { onChange("") }, tint = colors.muted)
    }
}
