package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.presentation.dialer.CountryChip
import com.zyke.message.presentation.dialer.NumberDisplay
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteKey
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing

private val KeyGap = Spacing.sm
private val KeyHeight = 52.dp
private val PanelSide = Spacing.lg
private val PanelShape = RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card)

private class Key(val key: Char, val letters: String, val spoken: String, val longLabel: String? = null)

private val KeyRows: List<List<Key>> = listOf(
    listOf(Key('1', "", "1"), Key('2', "ABC", "2"), Key('3', "DEF", "3")),
    listOf(Key('4', "GHI", "4"), Key('5', "JKL", "5"), Key('6', "MNO", "6")),
    listOf(Key('7', "PQRS", "7"), Key('8', "TUV", "8"), Key('9', "WXYZ", "9")),
    listOf(Key('*', "", "star"), Key('0', "+", "zero, plus on long press", "Type a plus"), Key('#', "", "hash"))
)

/**
 * The compact panel at the bottom of the keypad tab, on a tray with rounded top corners: the number with its backspace (only while something
 * is typed), a row of chips (country, Paste and, once typed, Message and Add to contacts) with the hide button, 52 dp pill keys in three
 * columns, and under them WhatsApp and Call side by side, both labelled. Its height is what it needs; the suggestions take the rest.
 */
@Composable
internal fun KeypadPanel(state: State, onHide: () -> Unit, onIntent: (Intent) -> Unit) {
    val typed = state.pad.digits.isNotEmpty()
    Column(
        Modifier.fillMaxWidth().clip(PanelShape).background(SuiteTheme.colors.tray)
            .padding(start = PanelSide, end = PanelSide, top = Spacing.sm, bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(KeyGap)
    ) {
        if (typed) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(SuiteMetrics.target))
                NumberDisplay(state.pad.display, Modifier.weight(1f))
                Backspace(onIntent)
            }
        }
        ChipRow(state, typed, onHide, onIntent)
        KeyGrid(onIntent)
        CallRow(state, typed, onIntent)
    }
}

@Composable
private fun ChipRow(state: State, typed: Boolean, onHide: () -> Unit, onIntent: (Intent) -> Unit) {
    val clipboard = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(KeyGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CountryChip(state.pad.country) { onIntent(Intent.OpenCountries) }
            // The clipboard is read here, on this tap, and nowhere else.
            SuiteActionButton("Paste", { onIntent(Intent.Paste(clipboard.getText()?.text.orEmpty())) }, style = SuiteActionStyle.Quiet)
            if (typed) {
                SuiteActionChip("Message", SuiteIcons.Sms, { onIntent(Intent.MessageTyped) })
                SuiteActionChip("Add to contacts", SuiteIcons.AddPerson, { onIntent(Intent.SaveTyped) })
            }
        }
        SuiteGlyphButton(SuiteIcons.Keypad, "Hide the keypad", onHide, tint = SuiteTheme.colors.accentInk)
    }
}

/** Twelve pill keys in four rows of three; a row is as tall as its tallest key, so large text grows the keys instead of cutting them. */
@Composable
private fun KeyGrid(onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        KeyRows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEach { key ->
                    SuiteKey(
                        key.key.toString(), key.letters, key.spoken, { onIntent(Intent.Digit(key.key)) },
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = KeyHeight),
                        onLongClick = if (key.key == '0') ({ onIntent(Intent.Plus) }) else null, longClickLabel = key.longLabel,
                        compact = true
                    )
                }
            }
        }
    }
}

/** Backspace; held, it clears the whole number. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Backspace(onIntent: (Intent) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        Modifier
            .width(SuiteMetrics.target).height(SuiteMetrics.target)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, role = Role.Button,
                onClickLabel = "Delete the last digit", onClick = { haptics.tick(); onIntent(Intent.Backspace) },
                onLongClickLabel = "Clear the number", onLongClick = { haptics.longPress(); onIntent(Intent.Clear) }
            )
            .clearAndSetSemantics { contentDescription = "Delete" },
        contentAlignment = Alignment.Center
    ) {
        PhoneIcon(R.drawable.ic_backspace_24, tint = SuiteTheme.colors.ink)
    }
}

/** WhatsApp (wash, with a chat glyph) and Call (filled), the same height and both labelled in words. */
@Composable
private fun CallRow(state: State, typed: Boolean, onIntent: (Intent) -> Unit) {
    val pad = state.pad
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SuiteActionButton(
            "WhatsApp", { onIntent(Intent.WhatsAppTyped) }, Modifier.weight(1f), SuiteIcons.Chat, SuiteActionStyle.Secondary, pad.canSubmit,
            "Open WhatsApp chat with ${pad.display}"
        )
        SuiteActionButton(
            "Call", { onIntent(Intent.CallTyped) }, Modifier.weight(1f), SuiteIcons.Call, SuiteActionStyle.Primary, typed && state.canCall,
            "Call ${pad.display}"
        )
    }
}
