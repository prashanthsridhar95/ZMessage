package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.R
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.presentation.common.ChromeScale
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteKey
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTicker
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suitePop
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay

private val KeyGap = Spacing.sm
private val PanelSide = Spacing.md
private val PanelShape = RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card)
private val CallHeight = 60.dp
private val HandleArea = 36.dp
private val HandleWidth = 36.dp
private val HandleBar = 4.dp
private val HIDE_DRAG = 24.dp
private val DisplayHeight = 56.dp
private val SideSlot = SuiteMetrics.target + Spacing.sm
private const val DIGITS_SP = 34f
private const val MIN_DIGITS_SP = 16f
private const val CHAR_EM = 0.62f
private const val PLACEHOLDER_SP = 18
private const val DIALING_MS = 1600L
private const val HANDLE_ALPHA = 0.4f
private const val DISABLED_ALPHA = 0.5f

private class Key(val key: Char, val letters: String, val spoken: String, val longLabel: String? = null)

private val KeyRows: List<List<Key>> = listOf(
    listOf(Key('1', "", "1"), Key('2', "ABC", "2"), Key('3', "DEF", "3")),
    listOf(Key('4', "GHI", "4"), Key('5', "JKL", "5"), Key('6', "MNO", "6")),
    listOf(Key('7', "PQRS", "7"), Key('8', "TUV", "8"), Key('9', "WXYZ", "9")),
    listOf(Key('*', "", "star"), Key('0', "+", "zero, plus on long press", "Type a plus"), Key('#', "", "hash"))
)

/**
 * The compact panel at the bottom of the keypad tab, on a tray with rounded top corners. Top to bottom: a drag handle (tap or swipe down hides
 * the panel), the **number row** (Paste at the start only while the clipboard holds text and nothing is typed, the number in large tabular
 * digits that shrink to fit or "Enter number", backspace), the pill keys in three columns, and the **Call** row: a small labelled WhatsApp pill
 * and a big filled Call. There is no country code here: a call dials exactly what was typed. Text follows the system size only up to the chrome
 * cap, so the panel stays as tall as it was designed.
 */
@Composable
internal fun KeypadPanel(state: State, keyHeight: Dp, pasteable: Boolean, onHide: () -> Unit, onIntent: (Intent) -> Unit) {
    val typed = state.pad.digits.isNotEmpty()
    ChromeScale {
        Column(
            Modifier.fillMaxWidth().clip(PanelShape).background(SuiteTheme.colors.tray)
                .padding(start = PanelSide, end = PanelSide, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(KeyGap)
        ) {
            Handle(onHide)
            DigitsRow(state, typed, pasteable, onIntent)
            KeyGrid(keyHeight, onIntent)
            CallRow(state, typed, onIntent)
        }
    }
}

/** The handle of the panel: a small bar that hides the panel when tapped or dragged down. It is the only control for that. */
@Composable
private fun Handle(onHide: () -> Unit) {
    val colors = SuiteTheme.colors
    val threshold = with(LocalDensity.current) { HIDE_DRAG.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    val haptics = rememberHaptics()
    Box(
        Modifier.fillMaxWidth().height(HandleArea)
            .pointerInput(onHide) {
                detectVerticalDragGestures(onDragEnd = { dragged = 0f }, onDragCancel = { dragged = 0f }) { _, amount ->
                    dragged += amount
                    if (dragged > threshold) {
                        dragged = 0f
                        haptics.tick()
                        onHide()
                    }
                }
            }
            .tappable(onHide, onClickLabel = "Hide the keypad", tick = true)
            .clearAndSetSemantics { contentDescription = "Hide the keypad" },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(width = HandleWidth, height = HandleBar).clip(CircleShape).background(colors.muted.copy(alpha = HANDLE_ALPHA)))
    }
}

/**
 * The number, centred in the panel whatever else is on the row: Paste (at the start, only when useful) and backspace (at the end) are
 * overlays over equal reserved side slots, so the digits sit in the middle of the panel and never shift when backspace dims or Paste comes
 * and goes. The digits tick in as they are typed ([SuiteTicker]) and shrink as the number grows so a long number still fits on one line.
 */
@Composable
private fun DigitsRow(state: State, typed: Boolean, pasteable: Boolean, onIntent: (Intent) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val colors = SuiteTheme.colors
    val spoken = remember(state.pad.display) { if (state.pad.display.isEmpty()) "Enter number" else DialNumber.spoken(state.pad.display) }
    Box(Modifier.fillMaxWidth().heightIn(min = DisplayHeight), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = SideSlot), contentAlignment = Alignment.Center) {
            val live = Modifier.clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = spoken
            }
            if (typed) {
                val scale = LocalDensity.current.fontScale
                val chars = state.pad.display.length.coerceAtLeast(1)
                val size = (maxWidth.value / (chars * CHAR_EM * scale)).coerceIn(MIN_DIGITS_SP, DIGITS_SP)
                SuiteTicker(state.pad.display, live, SuiteType.number.copy(fontSize = size.sp), colors.ink)
            } else {
                Text("Enter number", live, color = colors.muted, style = SuiteType.body.copy(fontSize = PLACEHOLDER_SP.sp), maxLines = 1)
            }
        }
        if (pasteable && !typed) {
            // Whether to show this was decided from the clipboard's description; the text is read here, on this tap, and nowhere else.
            SuiteActionButton(
                "Paste", { onIntent(Intent.Paste(clipboard.getText()?.text.orEmpty())) }, Modifier.align(Alignment.CenterStart),
                style = SuiteActionStyle.Quiet
            )
        }
        Backspace(typed, Modifier.align(Alignment.CenterEnd), onIntent)
    }
}

