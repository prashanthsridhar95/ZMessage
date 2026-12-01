package com.zyke.message.presentation.dialer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.R
import com.zyke.message.domain.dialer.CallingCountry
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.presentation.common.AppBottomSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.dialer.DialerContract.Intent
import com.zyke.message.presentation.dialer.DialerContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

private val KeyHeight = 64.dp
private val KeyGap = Spacing.md
private val TouchTarget = 48.dp
private const val ELLIPSIS = "…"

/** One key of the pad: what it types, the letters under it, and what a screen reader says (and what a long press does, if anything). */
private data class PadSpec(val key: Char, val letters: String, val spoken: String, val longPressLabel: String? = null)

private val PadRows: List<List<PadSpec>> = listOf(
    listOf(PadSpec('1', "", "1"), PadSpec('2', "ABC", "2"), PadSpec('3', "DEF", "3")),
    listOf(PadSpec('4', "GHI", "4"), PadSpec('5', "JKL", "5"), PadSpec('6', "MNO", "6")),
    listOf(PadSpec('7', "PQRS", "7"), PadSpec('8', "TUV", "8"), PadSpec('9', "WXYZ", "9")),
    listOf(PadSpec('*', "", "star"), PadSpec('0', "+", "zero, plus on long press", "Type a plus"), PadSpec('#', "", "hash"))
)

/**
 * The whole screen of the "Chat on WhatsApp" dialer: a bottom sheet with a number display, a country chip, a keypad and one
 * button. Stateless: it draws [state] and reports taps as [Intent]s. Leaving the sheet (a swipe down, a tap outside, Back) is
 * [Intent.Dismiss]; the country list is a second sheet on top of this one, so Back closes it first.
 */
@Composable
fun DialerSheet(state: State, onIntent: (Intent) -> Unit) {
    AppBottomSheet(onDismiss = { onIntent(Intent.Dismiss) }) {
        DialerBody(state, onIntent)
    }
    if (state.choosingCountry) {
        CountryPickerSheet(
            selectedIso = state.country.iso,
            onPick = { onIntent(Intent.PickCountry(it)) },
            onDismiss = { onIntent(Intent.CloseCountries) }
        )
    }
}

@Composable
private fun DialerBody(state: State, onIntent: (Intent) -> Unit) {
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            CountryChip(state.country) { onIntent(Intent.OpenCountries) }
            // The clipboard is read here, on this tap, and nowhere else.
            AppButton("Paste", { onIntent(Intent.Paste(clipboard.getText()?.text.orEmpty())) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(TouchTarget))
            NumberDisplay(state.display, Modifier.weight(1f))
            BackspaceKey(enabled = state.digits.isNotEmpty(), onIntent = onIntent)
        }
        KeyPad(onIntent)
        if (state.choosingApp) AppChoice(state, onIntent)
        AppButton("Open WhatsApp", { onIntent(Intent.Submit) }, Modifier.fillMaxWidth(), enabled = state.canSubmit)
    }
}

/** The country code the number will be dialled with. One button: it says the country and what it does, and opens the list. */
@Composable
internal fun CountryChip(country: CallingCountry, onClick: () -> Unit) {
    val spoken = "Country code: ${country.name}, plus ${country.code}"
    Row(
        Modifier
            .heightIn(min = TouchTarget)
            .clip(AppShapes.chip)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .tappable(onClick, onClickLabel = "Change country code")
            .padding(horizontal = Spacing.md)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${country.iso}  ${country.plusCode}", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR), maxLines = 1)
        Image(
            painterResource(R.drawable.baseline_chevron_right_24), contentDescription = null,
            modifier = Modifier.padding(start = Spacing.xs).size(IconSize.md).rotate(90f),
            colorFilter = ColorFilter.tint(mutedColor())
        )
    }
}

/**
 * The number, large, in tabular digits, with no caret. A number too long for the width loses its start (shown as a leading
 * ellipsis), because the digits being typed are the end. A live region, so a screen reader hears the number as it changes,
 * digit by digit.
 */
@Composable
internal fun NumberDisplay(display: String, modifier: Modifier) {
    val style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR)
    val measurer = rememberTextMeasurer()
    val spoken = remember(display) { DialNumber.spoken(display) }
    BoxWithConstraints(
        modifier.heightIn(min = 64.dp).clearAndSetSemantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = spoken
        },
        contentAlignment = Alignment.Center
    ) {
        val maxWidthPx = constraints.maxWidth
        if (display.isEmpty()) {
            Text("Type or paste a number", color = mutedColor(), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        } else {
            val shown = remember(display, maxWidthPx, style) { tailThatFits(display, measurer, style, maxWidthPx) }
            Text(shown, style = style, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
        }
    }
}

/** [text] itself if it fits [maxWidthPx], else an ellipsis and the longest end of it that fits. */
private fun tailThatFits(text: String, measurer: TextMeasurer, style: TextStyle, maxWidthPx: Int): String {
    fun fits(candidate: String) = measurer.measure(candidate, style, softWrap = false, maxLines = 1).size.width <= maxWidthPx
    if (fits(text)) return text
    var low = 0
    var high = text.length
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (fits(ELLIPSIS + text.takeLast(mid))) low = mid else high = mid - 1
    }
    return ELLIPSIS + text.takeLast(low)
}

@Composable
private fun KeyPad(onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        PadRows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEach { spec -> PadKey(spec, onIntent, Modifier.weight(1f)) }
            }
        }
    }
}

/** A 64 dp key that dips while it is held (the app's press feedback), ticks, and speaks its own label. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PadKey(spec: PadSpec, onIntent: (Intent) -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val longPress: (() -> Unit)? = if (spec.key == '0') ({ haptics.longPress(); onIntent(Intent.Plus) }) else null
    Box(
        modifier
            .heightIn(min = KeyHeight)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(AppShapes.control)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, role = Role.Button,
                onClick = { haptics.tick(); onIntent(Intent.Digit(spec.key)) },
                onLongClickLabel = spec.longPressLabel, onLongClick = longPress
            )
            .clearAndSetSemantics { contentDescription = spec.spoken },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(spec.key.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TABULAR), fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (spec.letters.isNotEmpty()) {
                Text(spec.letters, style = MaterialTheme.typography.labelSmall, color = mutedColor(), maxLines = 1)
            }
        }
    }
}

/** Backspace; held, it clears the whole number. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BackspaceKey(enabled: Boolean, onIntent: (Intent) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        Modifier
            .size(TouchTarget)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, enabled = enabled, role = Role.Button,
                onClickLabel = "Delete the last digit", onClick = { haptics.tick(); onIntent(Intent.Backspace) },
                onLongClickLabel = "Clear the number", onLongClick = { haptics.longPress(); onIntent(Intent.Clear) }
            )
            .clearAndSetSemantics { contentDescription = "Delete" },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(R.drawable.ic_backspace_24), contentDescription = null,
            modifier = Modifier.size(IconSize.lg),
            colorFilter = ColorFilter.tint(if (enabled) MaterialTheme.colorScheme.onSurface else mutedColor())
        )
    }
}

/** Both WhatsApp apps are installed and none was chosen yet: the person picks one, and it is remembered. */
@Composable
private fun AppChoice(state: State, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Caption("Open with (remembered for next time)")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            state.installed.forEach { app ->
                AppButton(app.label, { onIntent(Intent.ChooseApp(app)) }, Modifier.weight(1f), style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
            }
        }
    }
}

private const val TABULAR = "tnum"
