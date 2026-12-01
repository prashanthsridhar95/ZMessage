package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteFab
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.aboveBar
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing

private val RowShape = RoundedCornerShape(Radius.control)

/**
 * The Keypad tab, laid out like a phone's own dialer (docs/SUITE_DESIGN.md): the **suggestions** on top take the height the keypad leaves
 * (favourites, often-called numbers and recent calls while nothing is typed; the matching contacts and calls while typing) and the compact
 * **keypad panel** sits at the bottom, with Call under the keys. The grid button hides the panel so the suggestions take the whole screen, and the
 * floating Keypad button brings it back; it starts open. Only the suggestions scroll, never the keys.
 */
@Composable
internal fun DialPadTab(state: State, onIntent: (Intent) -> Unit) {
    var open by rememberSaveable { mutableStateOf(true) }
    val rows = remember(state.pad.digits, state.suggestions, state.favourites, state.frequent, state.recents) { PadSuggestions.of(state) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SuggestionList(
                rows, state.pad.digits.isNotEmpty(), open, { number -> open = true; onIntent(Intent.UseNumber(number)) }, onIntent,
                Modifier.weight(1f)
            )
            if (open) KeypadPanel(state, { open = false }, onIntent)
        }
        if (!open) {
            SuiteFab("Keypad", SuiteIcons.Keypad, { open = true }, Modifier.align(Alignment.BottomEnd).aboveBar(), expanded = false)
        }
    }
}

/** The list above the keypad: a small "Suggested" title (or "Matching" while typing), a tray row each with a call button, an empty state. */
@Composable
private fun SuggestionList(
    rows: List<PadSuggestion>,
    typed: Boolean,
    keypadOpen: Boolean,
    onUse: (String) -> Unit,
    onIntent: (Intent) -> Unit,
    modifier: Modifier
) {
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = SuiteMetrics.gutter, end = SuiteMetrics.gutter, top = Spacing.lg,
            bottom = if (keypadOpen) Spacing.md else SuiteMetrics.fabClearance
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        item(key = "title") {
            Text(
                if (typed) "Matching" else "Suggested", Modifier.padding(start = Spacing.sm, bottom = Spacing.sm),
                style = SuiteType.overline, color = SuiteTheme.colors.accentInk, maxLines = 1
            )
        }
        if (rows.isEmpty()) {
            item(key = "empty") {
                if (typed) {
                    SuiteEmptyState("No match", "No contact or recent call has this number. Call it or save it.", SuiteArt.Search)
                } else {
                    SuiteEmptyState("Nothing to suggest yet", "Your favourites and recent calls show here.", SuiteArt.Dial)
                }
            }
        }
        items(rows, key = { it.number }) { row -> SuggestionRow(row, onUse, onIntent) }
    }
}

/** One suggestion: tap fills the keypad with its number, long press opens its actions, the end button calls it. */
@Composable
private fun SuggestionRow(row: PadSuggestion, onUse: (String) -> Unit, onIntent: (Intent) -> Unit) {
    val target = Target(row.number, row.name, row.contact, row.entries)
    val spec = RowSpec(
        title = row.title, subtitle = row.line, spoken = "${row.title}, ${row.line}", avatarName = row.name, contact = row.contact,
        clickLabel = "Use the number of ${row.title}", longClickLabel = "More actions"
    )
    PhonePersonRow(
        spec, onClick = { onUse(row.number) }, onLongClick = { onIntent(Intent.Menu(target)) },
        modifier = Modifier.clip(RowShape).background(SuiteTheme.colors.tray),
        trailing = { PhoneCallButton(row.title) { onIntent(Intent.Call(row.number)) } }
    )
}
