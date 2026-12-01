package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.LocalResponsive
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.dialer.CountryChip
import com.zyke.message.presentation.dialer.NumberDisplay
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteKey
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

private val KeyGap = Spacing.sm
private val LeastKey = SuiteMetrics.target
private val CompactHeight = 700.dp
private val LettersFrom = 56.dp
private val ActionHeight = 56.dp
private val CompactActionHeight = 52.dp
private val SuggestionHeight = 64.dp
private val CompactSuggestionHeight = 56.dp
private val DisplayHeight = 64.dp
private val CompactDisplayHeight = 56.dp
private val AvatarSize = 40.dp
private const val KEY_ROWS = 4
private const val ROW_GAPS = 6
private const val MAX_SUGGESTIONS = 3

private data class Key(val key: Char, val letters: String, val spoken: String, val longLabel: String? = null)

private val KeyRows: List<List<Key>> = listOf(
    listOf(Key('1', "", "1"), Key('2', "ABC", "2"), Key('3', "DEF", "3")),
    listOf(Key('4', "GHI", "4"), Key('5', "JKL", "5"), Key('6', "MNO", "6")),
    listOf(Key('7', "PQRS", "7"), Key('8', "TUV", "8"), Key('9', "WXYZ", "9")),
    listOf(Key('*', "", "star"), Key('0', "+", "zero, plus on long press", "Type a plus"), Key('#', "", "hash"))
)

/**
 * The Keypad tab, built so the keypad is anchored to the bottom and uses the screen height (docs/SUITE_DESIGN.md): the country chip and Paste, a
 * suggestions strip (favourites while nothing is typed, matching contacts while typing), the number with backspace, the pad of pebble keys that
 * takes every remaining pixel by weight, the bold Call and WhatsApp pair and one slim row (Message and Add to contacts once a number is typed,
 * a quiet hint before). Below the height where the keys would fall under 48 dp the page scrolls instead of squashing them; the floating dock
 * is cleared at the bottom either way.
 */
@Composable
internal fun DialPadTab(state: State, onIntent: (Intent) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < CompactHeight
        val bottom = suiteBottomInset()
        val stacked = LocalResponsive.current.stackRows
        val chrome = chromeHeight(compact, stacked) + bottom
        val keysLeast = LeastKey * KEY_ROWS + KeyGap * (KEY_ROWS - 1)
        val scrolls = maxHeight < chrome + keysLeast
        val keyHeight = if (scrolls) LeastKey else ((maxHeight - chrome) - KeyGap * (KEY_ROWS - 1)) / KEY_ROWS
        val base = Modifier.fillMaxSize().padding(horizontal = SuiteMetrics.gutter)
        Column(
            if (scrolls) base.verticalScroll(rememberScrollState()) else base,
            verticalArrangement = Arrangement.spacedBy(if (compact) Spacing.xs else KeyGap)
        ) {
            PadBody(state, onIntent, compact, keyHeight, if (scrolls) Modifier.height(keysLeast) else Modifier.weight(1f))
            Spacer(Modifier.height(bottom))
        }
    }
}

/** Everything above the keys, the actions and the slim row: what the pad needs besides the keys. */
private fun chromeHeight(compact: Boolean, stacked: Boolean): Dp {
    val top = LeastKey
    val suggestions = if (compact) CompactSuggestionHeight else SuggestionHeight
    val display = if (compact) CompactDisplayHeight else DisplayHeight
    val action = if (compact) CompactActionHeight else ActionHeight
    // Call and WhatsApp stack on a narrow phone or at large text: the pad gives that second button its room too.
    val actions = if (stacked) action * 2 + Spacing.md else action
    return top + suggestions + display + actions + SuiteMetrics.target + (if (compact) Spacing.xs else KeyGap) * ROW_GAPS
}

@Composable
private fun ColumnScope.PadBody(state: State, onIntent: (Intent) -> Unit, compact: Boolean, keyHeight: Dp, keysModifier: Modifier) {
    val pad = state.pad
    val typed = pad.digits.isNotEmpty()
    PadTopRow(state, onIntent)
    Suggestions(state, typed, compact, onIntent)
    val known = state.suggestions.firstOrNull { contact ->
        contact.primaryNumber?.let { SuiteLinks.sameNumber(it, pad.digits) } == true
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) CompactDisplayHeight else DisplayHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(SuiteMetrics.target))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            NumberDisplay(pad.display, Modifier.fillMaxWidth())
            if (known != null) KnownName(known.displayName)
        }
        Backspace(typed, onIntent)
    }
    KeyPad(keyHeight, keysModifier, onIntent)
    PadActions(state, onIntent, compact)
    SlimRow(typed, onIntent)
}

@Composable
private fun PadTopRow(state: State, onIntent: (Intent) -> Unit) {
    val clipboard = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        CountryChip(state.pad.country) { onIntent(Intent.OpenCountries) }
        // The clipboard is read here, on this tap, and nowhere else.
        SuiteActionButton("Paste", { onIntent(Intent.Paste(clipboard.getText()?.text.orEmpty())) }, style = SuiteActionStyle.Quiet)
    }
}

