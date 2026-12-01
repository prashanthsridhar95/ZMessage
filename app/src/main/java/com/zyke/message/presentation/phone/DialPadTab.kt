package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.dialer.CountryChip
import com.zyke.message.presentation.dialer.NumberDisplay
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.theme.AppColors
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

private val KeyGap = Spacing.sm
private val ActionHeight = 56.dp
private val FixedChrome = 340.dp
private const val TABULAR = "tnum"

private data class Key(val key: Char, val letters: String, val spoken: String, val longLabel: String? = null)

private val KeyRows: List<List<Key>> = listOf(
    listOf(Key('1', "", "1"), Key('2', "ABC", "2"), Key('3', "DEF", "3")),
    listOf(Key('4', "GHI", "4"), Key('5', "JKL", "5"), Key('6', "MNO", "6")),
    listOf(Key('7', "PQRS", "7"), Key('8', "TUV", "8"), Key('9', "WXYZ", "9")),
    listOf(Key('*', "", "star"), Key('0', "+", "zero, plus on long press", "Type a plus"), Key('#', "", "hash"))
)

/**
 * The Keypad tab: country chip and Paste, contact suggestions, the number, a pad of large keys, then Call and WhatsApp (equal buttons) and
 * Message and Add to contacts (equal buttons). The keys give way to the screen's height (48 to 72 dp); below that the page scrolls.
 */
@Composable
internal fun DialPadTab(state: State, onIntent: (Intent) -> Unit) {
    val pad = state.pad
    val typed = pad.digits.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val keyHeight = ((maxHeight - FixedChrome) / 4 - KeyGap).coerceIn(48.dp, 72.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(KeyGap)
        ) {
            PadTopRow(state, onIntent)
            Suggestions(state, onIntent)
            val known = state.suggestions.firstOrNull { contact ->
                contact.primaryNumber?.let { SuiteLinks.sameNumber(it, pad.digits) } == true
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(48.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    NumberDisplay(pad.display, Modifier.fillMaxWidth())
                    if (known != null) Caption(known.displayName, color = mutedColor())
                }
                Backspace(typed, onIntent)
            }
            KeyPad(keyHeight, onIntent)
            PadActions(state, onIntent)
        }
    }
}

@Composable
private fun PadTopRow(state: State, onIntent: (Intent) -> Unit) {
    val clipboard = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        CountryChip(state.pad.country) { onIntent(Intent.OpenCountries) }
        // The clipboard is read here, on this tap, and nowhere else.
        AppButton("Paste", { onIntent(Intent.Paste(clipboard.getText()?.text.orEmpty())) }, style = ButtonStyle.TEXT,
            size = ButtonSize.COMPACT)
    }
}

/** Up to three contacts that match what is typed. Tap fills the number, long press opens their actions. Always 56 dp so the pad never jumps. */
@Composable
private fun Suggestions(state: State, onIntent: (Intent) -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.CenterStart) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(KeyGap), verticalAlignment = Alignment.CenterVertically) {
            items(state.suggestions, key = { it.id }) { contact ->
                SuggestionChip(contact, onIntent)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionChip(contact: ContactSummary, onIntent: (Intent) -> Unit) {
    val number = contact.primaryNumber
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(AppShapes.chip)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, role = Role.Button, enabled = number != null,
                onClickLabel = "Use the number of ${contact.displayName}",
                onClick = { if (number != null) onIntent(Intent.UseNumber(number)) },
                onLongClickLabel = "More actions",
                onLongClick = {
                    if (number != null) {
                        haptics.longPress()
                        onIntent(Intent.Menu(Target(number, contact.displayName, contact)))
                    }
                }
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
            .clearAndSetSemantics { contentDescription = "${contact.displayName}, ${number.orEmpty()}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        PhoneAvatar(contact.displayName, contact.id, contact.hasPhoto, size = 32.dp)
        Column(Modifier.padding(start = Spacing.sm, end = Spacing.xs).widthIn(max = 150.dp)) {
            Text(contact.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Caption(number.orEmpty())
        }
    }
}

@Composable
private fun KeyPad(keyHeight: Dp, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        KeyRows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEach { key -> PadKey(key, keyHeight, onIntent, Modifier.weight(1f)) }
            }
        }
    }
}

/** A large key that dips while held, ticks and speaks its own label. Long press on 0 types a plus. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PadKey(key: Key, height: Dp, onIntent: (Intent) -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val longPress: (() -> Unit)? = if (key.key == '0') ({ haptics.longPress(); onIntent(Intent.Plus) }) else null
    Box(
        modifier
            .height(height)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(AppShapes.control)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .combinedClickable(
                interactionSource = source, indication = LocalIndication.current, role = Role.Button,
                onClick = { haptics.tick(); onIntent(Intent.Digit(key.key)) },
                onLongClickLabel = key.longLabel, onLongClick = longPress
            )
            .clearAndSetSemantics { contentDescription = key.spoken },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(key.key.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TABULAR),
                fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (key.letters.isNotEmpty() && height >= 56.dp) Text(key.letters, style = MaterialTheme.typography.labelSmall,
                color = mutedColor(), maxLines = 1)
        }
    }
}

/** Backspace; held, it clears the whole number. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Backspace(enabled: Boolean, onIntent: (Intent) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        Modifier
            .size(48.dp)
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
        PhoneIcon(R.drawable.ic_backspace_24, tint = if (enabled) MaterialTheme.colorScheme.onSurface else mutedColor())
    }
}

/** Call (filled green) and WhatsApp (outlined green), the same width; below them Message and Add to contacts, the same width. */
@Composable
private fun PadActions(state: State, onIntent: (Intent) -> Unit) {
    val pad = state.pad
    val typed = pad.digits.isNotEmpty()
    val green = AppColors.success
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
        PillButton(
            "Call", R.drawable.ic_phone_call_24, Modifier.weight(1f), enabled = typed && state.canCall, filled = true, tone = green,
            description = "Call ${pad.display}"
        ) { onIntent(Intent.CallTyped) }
        PillButton(
            "WhatsApp", null, Modifier.weight(1f), enabled = pad.canSubmit, filled = false, tone = green,
            description = "Open WhatsApp chat with ${pad.display}"
        ) { onIntent(Intent.WhatsAppTyped) }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = Spacing.md), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
        AppButton("Message", { onIntent(Intent.MessageTyped) }, Modifier.weight(1f), style = ButtonStyle.TONAL, size = ButtonSize.COMPACT,
            enabled = typed)
        AppButton("Add to contacts", { onIntent(Intent.SaveTyped) }, Modifier.weight(1f), style = ButtonStyle.TONAL,
            size = ButtonSize.COMPACT, enabled = typed)
    }
}

/** A 56 dp pill in a given [tone]: filled (white or black label by contrast) or outlined. Disabled it fades and ignores taps. */
@Composable
private fun PillButton(
    label: String,
    icon: Int?,
    modifier: Modifier,
    enabled: Boolean,
    filled: Boolean,
    tone: Color,
    description: String,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    // The label of a filled pill is the page's own background colour: dark on the light green of the dark theme, light on the dark green of the light one.
    val ink = if (filled) MaterialTheme.colorScheme.background else tone
    val shape = AppShapes.hero
    Row(
        modifier
            .heightIn(min = ActionHeight)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .then(if (filled) Modifier.background(tone) else Modifier.border(2.dp, tone, shape))
            .tappable({ haptics.confirm(); onClick() }, enabled = enabled, onClickLabel = description)
            .padding(horizontal = Spacing.md)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            PhoneIcon(icon, Modifier.padding(end = Spacing.sm), tint = ink, size = IconSize.md)
        }
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
    }
}
