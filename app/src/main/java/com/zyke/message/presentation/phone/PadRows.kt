package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val RowHeight = 64.dp
private val AvatarSize = 44.dp

/** The inset of the hairline between two rows, so it starts under the name. */
internal val RowRuleInset = Spacing.sm + AvatarSize + Spacing.md

/**
 * One light row of the keypad's list (no card): a pebble avatar and two lines. A named row reads name over number; a number that is nobody's reads
 * number over "Unknown" or when it was last called. The typed digits are bold in the number. Tap calls the number, long press opens the actions;
 * the glyph at the end opens the contact, or offers to add the number when it is nobody's.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SuggestionRow(row: PadSuggestion, digits: String, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val target = Target(row.number, row.name, row.contact, row.entries)
    val named = row.name != null
    val second = if (named) row.shown else row.lastCallMillis?.let { timeText(it) } ?: "Unknown"
    val first = if (named) markedAt(row.title, PadSuggestions.nameRange(row.title, digits), colors.accentInk)
    else marked(row.title, digits, colors.accentInk)
    val line = marked(second, if (named) digits else "", colors.accentInk)
    Row(Modifier.fillMaxWidth().heightIn(min = RowHeight), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = RowHeight)
                .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
                .combinedClickable(
                    interactionSource = source, indication = LocalIndication.current, role = Role.Button,
                    onClickLabel = "Call ${row.title}", onClick = { onIntent(Intent.Call(row.number)) },
                    onLongClickLabel = "More actions", onLongClick = { haptics.longPress(); onIntent(Intent.Menu(target)) }
                )
                .padding(start = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm)
                .clearAndSetSemantics { contentDescription = "${row.title}, $second" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhoneAvatar(row.name, row.contact?.id, row.contact?.hasPhoto == true, size = AvatarSize)
            Column(Modifier.weight(1f).padding(start = Spacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(first, style = SuiteType.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val contact = row.contact
        if (contact != null) {
            SuiteGlyphButton(SuiteIcons.People, "Open ${row.title}", { onIntent(Intent.OpenContact(contact)) }, tint = colors.muted)
        } else {
            SuiteGlyphButton(
                SuiteIcons.AddPerson, "Add ${row.title} to contacts", { onIntent(Intent.Save(row.number, row.name)) }, tint = colors.muted
            )
        }
    }
}

/** A full-width light row for an action on the typed number ("Add to contacts", "Send message"): a wash pebble with the glyph, and the label. */
@Composable
internal fun PadActionRow(icon: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = RowHeight).tappable(onClick, onClickLabel = label, tick = true)
            .padding(start = Spacing.sm).clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(AvatarSize).clip(CircleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
            SuiteIcon(icon, tint = colors.accentInk)
        }
        Text(label, Modifier.padding(start = Spacing.md), style = SuiteType.title, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** [text] with the typed [digits] in bold and the accent where they sit in it; plain when there are none or they are not in it. */
private fun marked(text: String, digits: String, ink: Color): AnnotatedString = markedAt(text, PadSuggestions.matchRange(text, digits), ink)

/** [text] with [range] in bold and the accent (the part a name's keypad spelling matched); plain when [range] is null. */
private fun markedAt(text: String, range: IntRange?, ink: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    if (range != null) addStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = ink), range.first, range.last + 1)
}