/** Twelve pill keys in four rows of three; a row is as tall as its tallest key, so large text grows the keys instead of cutting them. */
@Composable
private fun KeyGrid(keyHeight: Dp, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        KeyRows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEach { key ->
                    SuiteKey(
                        key.key.toString(), key.letters, key.spoken, { onIntent(Intent.Digit(key.key)) },
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = keyHeight),
                        onLongClick = if (key.key == '0') ({ onIntent(Intent.Plus) }) else null, longClickLabel = key.longLabel,
                        compact = true
                    )
                }
            }
        }
    }
}

/** Backspace; held, it clears the whole number. Dimmed and inert while there is nothing to delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Backspace(enabled: Boolean, modifier: Modifier, onIntent: (Intent) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        modifier
            .size(SuiteMetrics.target)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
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
        PhoneIcon(R.drawable.ic_backspace_24, tint = SuiteTheme.colors.ink)
    }
}

/**
 * A small labelled WhatsApp pill and the big Call beside it: Call is the clear primary. Pressing Call morphs it for a moment: the label turns
 * to "Calling" with a pop while the call is handed to the phone, then it is Call again.
 */
@Composable
private fun CallRow(state: State, typed: Boolean, onIntent: (Intent) -> Unit) {
    val pad = state.pad
    var dialing by remember { mutableStateOf(false) }
    LaunchedEffect(dialing) {
        if (dialing) {
            delay(DIALING_MS)
            dialing = false
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap), verticalAlignment = Alignment.CenterVertically) {
        SuiteActionChip(
            "WhatsApp", SuiteIcons.Chat, { if (pad.canSubmit) onIntent(Intent.WhatsAppTyped) },
            Modifier.alpha(if (pad.canSubmit) 1f else DISABLED_ALPHA), "Open WhatsApp chat with ${pad.display}"
        )
        SuiteActionButton(
            if (dialing) "Calling" else "Call", { dialing = true; onIntent(Intent.CallTyped) },
            Modifier.weight(1f).heightIn(min = CallHeight).suitePop(dialing), SuiteIcons.Call,
            SuiteActionStyle.Primary, typed && state.canCall, if (dialing) "Calling ${pad.display}" else "Call ${pad.display}"
        )
    }
}