/** The name of the contact the typed number belongs to, as a wash chip under the number. */
@Composable
private fun KnownName(name: String) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.padding(top = Spacing.xs).clip(CircleShape).background(colors.wash)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        SuiteIcon(SuiteIcons.People, tint = colors.accentInk, size = IconSize.sm)
        Text(
            name, color = colors.accentInk, style = SuiteType.caption, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The strip above the number. Typing: up to three matching contacts as cards (tap fills the number, long press opens their actions). Nothing typed:
 * the favourites as pebbles with their first names, or one quiet line when there are none. Its height is fixed so the pad never jumps.
 */
@Composable
private fun Suggestions(state: State, typed: Boolean, compact: Boolean, onIntent: (Intent) -> Unit) {
    val high = if (compact) CompactSuggestionHeight else SuggestionHeight
    Box(Modifier.fillMaxWidth().height(high), contentAlignment = Alignment.CenterStart) {
        val matches = state.suggestions.take(MAX_SUGGESTIONS)
        val favourites = state.favourites.filter { it.primaryNumber != null }
        when {
            typed && matches.isNotEmpty() -> LazyRow(
                horizontalArrangement = Arrangement.spacedBy(KeyGap), verticalAlignment = Alignment.CenterVertically
            ) {
                items(matches, key = { it.id }) { contact -> SuggestionCard(contact, onIntent) }
            }
            !typed && favourites.isNotEmpty() -> LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(favourites, key = { it.id }) { contact -> FavouriteSlot(contact, onIntent) }
            }
            else -> Text(
                if (typed) "No contact has this number yet" else "Type a number, or paste one",
                color = SuiteTheme.colors.muted, style = SuiteType.caption, maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionCard(contact: ContactSummary, onIntent: (Intent) -> Unit) {
    val number = contact.primaryNumber
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .heightIn(min = SuiteMetrics.target)
            .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
            .clip(CircleShape)
            .background(SuiteTheme.colors.tray)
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
            .padding(start = Spacing.sm, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.xs)
            .clearAndSetSemantics { contentDescription = "${contact.displayName}, ${number.orEmpty()}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        PhoneAvatar(contact.displayName, contact.id, contact.hasPhoto, size = AvatarSize)
        Column(Modifier.padding(start = Spacing.sm).widthIn(max = 150.dp)) {
            Text(contact.displayName, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(number.orEmpty(), style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1)
        }
    }
}

/** A favourite while nothing is typed: the pebble and the first name; a tap fills the pad with their number. */
@Composable
private fun FavouriteSlot(contact: ContactSummary, onIntent: (Intent) -> Unit) {
    val number = contact.primaryNumber ?: return
    Column(
        Modifier.widthIn(min = SuiteMetrics.target)
            .tappable({ onIntent(Intent.UseNumber(number)) }, onClickLabel = "Use the number of ${contact.displayName}")
            .clearAndSetSemantics { contentDescription = "${contact.displayName}, $number" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PhoneAvatar(contact.displayName, contact.id, contact.hasPhoto, size = AvatarSize)
        Text(
            contact.displayName.substringBefore(' '), Modifier.widthIn(max = 64.dp), style = SuiteType.caption,
            color = SuiteTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun KeyPad(keyHeight: Dp, modifier: Modifier, onIntent: (Intent) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        KeyRows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEach { key ->
                    SuiteKey(
                        key.key.toString(), key.letters, key.spoken, { onIntent(Intent.Digit(key.key)) },
                        Modifier.weight(1f).fillMaxHeight(),
                        onLongClick = if (key.key == '0') ({ onIntent(Intent.Plus) }) else null, longClickLabel = key.longLabel,
                        showLetters = keyHeight >= LettersFrom
                    )
                }
            }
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
            .width(SuiteMetrics.target).height(SuiteMetrics.target)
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
        PhoneIcon(R.drawable.ic_backspace_24, tint = if (enabled) SuiteTheme.colors.ink else SuiteTheme.colors.muted)
    }
}

/** Call (filled) and WhatsApp (wash, with a chat glyph), the same width and bold; they stack on a narrow phone or at large text. */
@Composable
private fun PadActions(state: State, onIntent: (Intent) -> Unit, compact: Boolean) {
    val pad = state.pad
    val typed = pad.digits.isNotEmpty()
    SuiteActionPair(
        SuiteAction("Call", { onIntent(Intent.CallTyped) }, SuiteIcons.Call, typed && state.canCall, "Call ${pad.display}"),
        SuiteAction(
            "WhatsApp", { onIntent(Intent.WhatsAppTyped) }, SuiteIcons.Chat, pad.canSubmit, "Open WhatsApp chat with ${pad.display}"
        ),
        Modifier.heightIn(min = if (compact) CompactActionHeight else ActionHeight)
    )
}

/** Message and Add to contacts once a number is typed, a quiet hint before: the row keeps its height, so nothing looks disabled or jumps. */
@Composable
private fun SlimRow(typed: Boolean, onIntent: (Intent) -> Unit) {
    if (typed) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
            SuiteActionButton("Message", { onIntent(Intent.MessageTyped) }, Modifier.weight(1f), SuiteIcons.Sms, SuiteActionStyle.Quiet)
            SuiteActionButton(
                "Add to contacts", { onIntent(Intent.SaveTyped) }, Modifier.weight(1f), SuiteIcons.AddPerson, SuiteActionStyle.Quiet
            )
        }
    } else {
        Box(Modifier.fillMaxWidth().height(SuiteMetrics.target), contentAlignment = Alignment.Center) {
            Text(
                "Hold 0 for +   ·   hold the backspace to clear", color = SuiteTheme.colors.muted, style = SuiteType.caption, maxLines = 1
            )
        }
    }
}
