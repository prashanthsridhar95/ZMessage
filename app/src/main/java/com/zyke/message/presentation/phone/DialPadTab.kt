package com.zyke.message.presentation.phone

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteFab
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.aboveBar
import com.zyke.message.presentation.theme.Spacing

private val TallScreen = 700.dp
private val TallKey = 56.dp
private val ShortKey = SuiteMetrics.target

/**
 * The Keypad tab, laid out like a phone's own dialer (docs/SUITE_DESIGN.md): the **suggestions** on top take the height the keypad leaves
 * (light rows under "Suggested" and "Recents"; while typing, "Add to contacts" and "Send message" first, then "Matching" with the typed digits in bold; tap calls, long press has the actions) and
 * the compact **keypad panel** sits at the bottom with the number always showing and a big Call. Swiping the handle of the panel down hides it so the
 * suggestions take the whole screen and a round Keypad button brings it back; it starts open. Only the suggestions scroll, never the keys.
 */
@Composable
internal fun DialPadTab(state: State, onIntent: (Intent) -> Unit) {
    var open by rememberSaveable { mutableStateOf(true) }
    val rows = remember(state.pad.digits, state.suggestions, state.favourites, state.frequent, state.recents) { PadSuggestions.of(state) }
    val pasteable = rememberClipboardHasText(state.pad.digits.isNotEmpty())
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Short phones get 48 dp keys (the least target) so the list keeps room; taller ones 56 dp.
        val keyHeight = if (maxHeight < TallScreen) ShortKey else TallKey
        Column(Modifier.fillMaxSize()) {
            SuggestionList(rows, state.pad.digits, state.pad.digits.isNotEmpty(), state.typedSaved, open, onIntent, Modifier.weight(1f))
            SuiteExpand(open) { KeypadPanel(state, keyHeight, pasteable, { open = false }, onIntent) }
        }
        SuiteExpand(!open, Modifier.align(Alignment.BottomEnd).aboveBar()) {
            SuiteFab("Show the keypad", SuiteIcons.Keypad, { open = true }, expanded = false)
        }
    }
}

/** The list above the keypad: a small heading per group, light rows with a hairline between them, an empty state. */
@Composable
private fun SuggestionList(
    rows: List<PadSuggestion>,
    digits: String,
    typed: Boolean,
    saved: Boolean,
    keypadOpen: Boolean,
    onIntent: (Intent) -> Unit,
    modifier: Modifier
) {
    val sections = remember(rows) { rows.groupBy { it.section } }
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = SuiteMetrics.gutter, end = Spacing.sm, top = Spacing.md,
            bottom = if (keypadOpen) Spacing.sm else SuiteMetrics.fabClearance + LocalBarClearance.current
        )
    ) {
        if (typed && !saved) {
            item(key = "action-add") {
                PadActionRow(SuiteIcons.AddPerson, "Add to contacts", itemMotion()) { onIntent(Intent.SaveTyped) }
            }
        }
        if (typed) {
            item(key = "action-message") {
                PadActionRow(SuiteIcons.Sms, "Send message", itemMotion()) { onIntent(Intent.MessageTyped) }
            }
        }
        if (rows.isEmpty()) {
            item(key = "empty") {
                if (typed) {
                    SuiteEmptyState("No match", "Not in your contacts or recents. Call it or save it.", SuiteArt.Search)
                } else {
                    SuiteEmptyState("Nothing to suggest yet", "Your favourites and recent calls show here.", SuiteArt.Dial)
                }
            }
        }
        sections.forEach { (section, list) ->
            item(key = "head-${section.name}") {
                Text(
                    section.title, Modifier.padding(top = Spacing.md, bottom = Spacing.xs), style = SuiteType.overline,
                    color = SuiteTheme.colors.accentInk, maxLines = 1
                )
            }
            itemsIndexed(list, key = { _, row -> row.number }) { index, row ->
                Column(itemMotion()) {
                    if (index > 0) SuiteLedger(Modifier.padding(end = Spacing.sm), inset = RowRuleInset)
                    SuggestionRow(row, digits, onIntent)
                }
            }
        }
    }
}
